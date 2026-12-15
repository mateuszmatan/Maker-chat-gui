package com.bbh.itss.makerchat.service.admin;

import static com.bbh.itss.makerchat.utils.ErrorMessages.connectionFailure;

import com.bbh.itss.makerchat.config.BackendProperties;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.ServiceStatus;
import com.bbh.itss.makerchat.service.api.idf.IDFSparqlService;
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
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Slf4j
@Service
public class ServiceStatusService {
    static final String HEALTH_PATH = "/actuator/health";
    static final String DATABASE = "Audit database";
    static final String DLP_DICTIONARY = "DLP dictionary";
    private static final int FIRST_STATUS_OF_AN_UNAVAILABLE_SERVICE = 500;

    private final WebClient webClient;
    private final WebClient aiLabWebClient;
    private final BackendProperties backends;
    private final DataSource dataSource;
    private final ObjectProvider<RefreshDLPSecureDataJob> dlpDictionaryJob;

    @Value("${api.idf-service.baseUrl}")
    private String idfBaseUrl;

    @Value("${api.ai-lab.url}")
    private String aiLabUrl;

    @Value("${api.status-check-timeout:5s}")
    private Duration answerTimeout = Duration.ofSeconds(5);

    @Value("${api.status-check-reuse:5s}")
    private Duration reuseOfACheck = Duration.ofSeconds(5);

    private final Map<String, LocalDateTime> lastResponses = new ConcurrentHashMap<>();
    private final Map<String, Boolean> lastResults = new ConcurrentHashMap<>();
    private List<ServiceStatus> latest;
    private long latestCheckedAtNanos;

    public ServiceStatusService(@Qualifier("webClient") WebClient webClient,
                                @Qualifier("aiLabWebClient") WebClient aiLabWebClient,
                                BackendProperties backends, DataSource dataSource,
                                ObjectProvider<RefreshDLPSecureDataJob> dlpDictionaryJob) {
        this.webClient = webClient;
        this.aiLabWebClient = aiLabWebClient;
        this.backends = backends;
        this.dataSource = dataSource;
        this.dlpDictionaryJob = dlpDictionaryJob;
    }

    public synchronized List<ServiceStatus> current() {
        if (latest == null || System.nanoTime() - latestCheckedAtNanos >= reuseOfACheck.toNanos()) {
            latest = check();
            latestCheckedAtNanos = System.nanoTime();
        }
        return latest;
    }

    private List<ServiceStatus> check() {
        List<Mono<ServiceStatus>> checks = new ArrayList<>();
        backends.getBackends().forEach((key, backend) -> {
            if (!backend.getDomains().isEmpty()) {
                checks.add(answerOf(webClient, "backend:" + key, backend.serviceName(), healthAddress(backend.getUrl())));
            }
        });
        checks.add(answerOf(webClient, "idf", IDFSparqlService.SERVICE, healthAddress(idfBaseUrl)));
        checks.add(answerOf(aiLabWebClient, "ai-lab", AiLabException.SERVICE, aiLabUrl));
        checks.add(databaseAnswer());

        List<ServiceStatus> statuses = new ArrayList<>(Objects.requireNonNull(Flux.mergeSequential(checks).collectList().block()));
        RefreshDLPSecureDataJob dictionary = dlpDictionaryJob.getIfAvailable();
        if (dictionary != null) {
            statuses.add(dlpDictionary(dictionary));
        }
        statuses.forEach(this::logChange);
        return List.copyOf(statuses);
    }

    private Mono<ServiceStatus> answerOf(WebClient client, String key, String name, String address) {
        if (!StringUtils.hasText(address)) {
            return Mono.just(notResponding(key, name, address, "The address is not configured"));
        }
        return Mono.defer(() -> {
            long started = System.nanoTime();
            return client.get().uri(address)
                    .exchangeToMono(response -> response.releaseBody().thenReturn(response.statusCode().value()))
                    .timeout(answerTimeout)
                    .map(status -> status < FIRST_STATUS_OF_AN_UNAVAILABLE_SERVICE
                            ? responding(key, name, address, started, "HTTP " + status)
                            : notResponding(key, name, address, "HTTP " + status));
        }).onErrorResume(failure -> Mono.just(notResponding(key, name, address, reason(failure))));
    }

    private Mono<ServiceStatus> databaseAnswer() {
        return Mono.defer(() -> {
            long started = System.nanoTime();
            return Mono.fromCallable(this::databaseProduct)
                    .subscribeOn(Schedulers.boundedElastic())
                    .timeout(answerTimeout)
                    .map(product -> responding("database", DATABASE, null, started, product));
        }).onErrorResume(failure -> Mono.just(notResponding("database", DATABASE, null, reason(failure))));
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
                : "Not loaded from the IDF service yet" + (dictionary.getLastFailure() == null ? "" : " (" + dictionary.getLastFailure() + ")");
        return new ServiceStatus("dlp-dictionary", DLP_DICTIONARY, null, loaded != null, LocalDateTime.now(), loaded, null, detail);
    }

    private ServiceStatus responding(String key, String name, String address, long startedNanos, String detail) {
        LocalDateTime now = LocalDateTime.now();
        lastResponses.put(key, now);
        return new ServiceStatus(key, name, address, true, now, now,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos), detail);
    }

    private ServiceStatus notResponding(String key, String name, String address, String reason) {
        return new ServiceStatus(key, name, address, false, LocalDateTime.now(), lastResponses.get(key), null, reason);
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

    static String healthAddress(String serviceAddress) {
        if (!StringUtils.hasText(serviceAddress)) {
            return null;
        }
        try {
            return UriComponentsBuilder.fromUriString(serviceAddress).replacePath(HEALTH_PATH).replaceQuery(null)
                    .fragment(null).userInfo(null).build().toUriString();
        } catch (IllegalArgumentException malformed) {
            return serviceAddress;
        }
    }
}
