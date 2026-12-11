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
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

import static org.springframework.http.HttpHeaders.CONTENT_TYPE;
import static org.springframework.http.MediaType.TEXT_PLAIN_VALUE;

@Slf4j
@Service
public class IDFSparqlService {

    @Autowired
    @Qualifier("webClient")
    private WebClient webClient;

    @Autowired
    private SplunkLogger splunkLogger;

    @Value("${api.idf-service.baseUrl}")
    private String baseUrl;

    @Value("${api.idf-service.endpoint.querySparql}")
    private String querySparqlUri;


    public List<Map<String, String>> querySparql(String sparql) {
        splunkLogger.it(SplunkEntry.take(new LogData()
                .setMessage(String.format("Received sparql: %s", sparql))));

       return webClient.post()
                .uri(baseUrl + querySparqlUri)
                .header(CONTENT_TYPE, TEXT_PLAIN_VALUE)
                .bodyValue(sparql)
                .retrieve()
                .onStatus( status -> status.value() == HttpStatus.SERVICE_UNAVAILABLE.value(),
                       response -> response.bodyToMono(String.class)
                               .flatMap(body -> Mono.error(new ServiceUnavailableException(body))))
                .bodyToMono(new ParameterizedTypeReference<List<Map<String, String>>>(){})
                .block();
    }

}