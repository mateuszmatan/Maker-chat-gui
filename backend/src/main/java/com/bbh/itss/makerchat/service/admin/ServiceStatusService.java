package com.bbh.itss.makerchat.service.admin;

import static com.bbh.itss.makerchat.utils.ErrorMessages.connectionFailure;

import com.bbh.itss.makerchat.dto.admin.AdminDtos.ServiceStatus;
import com.bbh.itss.makerchat.entity.service.BackendService;
import com.bbh.itss.makerchat.service.cron.RefreshDLPSecureDataJob;
import com.bbh.itss.makerchat.service.exception.AiLabException;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Slf4j
@Service
public class ServiceStatusService {
    static final String DATABASE = "Audit database";
    static final String DLP_DICTIONARY = "DLP dictionary";
    private static final int FIRST_STATUS_OF_AN_UNAVAILABLE_SERVICE = 500;

    private final WebClient webClient;
    private final WebClient aiLabWebClient;
    private final BackendServiceRegistry registry;
    private final DataSource dataSource;
    private final ObjectProvider<RefreshDLPSecureDataJob> dlpDictionaryJob;

    @Value("${api.ai-lab.url}")
    private String aiLabUrl;

    @Value("${api.status-check-timeout:5s}")
    private Duration answerTimeout = Duration.ofSeconds(5);

    @Value("${api.status-check-reuse:5s}")
    private Duration reuseOfACheck = Duration.ofSeconds(5);

    private final Map<String, LocalDateTime> lastResponses = new ConcurrentHashMap<>();
    private final Map<String, Boolean> lastResults = new ConcurrentHashMap<>();
    private List<ServiceStatus> latest;
    private List<String> latestRegistered;
    private long latestCheckedAtNanos;

    public ServiceStatusService(@Qualifier("webClient") WebClient webClient,
                                @Qualifier("aiLabWebClient") WebClient aiLabWebClient,
                                BackendServiceRegistry registry, DataSource dataSource,
                                ObjectProvider<RefreshDLPSecureDataJob> dlpDictionaryJob) {
        this.webClient = webClient;
        this.aiLabWebClient = aiLabWebClient;
        this.registry = registry;
        this.dataSource = dataSource;
        this.dlpDictionaryJob = dlpDictionaryJob;
    }

    public synchronized List<ServiceStatus> current() {
        List<BackendService> services = registry.all();
        List<String> registered = services.stream().map(service -> service.getServiceId() + " " + service.getName() + " " + healthAddress(service)).toList();
        if (latest == null || !registered.equals(latestRegistered) || System.nanoTime() - latestCheckedAtNanos >= reuseOfACheck.toNanos()) {
            latest = check(services);
            latestRegistered = registered;
            latestCheckedAtNanos = System.nanoTime();
        }
        return latest;
    }

    private List<ServiceStatus> check(List<BackendService> services) {
        List<Mono<ServiceStatus>> checks = new ArrayList<>();
        services.forEach(service -> checks.add(answerOf(webClient, "service:" + service.getServiceId(), service.getName(),
                healthAddress(service), service.getServiceId())));
        checks.add(answerOf(aiLabWebClient, "ai-lab", AiLabException.SERVICE, aiLabUrl, null));
        checks.add(databaseAnswer());

        List<ServiceStatus> statuses = new ArrayList<>(Objects.requireNonNull(Flux.mergeSequential(checks).collectList().block()));
        RefreshDLPSecureDataJob dictionary = dlpDictionaryJob.getIfAvailable();
        if (dictionary != null) {
            statuses.add(dlpDictionary(dictionary));
        }
        statuses.forEach(this::logChange);
        return List.copyOf(statuses);
    }

    private Mono<ServiceStatus> answerOf(WebClient client, String key, String name, String address, Long serviceId) {
        if (!StringUtils.hasText(address)) {
            return Mono.just(notResponding(key, name, address, "The address is not configured", serviceId));
        }
        return Mono.defer(() -> {
            long started = System.nanoTime();
            return client.get().uri(address)
                    .exchangeToMono(response -> response.releaseBody().thenReturn(response.statusCode().value()))
                    .timeout(answerTimeout)
                    .map(status -> status < FIRST_STATUS_OF_AN_UNAVAILABLE_SERVICE
                            ? responding(key, name, address, started, "HTTP " + status, serviceId)
                            : notResponding(key, name, address, "HTTP " + status, serviceId));
        }).onErrorResume(failure -> Mono.just(notResponding(key, name, address, reason(failure), serviceId)));
    }

    private Mono<ServiceStatus> databaseAnswer() {
        return Mono.defer(() -> {
            long started = System.nanoTime();
            return Mono.fromCallable(this::databaseProduct)
                    .subscribeOn(Schedulers.boundedElastic())
                    .timeout(answerTimeout)
                    .map(product -> responding("database", DATABASE, null, started, product, null));
        }).onErrorResume(failure -> Mono.just(notResponding("database", DATABASE, null, reason(failure), null)));
    }

    private String databaseProduct() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            if (!connection.isValid((int) Math.max(1, answerTimeout.toSeconds()))) {
                throw new SQLException("The connection is not valid");
            }
            DatabaseMetaData metaData = connection.getMetaData();
            return metaData.getDatabaseProductName() + " " + metaData.getDatabaseMajorVersion() + "." + metaData.getDatabaseMinorVersion();
        }
    }

    private ServiceStatus dlpDictionary(RefreshDLPSecureDataJob dictionary) {
        LocalDateTime loaded = dictionary.getLastRefreshed();
        String detail = loaded != null ? dictionary.getEntries() + " entries"
                : "Not loaded yet" + (dictionary.getLastFailure() == null ? "" : ". " + dictionary.getLastFailure());
        return new ServiceStatus("dlp-dictionary", DLP_DICTIONARY, null, loaded != null, LocalDateTime.now(), loaded, null, detail, null);
    }

    private ServiceStatus responding(String key, String name, String address, long startedNanos, String detail, Long serviceId) {
        LocalDateTime now = LocalDateTime.now();
        lastResponses.put(key, now);
        return new ServiceStatus(key, name, address, true, now, now,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos), detail, serviceId);
    }

    private ServiceStatus notResponding(String key, String name, String address, String reason, Long serviceId) {
        return new ServiceStatus(key, name, address, false, LocalDateTime.now(), lastResponses.get(key), null, reason, serviceId);
    }

    private String reason(Throwable failure) {
        return failure instanceof TimeoutException ? "No answer within " + answerTimeout.toSeconds() + " seconds" : connectionFailure(failure);
    }

    private void logChange(ServiceStatus status) {
        Boolean before = lastResults.put(status.key(), status.up());
        if (before == null || before != status.up()) {
            if (status.up()) {
                log.info("[SERVICE-STATUS] {} is responding ({})", status.name(), status.detail());
            } else {
                log.warn("[SERVICE-STATUS] {} is not responding ({})", status.name(), status.detail());
            }
        }
    }

    private static String healthAddress(BackendService service) {
        try {
            return service.health();
        } catch (IllegalArgumentException malformed) {
            return service.getHealthUrl();
        }
    }
}
