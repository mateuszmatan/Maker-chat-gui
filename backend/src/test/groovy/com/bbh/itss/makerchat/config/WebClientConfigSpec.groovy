package com.bbh.itss.makerchat.config

import com.sun.net.httpserver.HttpServer
import org.springframework.http.HttpStatus
import org.springframework.web.reactive.function.client.ClientRequest
import org.springframework.web.reactive.function.client.ClientResponse
import reactor.core.publisher.Mono
import spock.lang.AutoCleanup
import spock.lang.Specification

import java.util.concurrent.atomic.AtomicInteger

class WebClientConfigSpec extends Specification {

    static final int DEFAULT_BUFFER_LIMIT_BYTES = 256 * 1024

    @AutoCleanup("stop")
    StoppableServer server

    def config = new WebClientConfig(maxRetries: 2, delayMs: 10)

    static class StoppableServer {
        HttpServer http

        void stop() {
            http.stop(0)
        }

        String url() {
            "http://localhost:${http.address.port}/answer"
        }
    }

    private StoppableServer serverAnswering(byte[] body) {
        def http = HttpServer.create(new InetSocketAddress("localhost", 0), 0)
        http.createContext("/answer") { exchange ->
            exchange.sendResponseHeaders(200, body.length)
            exchange.responseBody.withCloseable { it.write(body) }
        }
        http.start()
        new StoppableServer(http: http)
    }

    def "answers that are larger than the default buffer limit of the client are accepted"() {
        given:
        server = serverAnswering(("x" * (DEFAULT_BUFFER_LIMIT_BYTES * 2)).bytes)

        expect:
        config.webClient().get().uri(server.url()).retrieve().bodyToMono(String).block().length() == DEFAULT_BUFFER_LIMIT_BYTES * 2
        config.webClientWithRetry().get().uri(server.url()).retrieve().bodyToMono(String).block().length() == DEFAULT_BUFFER_LIMIT_BYTES * 2
    }

    def "a request that fails on the network is repeated the configured number of times"() {
        given:
        def attempts = new AtomicInteger()
        def client = config.webClientWithRetry().mutate().exchangeFunction({ ClientRequest request ->
            Mono.defer {
                attempts.incrementAndGet() <= failures
                        ? Mono.<ClientResponse> error(new ConnectException("Connection refused"))
                        : Mono.just(ClientResponse.create(HttpStatus.OK).body("recovered").build())
            }
        }).build()

        when:
        def answer = null
        def failure = null
        try {
            answer = client.get().uri("http://data-service/answer").retrieve().bodyToMono(String).block()
        } catch (RuntimeException exhausted) {
            failure = exhausted
        }

        then:
        answer == expectedAnswer
        (failure != null) == givesUp
        attempts.get() == expectedAttempts

        where:
        failures | expectedAnswer | givesUp | expectedAttempts
        0        | "recovered"    | false   | 1
        2        | "recovered"    | false   | 3
        3        | null           | true    | 3
    }
}
