package com.bbh.itss.makerchat.service.api.kdb;

import static com.bbh.itss.makerchat.utils.ErrorMessages.abbreviate;
import static org.springframework.http.MediaType.APPLICATION_JSON;

import com.bbh.itss.makerchat.monitoring.splunk.LogData;
import com.bbh.itss.makerchat.service.api.kdb.dto.KdbResponse;
import com.bbh.itss.makerchat.service.exception.KdbQueryException;
import com.bbh.itss.makerchat.service.exception.ServiceUnavailableException;
import com.bbh.ta.platform.monitoring.splunk.SplunkEntry;
import com.bbh.ta.platform.monitoring.splunk.SplunkLogger;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Slf4j
@Service
public class KDBSqlService {

    private static final Set<Integer> ANSWERS_OF_AN_UNAVAILABLE_SERVICE = Set.of(502, 503, 504);

    @Autowired
    @Qualifier("webClient")
    private WebClient webClient;

    @Autowired
    private SplunkLogger splunkLogger;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${api.kdb-service.baseUrl}")
    private String baseUrl;

    @Value("${api.kdb-service.endpoint.querySql}")
    private String querySqlUri;

    @Value("${api.data-service-timeout:120s}")
    private Duration dataServiceTimeout;


    public KdbResponse querySql(String sql) {
        return querySql(baseUrl + querySqlUri, sql, null);
    }

    public KdbResponse querySql(String url, String sql, String requestId) {
        splunkLogger.it(SplunkEntry.take(new LogData()
                .setMessage(String.format("Received SQL: %s", sql))));

        return webClient.post()
                .uri(url)
                .contentType(APPLICATION_JSON)
                .headers(headers -> Optional.ofNullable(requestId).ifPresent(id -> headers.set("X-Request-Id", id)))
                .bodyValue(sql)
                .retrieve()
                .onStatus(
                        status -> ANSWERS_OF_AN_UNAVAILABLE_SERVICE.contains(status.value()),
                        response -> response.bodyToMono(String.class)
                                .defaultIfEmpty("")
                                .onErrorReturn("")
                                .flatMap(body -> Mono.error(new ServiceUnavailableException(
                                        unavailableReason(response.statusCode().value(), body))))
                )
                .onStatus(
                        HttpStatusCode::isError,
                        response -> response.bodyToMono(String.class)
                                .defaultIfEmpty("")
                                .onErrorReturn("")
                                .flatMap(body -> {
                                    int status = response.statusCode().value();
                                    KdbResponse parsed = parseErrorBody(body);
                                    String error = describeError(status, body, parsed);
                                    String kdbSql = parsed != null ? parsed.getExecutedKdbSql() : null;
                                    log.error("KDB service returned {} for SQL [{}]: {}", status, sql, error);
                                    return Mono.error(new KdbQueryException(sql, kdbSql, error, status));
                                })
                )
                .bodyToMono(KdbResponse.class)
                .timeout(dataServiceTimeout, Mono.error(() -> new ServiceUnavailableException(
                        "no answer within " + dataServiceTimeout.toSeconds() + " seconds")))
                .block();

    }

    private static String unavailableReason(int status, String body) {
        String detail = abbreviate(body);
        return "HTTP " + status + (detail.isEmpty() ? "" : ": " + detail);
    }

    private KdbResponse parseErrorBody(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(body, KdbResponse.class);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String describeError(int status, String body, KdbResponse parsed) {
        if (parsed != null && parsed.getError() != null && !parsed.getError().isBlank()) {
            return parsed.getError();
        }
        String raw = abbreviate(body);
        return "KDB service returned HTTP " + status + (raw.isEmpty() ? "" : ": " + raw);
    }

}
