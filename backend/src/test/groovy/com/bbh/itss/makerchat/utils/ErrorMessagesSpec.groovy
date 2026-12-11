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
