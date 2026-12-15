package com.bbh.itss.makerchat.service.api.idf;

import com.bbh.itss.makerchat.monitoring.splunk.LogData;
import com.bbh.itss.makerchat.service.exception.ServiceUnavailableException;
import com.bbh.ta.platform.monitoring.splunk.SplunkEntry;
import com.bbh.ta.platform.monitoring.splunk.SplunkLogger;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Collections;
import java.util.Set;

@Slf4j
@Service
public class IDFSensitiveDataService {

    @Autowired
    @Qualifier("webClientWithRetry")
    private WebClient webClientWithRetry;

    @Autowired
    @Qualifier("webClient")
    private WebClient webClient;

    @Autowired
    private SplunkLogger splunkLogger;

    @Value("${api.idf-service.baseUrl}")
    private String baseUrl;

    @Value("${api.idf-service.endpoint.querySensitiveData}")
    private String querySensitiveUri;

    @Value("${api.data-service-timeout:120s}")
    private Duration dataServiceTimeout;

    public Set<String> querySecureDataWithRetry() {
        return received(secureData(webClientWithRetry).block());
    }

    public Set<String> querySecureDataOnce() {
        return received(secureData(webClient)
                .timeout(dataServiceTimeout, Mono.error(() -> new ServiceUnavailableException(
                        "no answer within " + dataServiceTimeout.toSeconds() + " seconds")))
                .block());
    }

    private Mono<Set<String>> secureData(WebClient client) {
        splunkLogger.it(SplunkEntry.take(new LogData()
                .setMessage(String.format("Sending request to: %s", querySensitiveUri))));

        return client.get()
                .uri(baseUrl + querySensitiveUri)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Set<String>>() {
                });
    }

    private Set<String> received(Set<String> answer) {
        Set<String> result = answer;
        if (result == null) {
            log.info("Received NULL response from: {}", querySensitiveUri);
            splunkLogger.it(SplunkEntry.take(new LogData()
                    .setMessage(String.format("Received NULL response from: %s", querySensitiveUri))));
            result = Collections.emptySet();
        }

        log.info("Successfully received target sources, count({})", result.size());

        return result;
    }

}
