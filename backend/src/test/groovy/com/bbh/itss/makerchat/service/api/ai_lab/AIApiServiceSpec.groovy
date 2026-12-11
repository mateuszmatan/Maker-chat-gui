package com.bbh.itss.makerchat.service.api.ai_lab

import com.bbh.itss.makerchat.dto.ai.AIParams
import com.bbh.itss.makerchat.dto.ai.AIRequest
import com.bbh.itss.makerchat.service.exception.AiLabException
import com.bbh.itss.makerchat.service.exception.AiLabException.Reason
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.client.ClientRequest
import org.springframework.web.reactive.function.client.ClientResponse
import org.springframework.web.reactive.function.client.WebClient
import reactor.core.publisher.Mono
import spock.lang.Specification
import spock.lang.Unroll

class AIApiServiceSpec extends Specification {

    ClientRequest sent
    def request = new AIRequest("workflow", "space", new AIParams("Total volume in 2026?", "Answer with SQL"))

    private AIApiService serviceAnswering(Mono<ClientResponse> answer, long timeoutSeconds = 5) {
        def client = WebClient.builder().exchangeFunction({ ClientRequest outgoing ->
            sent = outgoing
            answer
        }).build()
        def service = new AIApiService(client)
        service.apiUrl = "http://ai-lab/workflows/run"
        service.bearerToken = "issued-for-tests"
        service.timeoutSeconds = timeoutSeconds
        service
    }

    private static Mono<ClientResponse> answer(int status, String body) {
        Mono.just(ClientResponse.create(HttpStatus.valueOf(status))
                .header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body(body).build())
    }

    def "the generated SQL is taken from the answer and the call is authorised with the configured bearer value"() {
        given:
        def service = serviceAnswering(answer(200, '{"result":{"sql":"SELECT currency_pair FROM fx_trades"}}'))

        expect:
        service.callAIApi(request) == "SELECT currency_pair FROM fx_trades"
        sent.url().toString() == "http://ai-lab/workflows/run"
        sent.headers().getFirst("Authorization") == "Bearer issued-for-tests"
        sent.headers().getContentType() == MediaType.APPLICATION_JSON
    }

    @Unroll
    def "HTTP #status from the AI service is reported as #reason"() {
        given:
        def service = serviceAnswering(answer(status, "upstream said no"))

        when:
        service.callAIApi(request)

        then:
        def failure = thrown(AiLabException)
        failure.reason == reason
        failure.httpStatus == status
        failure.userMessage.contains(userMessagePart)
        failure.message == "AI service returned HTTP $status: upstream said no"

        where:
        status | reason              | userMessagePart
        401    | Reason.UNAUTHORIZED | "rejected our credentials (HTTP 401)"
        403    | Reason.UNAUTHORIZED | "rejected our credentials (HTTP 403)"
        408    | Reason.TIMEOUT      | "did not answer in time (HTTP 408)"
        504    | Reason.TIMEOUT      | "did not answer in time (HTTP 504)"
        429    | Reason.RATE_LIMITED | "too many requests (HTTP 429)"
        503    | Reason.UNAVAILABLE  | "temporarily unavailable (HTTP 503)"
        500    | Reason.SERVER_ERROR | "internal error (HTTP 500)"
        502    | Reason.SERVER_ERROR | "internal error (HTTP 502)"
        400    | Reason.CLIENT_ERROR | "rejected the request (HTTP 400)"
        404    | Reason.CLIENT_ERROR | "rejected the request (HTTP 404)"
    }

    def "an error answer without a body is reported with its status only"() {
        given:
        def service = serviceAnswering(answer(500, ""))

        when:
        service.callAIApi(request)

        then:
        def failure = thrown(AiLabException)
        failure.message == "AI service returned HTTP 500"
    }

    @Unroll
    def "an answer with #description is reported as #reason"() {
        given:
        def service = serviceAnswering(answer(200, body))

        when:
        service.callAIApi(request)

        then:
        def failure = thrown(AiLabException)
        failure.reason == reason
        failure.httpStatus == null
        failure.userMessage.contains(userMessagePart)

        where:
        description          | body                       | reason                  | userMessagePart
        "no body"            | ""                         | Reason.INVALID_RESPONSE | "empty response body"
        "text that is no JSON" | "<html>Gateway</html>"   | Reason.INVALID_RESPONSE | "response is not valid JSON"
        "no SQL field"       | '{"result":{}}'            | Reason.INVALID_RESPONSE | "'result.sql' not found"
        "a null SQL field"   | '{"result":{"sql":null}}'  | Reason.INVALID_RESPONSE | "'result.sql' not found"
        "a blank SQL field"  | '{"result":{"sql":"  "}}'  | Reason.EMPTY_SQL        | "empty SQL statement"
    }

    def "an AI service that does not answer in time is reported as a timeout"() {
        given:
        def service = serviceAnswering(Mono.never(), 1)

        when:
        service.callAIApi(request)

        then:
        def failure = thrown(AiLabException)
        failure.reason == Reason.TIMEOUT
        failure.userMessage == "The AI service did not answer in time. Please try again."
    }

    def "an AI service that cannot be reached is reported with the network reason"() {
        given:
        def service = serviceAnswering(Mono.error(new ConnectException("Connection refused")))

        when:
        service.callAIApi(request)

        then:
        def failure = thrown(AiLabException)
        failure.reason == Reason.CONNECTION
        failure.userMessage == "The AI service could not be reached (Connection refused). Please try again later."
        failure.message == "AI service connection failure: Connection refused"
    }

    def "any other failure is reported as unexpected with its cause"() {
        given:
        def service = serviceAnswering(Mono.error(new IllegalStateException("codec not configured")))

        when:
        service.callAIApi(request)

        then:
        def failure = thrown(AiLabException)
        failure.reason == Reason.UNEXPECTED
        failure.userMessage == "Unexpected error while calling the AI service (codec not configured)."
        failure.cause instanceof IllegalStateException
    }
}
