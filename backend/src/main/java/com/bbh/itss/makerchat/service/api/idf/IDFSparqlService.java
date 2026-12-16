package com.bbh.itss.makerchat.service.api.idf;

import com.bbh.itss.makerchat.entity.service.BackendService;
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
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.bbh.itss.makerchat.utils.ErrorMessages.abbreviate;
import static org.springframework.http.HttpHeaders.CONTENT_TYPE;
import static org.springframework.http.MediaType.TEXT_PLAIN_VALUE;

@Slf4j
@Service
public class IDFSparqlService {

    private static final Set<Integer> ANSWERS_OF_AN_UNAVAILABLE_SERVICE = Set.of(502, 503, 504);

    @Autowired
    @Qualifier("webClient")
    private WebClient webClient;

    @Autowired
    private SplunkLogger splunkLogger;

    @Value("${api.data-service-timeout:120s}")
    private Duration dataServiceTimeout;


    public List<Map<String, String>> querySparql(BackendService service, String sparql) {
        splunkLogger.it(SplunkEntry.take(new LogData()
                .setMessage(String.format("Sending sparql to %s: %s", service.getName(), sparql))));

        return webClient.post()
                .uri(service.endpoint())
                .header(CONTENT_TYPE, TEXT_PLAIN_VALUE)
                .bodyValue(sparql)
                .retrieve()
                .onStatus(status -> ANSWERS_OF_AN_UNAVAILABLE_SERVICE.contains(status.value()),
                        response -> response.bodyToMono(String.class)
                                .defaultIfEmpty("")
                                .onErrorReturn("")
                                .flatMap(body -> Mono.error(new ServiceUnavailableException(
                                        unavailableReason(response.statusCode().value(), body)))))
                .bodyToMono(new ParameterizedTypeReference<List<Map<String, String>>>(){})
                .timeout(dataServiceTimeout, Mono.error(() -> new ServiceUnavailableException(
                        "no answer within " + dataServiceTimeout.toSeconds() + " seconds")))
                .block();
    }

    private static String unavailableReason(int status, String body) {
        String detail = abbreviate(body);
        return "HTTP " + status + (detail.isEmpty() ? "" : ": " + detail);
    }

}
