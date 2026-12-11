package com.bbh.itss.makerchat.service.api.idf

import com.bbh.ta.platform.monitoring.splunk.SplunkLogger
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.client.ClientRequest
import org.springframework.web.reactive.function.client.ClientResponse
import org.springframework.web.reactive.function.client.WebClient
import reactor.core.publisher.Mono
import spock.lang.Specification

class IDFSensitiveDataServiceSpec extends Specification {

    ClientRequest sent

    private IDFSensitiveDataService serviceAnswering(ClientResponse answer) {
        def client = WebClient.builder().exchangeFunction({ ClientRequest request ->
            sent = request
            Mono.just(answer)
        }).build()
        new IDFSensitiveDataService(webClientWithRetry: client, splunkLogger: Mock(SplunkLogger),
                baseUrl: "http://idf", querySensitiveUri: "/sensitive-data")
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
}
