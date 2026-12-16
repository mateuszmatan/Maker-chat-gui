package com.bbh.itss.makerchat.service.api.idf

import com.bbh.itss.makerchat.entity.service.BackendService
import com.bbh.itss.makerchat.entity.service.BackendServiceType
import com.bbh.itss.makerchat.service.admin.BackendServiceRegistry
import com.bbh.itss.makerchat.service.exception.ServiceUnavailableException
import com.bbh.ta.platform.monitoring.splunk.SplunkLogger
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.client.ClientRequest
import org.springframework.web.reactive.function.client.ClientResponse
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientRequestException
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import reactor.core.publisher.Mono
import spock.lang.Specification

import java.time.Duration

class IDFSensitiveDataServiceSpec extends Specification {

    static final BackendService IDF = new BackendService(serviceId: 3L, name: "IDF service", type: BackendServiceType.IDF, domainId: 3L,
            endpointUrl: "http://idf/api/query", healthUrl: "/actuator/health", port: 8089)
    static final BackendService STANDBY_IDF = new BackendService(serviceId: 4L, name: "IDF service standby", type: BackendServiceType.IDF,
            domainId: 3L, endpointUrl: "http://idf-standby/api/query", healthUrl: "/actuator/health", port: 8089)

    ClientRequest sent
    List<BackendService> registered = [IDF]
    def registry = Stub(BackendServiceRegistry) {
        ofType(BackendServiceType.IDF) >> { registered }
    }

    private IDFSensitiveDataService serviceAnswering(ClientResponse answer) {
        serviceReceiving(Mono.just(answer))
    }

    private IDFSensitiveDataService serviceReceiving(Mono<ClientResponse> answer, WebClient clientForRepeatedRequests = null) {
        def client = WebClient.builder().exchangeFunction({ ClientRequest request ->
            sent = request
            answer
        }).build()
        new IDFSensitiveDataService(webClientWithRetry: clientForRepeatedRequests ?: client, webClient: client,
                splunkLogger: Mock(SplunkLogger), registry: registry, querySensitiveUri: "/sensitive-data",
                dataServiceTimeout: Duration.ofSeconds(1))
    }

    def "the sensitive terms are read from the registered IDF service on its port without duplicates"() {
        given:
        def service = serviceAnswering(ClientResponse.create(HttpStatus.OK)
                .header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body('["source one","source two","source one"]').build())

        expect:
        service.querySecureDataWithRetry() == ["source one", "source two"] as Set
        sent.url().toString() == "http://idf:8089/sensitive-data"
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
        sent.url().toString() == "http://idf:8089/sensitive-data"
    }

    def "a single request gives up when the IDF service does not answer in time"() {
        given:
        def service = serviceReceiving(Mono.never())

        when:
        service.querySecureDataOnce()

        then:
        def unavailable = thrown(ServiceUnavailableException)
        unavailable.message == "IDF service is not responding (no answer within 1 seconds)."
    }

    def "a single request reports the answer of a failing IDF service"() {
        given:
        def service = serviceAnswering(ClientResponse.create(HttpStatus.SERVICE_UNAVAILABLE).build())

        when:
        service.querySecureDataOnce()

        then:
        def unavailable = thrown(ServiceUnavailableException)
        unavailable.message.startsWith("IDF service is not responding (")
    }

    def "without a registered IDF service the terms cannot be read and nothing is sent"() {
        given:
        registered = []
        def service = serviceAnswering(ClientResponse.create(HttpStatus.OK).build())

        when:
        service.querySecureDataOnce()

        then:
        def unavailable = thrown(ServiceUnavailableException)
        unavailable.message == "No IDF service is registered."
        sent == null
    }

    def "when the first IDF service cannot be reached the terms are read from the next one"() {
        given:
        registered = [IDF, STANDBY_IDF]
        List<String> asked = []
        def client = WebClient.builder().exchangeFunction({ ClientRequest request ->
            asked << request.url().toString()
            request.url().host == "idf"
                    ? Mono.error(new WebClientRequestException(new ConnectException("Connection refused"), HttpMethod.GET, request.url(), HttpHeaders.EMPTY))
                    : Mono.just(ClientResponse.create(HttpStatus.OK).header("Content-Type", MediaType.APPLICATION_JSON_VALUE).body('["source two"]').build())
        }).build()
        def service = new IDFSensitiveDataService(webClientWithRetry: client, webClient: client, splunkLogger: Mock(SplunkLogger),
                registry: registry, querySensitiveUri: "/sensitive-data", dataServiceTimeout: Duration.ofSeconds(1))

        expect:
        service.querySecureDataOnce() == ["source two"] as Set
        asked == ["http://idf:8089/sensitive-data", "http://idf-standby:8089/sensitive-data"]
    }

    def "when no IDF service answers each one is named with its reason"() {
        given:
        registered = [IDF, STANDBY_IDF]
        def service = serviceReceiving(Mono.error(new WebClientRequestException(new ConnectException("Connection refused"),
                HttpMethod.GET, URI.create("http://idf"), HttpHeaders.EMPTY)))

        when:
        service.querySecureDataWithRetry()

        then:
        def unavailable = thrown(ServiceUnavailableException)
        unavailable.message == "IDF service is not responding (Connection refused). IDF service standby is not responding (Connection refused)."
    }
}
