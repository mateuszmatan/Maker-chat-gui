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

import java.time.Duration

class IDFSensitiveDataServiceSpec extends Specification {

    ClientRequest sent

    private IDFSensitiveDataService serviceAnswering(ClientResponse answer) {
        serviceReceiving(Mono.just(answer))
    }

    private IDFSensitiveDataService serviceReceiving(Mono<ClientResponse> answer, WebClient clientForRepeatedRequests = null) {
        def client = WebClient.builder().exchangeFunction({ ClientRequest request ->
            sent = request
            answer
        }).build()
        new IDFSensitiveDataService(webClientWithRetry: clientForRepeatedRequests ?: client, webClient: client,
                splunkLogger: Mock(SplunkLogger), baseUrl: "http://idf", querySensitiveUri: "/sensitive-data",
                dataServiceTimeout: Duration.ofSeconds(1))
    }

    def "the sensitive terms are read from the IDF service without duplicates"() {
        given:
        def service = serviceAnswering(ClientResponse.create(HttpStatus.OK)
                .header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body('["source one","source two","source one"]').build())

        expect:
        service.querySecureDataWithRetry() == ["source one", "source two"] as Set
        sent.url().toString() == "http://idf/sensitive-data"
        sent.method().name() == "GET"
    }

    def "an answer without content means that there are no sensitive terms"() {
        given:
        def service = serviceAnswering(ClientResponse.create(HttpStatus.OK).build())

        expect:
        service.querySecureDataWithRetry() == [] as Set
    }

    def "a single request reads the same terms through the client that does not repeat a request"() {
        given:
        def clientForRepeatedRequests = WebClient.builder().exchangeFunction({ ClientRequest request ->
            Mono.error(new IllegalStateException("the client that repeats requests must not be used"))
        }).build()
        def service = serviceReceiving(Mono.just(ClientResponse.create(HttpStatus.OK)
                .header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body('["source one"]').build()), clientForRepeatedRequests)

        expect:
        service.querySecureDataOnce() == ["source one"] as Set
        sent.url().toString() == "http://idf/sensitive-data"
    }

    def "a single request gives up when the IDF service does not answer in time"() {
        given:
        def service = serviceReceiving(Mono.never())

        when:
        service.querySecureDataOnce()

        then:
        def unavailable = thrown(ServiceUnavailableException)
        unavailable.message == "no answer within 1 seconds"
    }

    def "a single request reports the answer of a failing IDF service"() {
        given:
        def service = serviceAnswering(ClientResponse.create(HttpStatus.SERVICE_UNAVAILABLE).build())

        when:
        service.querySecureDataOnce()

        then:
        thrown(RuntimeException)
    }
}
