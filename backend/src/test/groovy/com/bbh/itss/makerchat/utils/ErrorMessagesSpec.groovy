package com.bbh.itss.makerchat.utils

import spock.lang.Specification

class ErrorMessagesSpec extends Specification {

    def "the message of the deepest cause is reported"() {
        given:
        def failure = new RuntimeException("request failed", new IllegalStateException("retries exhausted",
                new ConnectException("Connection refused")))

        expect:
        ErrorMessages.rootMessage(failure) == "Connection refused"
    }

    def "a cause without a message is reported by its type"() {
        expect:
        ErrorMessages.rootMessage(new RuntimeException("request failed", new InterruptedException())) == "InterruptedException"
        ErrorMessages.rootMessage(new IllegalStateException("  ")) == "IllegalStateException"
    }

    def "a missing failure is reported as unknown"() {
        expect:
        ErrorMessages.rootMessage(null) == "unknown error"
    }

    def "a connection failure is named plainly whatever the transport adds: #rootCause"() {
        expect:
        ErrorMessages.connectionFailure(new IllegalStateException("request failed", rootCause)) == reason

        where:
        rootCause                                                                               || reason
        new ConnectException("Connection refused")                                              || "Connection refused"
        new ConnectException("finishConnect(..) failed with error(-111): Connection refused")   || "Connection refused"
        new ConnectException("Connection refused: getsockopt")                                  || "Connection refused"
        new ConnectException("connection timed out after 30000 ms")                             || "Connection timed out"
        new IOException("recvAddress(..) failed: Connection reset by peer")                     || "Connection reset"
        new IOException("Connection prematurely closed BEFORE response")                        || "Connection prematurely closed"
        new UnknownHostException("Failed to resolve 'kdb' after 2 queries")                     || "Unknown host"
        new UnknownHostException("kdb").tap { initCause(new IOException("Query failed")) }    || "Unknown host"
        new IllegalArgumentException("no healthy upstream")                                     || "no healthy upstream"
        new InterruptedException()                                                              || "InterruptedException"
    }

    def "a service that is not responding is named with the reason when one is known"() {
        expect:
        ErrorMessages.notResponding("KDB service", reason) == message

        where:
        reason               || message
        "Connection refused" || "KDB service is not responding (Connection refused)."
        "  "                 || "KDB service is not responding."
        null                 || "KDB service is not responding."
    }

    def "text is flattened to one line and cut to the default length"() {
        given:
        def stackTraceLikeText = "line one\n\tline two   line three " + "x" * 400

        when:
        def shortened = ErrorMessages.abbreviate(stackTraceLikeText)

        then:
        shortened.startsWith("line one line two line three xxx")
        shortened.endsWith("...")
        shortened.length() == 303
    }

    def "short text is only trimmed and missing text becomes empty"() {
        expect:
        ErrorMessages.abbreviate("  type mismatch  ") == "type mismatch"
        ErrorMessages.abbreviate(null) == ""
        ErrorMessages.abbreviate("type mismatch", 4) == "type..."
    }
}
