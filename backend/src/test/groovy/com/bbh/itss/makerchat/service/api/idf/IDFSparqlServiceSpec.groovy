package com.bbh.itss.makerchat.service.api.idf

import com.bbh.itss.makerchat.service.exception.ServiceUnavailableException
import com.bbh.ta.platform.monitoring.splunk.SplunkLogger
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.client.ClientRequest
import org.springframework.web.reactive.function.client.ClientResponse
import org.springframework.web.reactive.function.client.WebClient
import reactor.core.publisher.Mono
import spock.lang.Specification

class IDFSparqlServiceSpec extends Specification {

    static final String SPARQL = "SELECT ?fund ?nav WHERE { ?fund ?p ?nav }"

    ClientRequest sent

    private IDFSparqlService serviceAnswering(HttpStatus status, String body) {
        def client = WebClient.builder().exchangeFunction({ ClientRequest request ->
            sent = request
            Mono.just(ClientResponse.create(status).header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body(body).build())
        }).build()
        new IDFSparqlService(webClient: client, splunkLogger: Mock(SplunkLogger), baseUrl: "http://idf", querySparqlUri: "/sparql")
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

    def "an unavailable IDF service is reported with the text it answered"() {
        given:
        def service = serviceAnswering(HttpStatus.SERVICE_UNAVAILABLE, "IDF is restarting")

        when:
        service.querySparql(SPARQL)

        then:
        def failure = thrown(ServiceUnavailableException)
        failure.message == "IDF is restarting"
    }
}
