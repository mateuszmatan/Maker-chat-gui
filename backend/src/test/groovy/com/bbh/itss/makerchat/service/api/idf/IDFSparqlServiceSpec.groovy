package com.bbh.itss.makerchat.service.api.idf

import com.bbh.itss.makerchat.service.exception.ServiceUnavailableException
import com.bbh.ta.platform.monitoring.splunk.SplunkLogger
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.client.ClientRequest
import org.springframework.web.reactive.function.client.ClientResponse
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientRequestException
import reactor.core.publisher.Mono
import spock.lang.Specification
import spock.lang.Unroll

import java.time.Duration

class IDFSparqlServiceSpec extends Specification {

    static final String SPARQL = "SELECT ?fund ?nav WHERE { ?fund ?p ?nav }"

    ClientRequest sent

    private IDFSparqlService serviceAnswering(HttpStatus status, String body) {
        serviceReceiving(Mono.just(ClientResponse.create(status).header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body(body).build()))
    }

    private IDFSparqlService serviceReceiving(Mono<ClientResponse> answer) {
        def client = WebClient.builder().exchangeFunction({ ClientRequest request ->
            sent = request
            answer
        }).build()
        new IDFSparqlService(webClient: client, splunkLogger: Mock(SplunkLogger), baseUrl: "http://idf", querySparqlUri: "/sparql",
                dataServiceTimeout: Duration.ofSeconds(1))
    }

    def "the query is posted as plain text and the rows of the answer are returned"() {
        given:
        def service = serviceAnswering(HttpStatus.OK, '[{"fund":"A","nav":"100.25"},{"fund":"B","nav":"99"}]')

        expect:
        service.querySparql(SPARQL) == [[fund: "A", nav: "100.25"], [fund: "B", nav: "99"]]
        sent.url().toString() == "http://idf/sparql"
        sent.method().name() == "POST"
        sent.headers().getFirst("Content-Type") == MediaType.TEXT_PLAIN_VALUE
    }

    @Unroll
    def "HTTP #status.value() of the IDF service is reported as a service that is not responding"() {
        given:
        def service = serviceAnswering(status, body)

        when:
        service.querySparql(SPARQL)

        then:
        def failure = thrown(ServiceUnavailableException)
        failure.message == message

        where:
        status                         | body                || message
        HttpStatus.SERVICE_UNAVAILABLE | "IDF is restarting" || "IDF service is not responding (HTTP 503: IDF is restarting)."
        HttpStatus.BAD_GATEWAY         | ""                  || "IDF service is not responding (HTTP 502)."
        HttpStatus.GATEWAY_TIMEOUT     | ""                  || "IDF service is not responding (HTTP 504)."
    }

    def "an IDF service that does not answer in time is reported instead of blocking the request"() {
        given:
        def service = serviceReceiving(Mono.never())

        when:
        service.querySparql(SPARQL)

        then:
        def failure = thrown(ServiceUnavailableException)
        failure.message == "IDF service is not responding (no answer within 1 seconds)."
    }

    def "an IDF service that cannot be reached is reported with the network reason"() {
        given:
        def service = serviceReceiving(Mono.error(new WebClientRequestException(new ConnectException("Connection refused"),
                HttpMethod.POST, URI.create("http://idf/sparql"), new org.springframework.http.HttpHeaders())))

        when:
        service.querySparql(SPARQL)

        then:
        def failure = thrown(ServiceUnavailableException)
        failure.message == "IDF service is not responding (Connection refused)."
    }
}
