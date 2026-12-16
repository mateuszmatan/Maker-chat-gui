package com.bbh.itss.makerchat.service.api.idf;

import static com.bbh.itss.makerchat.utils.ErrorMessages.connectionFailure;
import static com.bbh.itss.makerchat.utils.ErrorMessages.notResponding;
import static com.bbh.itss.makerchat.utils.ErrorMessages.rootMessage;

import com.bbh.itss.makerchat.entity.service.BackendService;
import com.bbh.itss.makerchat.entity.service.BackendServiceType;
import com.bbh.itss.makerchat.monitoring.splunk.LogData;
import com.bbh.itss.makerchat.service.admin.BackendServiceRegistry;
import com.bbh.itss.makerchat.service.exception.ServiceUnavailableException;
import com.bbh.ta.platform.monitoring.splunk.SplunkEntry;
import com.bbh.ta.platform.monitoring.splunk.SplunkLogger;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Mono;

@Slf4j
@Service
public class IDFSensitiveDataService {

    static final String NO_IDF_SERVICE = "No IDF service is registered.";

    @Autowired
    @Qualifier("webClientWithRetry")
    private WebClient webClientWithRetry;

    @Autowired
    @Qualifier("webClient")
    private WebClient webClient;

    @Autowired
    private SplunkLogger splunkLogger;

    @Autowired
    private BackendServiceRegistry registry;

    @Value("${api.idf-service.endpoint.querySensitiveData}")
    private String querySensitiveUri;

    @Value("${api.data-service-timeout:120s}")
    private Duration dataServiceTimeout;

    public Set<String> querySecureDataWithRetry() {
        return fromFirstAnswering(service -> secureData(webClientWithRetry, service).block());
    }

    public Set<String> querySecureDataOnce() {
        return fromFirstAnswering(service -> secureData(webClient, service)
                .timeout(dataServiceTimeout, Mono.error(() -> new ServiceUnavailableException(
                        "no answer within " + dataServiceTimeout.toSeconds() + " seconds")))
                .block());
    }

    private Set<String> fromFirstAnswering(Function<BackendService, Set<String>> query) {
        List<BackendService> services = registry.ofType(BackendServiceType.IDF);
        if (services.isEmpty()) {
            throw new ServiceUnavailableException(NO_IDF_SERVICE);
        }
        List<String> failures = new ArrayList<>();
        for (BackendService service : services) {
            try {
                return received(service, query.apply(service));
            } catch (WebClientRequestException e) {
                failures.add(notResponding(service.getName(), connectionFailure(e)));
            } catch (RuntimeException e) {
                failures.add(notResponding(service.getName(), rootMessage(e)));
            }
            log.warn("Sensitive data: {}", failures.get(failures.size() - 1));
        }
        throw new ServiceUnavailableException(String.join(" ", failures));
    }

    private Mono<Set<String>> secureData(WebClient client, BackendService service) {
        String address = service.origin() + querySensitiveUri;
        splunkLogger.it(SplunkEntry.take(new LogData()
                .setMessage(String.format("Sending request to %s: %s", service.getName(), querySensitiveUri))));

        return client.get()
                .uri(address)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Set<String>>() {
                });
    }

    private Set<String> received(BackendService service, Set<String> answer) {
        Set<String> result = answer;
        if (result == null) {
            log.info("Received NULL response from {}: {}", service.getName(), querySensitiveUri);
            splunkLogger.it(SplunkEntry.take(new LogData()
                    .setMessage(String.format("Received NULL response from %s: %s", service.getName(), querySensitiveUri))));
            result = Collections.emptySet();
        }

        log.info("Successfully received target sources from {}, count({})", service.getName(), result.size());

        return result;
    }

}
