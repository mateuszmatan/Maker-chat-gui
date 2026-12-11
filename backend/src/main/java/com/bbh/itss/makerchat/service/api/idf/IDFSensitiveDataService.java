package com.bbh.itss.makerchat.service.api.idf;

import com.bbh.itss.makerchat.monitoring.splunk.LogData;
import com.bbh.ta.platform.monitoring.splunk.SplunkEntry;
import com.bbh.ta.platform.monitoring.splunk.SplunkLogger;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Collections;
import java.util.Set;

@Slf4j
@Service
public class IDFSensitiveDataService {

    @Autowired
    @Qualifier("webClientWithRetry")
    private WebClient webClientWithRetry;

    @Autowired
    private SplunkLogger splunkLogger;

    @Value("${api.idf-service.baseUrl}")
    private String baseUrl;

    @Value("${api.idf-service.endpoint.querySensitiveData}")
    private String querySensitiveUri;

    public Set<String> querySecureDataWithRetry() {
        splunkLogger.it(SplunkEntry.take(new LogData()
                .setMessage(String.format("Sending request to: %s", querySensitiveUri))));

        Set<String> result = webClientWithRetry.get()
                .uri(baseUrl + querySensitiveUri)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Set<String>>() {
                })
                .block();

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