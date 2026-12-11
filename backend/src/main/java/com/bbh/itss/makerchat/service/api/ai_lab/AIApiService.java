package com.bbh.itss.makerchat.service.api.ai_lab;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;

import javax.net.ssl.SSLException;

import com.bbh.itss.makerchat.dto.ai.AIRequest;
import com.bbh.itss.makerchat.service.exception.AiLabException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

@Service
@RequiredArgsConstructor
public class AIApiService {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Qualifier("aiLabWebClient")
    private final WebClient aiLabWebClient;

    @Value("${api.ai-lab.url}")
    private String apiUrl;

    @Value("${api.ai-lab.token}")
    private String bearerToken;

    /** Upper bound for one AI call. Optional property, defaults to 120 seconds. */
    @Value("${api.ai-lab.timeoutSeconds:120}")
    private long timeoutSeconds;

    /**
     * Calls the AI Lab endpoint and returns the value of "result.sql".
     *
     * @throws AiLabException always (never a bare RuntimeException) when the call fails, with a reason
     *                        and a user-friendly message describing what went wrong.
     */
    public String callAIApi(AIRequest requestBody) {
        String jsonResponse;
        try {
            jsonResponse = aiLabWebClient.post()
                    .uri(apiUrl)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(requestBody)
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, response -> {
                        int status = response.statusCode().value();
                        return response.bodyToMono(String.class)
                                .defaultIfEmpty("")
                                .onErrorReturn("")
                                .flatMap(body -> Mono.<Throwable>error(AiLabException.fromHttpStatus(status, body)));
                    })
                    .bodyToMono(String.class)
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .block();
        } catch (AiLabException e) {
            throw e;
        } catch (Exception e) {
            throw classify(e);
        }

        return extractSql(jsonResponse);
    }

    private String extractSql(String jsonResponse) {
        if (jsonResponse == null || jsonResponse.isBlank()) {
            throw AiLabException.invalidResponse("empty response body", null);
        }

        JsonNode root;
        try {
            root = MAPPER.readTree(jsonResponse);
        } catch (JsonProcessingException e) {
            throw AiLabException.invalidResponse("response is not valid JSON", e);
        }

        JsonNode sqlNode = root.path("result").path("sql");
        if (sqlNode.isMissingNode() || sqlNode.isNull()) {
            throw AiLabException.invalidResponse("'result.sql' not found", null);
        }

        String sql = sqlNode.asText();
        if (sql == null || sql.isBlank()) {
            throw AiLabException.emptySql();
        }
        return sql;
    }

    /** Maps any low level failure (timeout, connection, TLS, parsing...) to an AiLabException. */
    private AiLabException classify(Exception e) {
        Throwable found = findInChain(e, t -> t instanceof AiLabException);
        if (found != null) {
            return (AiLabException) found;
        }

        found = findInChain(e, t -> t instanceof WebClientResponseException);
        if (found != null) {
            WebClientResponseException w = (WebClientResponseException) found;
            return AiLabException.fromHttpStatus(w.getStatusCode().value(), w.getResponseBodyAsString());
        }

        if (findInChain(e, t -> t instanceof TimeoutException
                || t instanceof SocketTimeoutException
                || t.getClass().getSimpleName().contains("Timeout")) != null) {
            return AiLabException.timeout(e);
        }

        if (findInChain(e, t -> t instanceof WebClientRequestException
                || t instanceof ConnectException
                || t instanceof UnknownHostException
                || t instanceof SSLException
                || t instanceof IOException) != null) {
            return AiLabException.connection(e);
        }

        if (findInChain(e, t -> t instanceof JsonProcessingException) != null) {
            return AiLabException.invalidResponse("response could not be parsed", e);
        }

        return AiLabException.unexpected(e);
    }

    private static Throwable findInChain(Throwable start, Predicate<Throwable> matcher) {
        Throwable t = start;
        int depth = 0;
        while (t != null && depth++ < 20) {
            if (matcher.test(t)) {
                return t;
            }
            if (t.getCause() == t) {
                break;
            }
            t = t.getCause();
        }
        return null;
    }
}
