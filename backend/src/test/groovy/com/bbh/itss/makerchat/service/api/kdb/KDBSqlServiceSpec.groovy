package com.bbh.itss.makerchat.service.api.kdb

import com.bbh.itss.makerchat.service.exception.KdbQueryException
import com.bbh.itss.makerchat.service.exception.ServiceUnavailableException
import com.bbh.ta.platform.monitoring.splunk.SplunkLogger
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.client.ClientRequest
import org.springframework.web.reactive.function.client.ClientResponse
import org.springframework.web.reactive.function.client.WebClient
import reactor.core.publisher.Mono
import spock.lang.Specification
import spock.lang.Unroll

import java.time.Duration

class KDBSqlServiceSpec extends Specification {

    ClientRequest sent

    private KDBSqlService serviceAnswering(Mono<ClientResponse> answer, Duration timeout = Duration.ofSeconds(5)) {
        def client = WebClient.builder().exchangeFunction({ ClientRequest request ->
            sent = request
            answer
        }).build()
        new KDBSqlService(webClient: client, splunkLogger: Mock(SplunkLogger), objectMapper: new ObjectMapper(),
                baseUrl: "http://data-service", querySqlUri: "/api/kdb/query", dataServiceTimeout: timeout)
    }

    private static Mono<ClientResponse> json(HttpStatus status, String body) {
        Mono.just(ClientResponse.create(status).header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body(body).build())
    }

    def "the SQL is posted with the request id and the answer is mapped"() {
        given:
        def service = serviceAnswering(json(HttpStatus.OK,
                '{"columns":["a"],"dataTable":[{"a":"1"}],"executedSql":"SELECT a","rowCount":1}'))

        when:
        def response = service.querySql("http://data-service/api/kdb/query", "SELECT a", "req-1")

        then:
        response.columns == ["a"]
        response.dataTable == [[a: "1"]]
        response.executedSql == "SELECT a"
        sent.url().toString() == "http://data-service/api/kdb/query"
        sent.headers().getFirst("X-Request-Id") == "req-1"
        sent.headers().getContentType() == MediaType.APPLICATION_JSON
    }

    def "the default endpoint is used and no request id header is sent without an id"() {
        given:
        def service = serviceAnswering(json(HttpStatus.OK, '{"columns":[],"dataTable":[]}'))

        when:
        service.querySql("SELECT a")

        then:
        sent.url().toString() == "http://data-service/api/kdb/query"
        !sent.headers().containsKey("X-Request-Id")
    }

    def "an error answer carries the message and the executed statement reported by the data service"() {
        given:
        def service = serviceAnswering(json(HttpStatus.INTERNAL_SERVER_ERROR,
                '{"error":"type mismatch","executedKdbSql":"select from t"}'))

        when:
        service.querySql("http://data-service/api/kdb/query", "SELECT a", null)

        then:
        def failure = thrown(KdbQueryException)
        failure.kdbError == "type mismatch"
        failure.kdbSql == "select from t"
        failure.sql == "SELECT a"
        failure.httpStatus == 500
    }

    def "an error answer that is not JSON is reported with its status"() {
        given:
        def service = serviceAnswering(json(HttpStatus.INTERNAL_SERVER_ERROR, "<html>Server error</html>"))

        when:
        service.querySql("http://data-service/api/kdb/query", "SELECT a", null)

        then:
        def failure = thrown(KdbQueryException)
        failure.kdbError.startsWith("KDB service returned HTTP 500")
        failure.kdbSql == null
    }

    @Unroll
    def "HTTP #status in front of the data service means that the service is not available"() {
        given:
        def service = serviceAnswering(json(status, body))

        when:
        service.querySql("http://data-service/api/kdb/query", "SELECT a", null)

        then:
        def failure = thrown(ServiceUnavailableException)
        failure.message == reason

        where:
        status                         | body                       || reason
        HttpStatus.BAD_GATEWAY         | "<html>Bad gateway</html>" || "HTTP 502: <html>Bad gateway</html>"
        HttpStatus.SERVICE_UNAVAILABLE | "maintenance"              || "HTTP 503: maintenance"
        HttpStatus.GATEWAY_TIMEOUT     | ""                         || "HTTP 504"
    }

    def "a data service that does not answer in time is reported instead of blocking the request"() {
        given:
        def service = serviceAnswering(Mono.never(), Duration.ofSeconds(1))

        when:
        service.querySql("http://data-service/api/kdb/query", "SELECT a", null)

        then:
        def failure = thrown(ServiceUnavailableException)
        failure.message == "no answer within 1 seconds"
    }
}
