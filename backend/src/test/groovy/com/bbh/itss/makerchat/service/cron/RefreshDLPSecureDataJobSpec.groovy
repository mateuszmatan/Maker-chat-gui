package com.bbh.itss.makerchat.service.cron

import com.bbh.itss.makerchat.service.exception.ServiceUnavailableException
import com.bbh.itss.makerchat.dlp.token.TokenizationDictionaryRegistry
import com.bbh.itss.makerchat.service.DlpSpringService
import spock.lang.Specification

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class RefreshDLPSecureDataJobSpec extends Specification {

    def secureDataServiceMock = Mock(DlpSpringService)
    def tokenizationDictionaryRegistryMock = Mock(TokenizationDictionaryRegistry)

    def refreshDLPSecureDataJob = new RefreshDLPSecureDataJob(secureDataServiceMock, tokenizationDictionaryRegistryMock)

    def cleanup() {
        refreshDLPSecureDataJob.stopStartUpLoad()
    }

    def "should refresh sensitive data"() {
        when: "refreshSensitiveData is triggered"

        refreshDLPSecureDataJob.refreshSensitiveData()

        then: "data is refreshed"
        1 * secureDataServiceMock.refreshSensitiveData() >> (["confidential source"] as Set)
        1 * tokenizationDictionaryRegistryMock.refreshTargetSourceDictionary(["confidential source"] as Set)
        refreshDLPSecureDataJob.entries == 1
        refreshDLPSecureDataJob.lastRefreshed != null
        refreshDLPSecureDataJob.lastFailure == null
    }

    def "nothing is known about the dictionary before the first load"() {
        expect:
        refreshDLPSecureDataJob.lastRefreshed == null
        refreshDLPSecureDataJob.entries == null
        refreshDLPSecureDataJob.lastFailure == null
    }

    def "a start-up load that the IDF service does not answer keeps the reason and leaves the dictionary as it is"() {
        given:
        secureDataServiceMock.loadSensitiveDataOnce() >> {
            throw new IllegalStateException("request failed", new ConnectException("Connection refused"))
        }

        when:
        refreshDLPSecureDataJob.loadOnce()
        refreshDLPSecureDataJob.loadOnce()

        then:
        noExceptionThrown()
        0 * tokenizationDictionaryRegistryMock._
        refreshDLPSecureDataJob.lastRefreshed == null
        refreshDLPSecureDataJob.lastFailure == "Connection refused"
    }

    def "a start-up load without an answering IDF service keeps the message that names the registered services"() {
        given:
        secureDataServiceMock.loadSensitiveDataOnce() >> { throw new ServiceUnavailableException(message) }

        when:
        refreshDLPSecureDataJob.loadOnce()

        then:
        refreshDLPSecureDataJob.lastRefreshed == null
        refreshDLPSecureDataJob.lastFailure == message

        where:
        message << ["No IDF service is registered.",
                    "IDF service is not responding (Connection refused). IDF service standby is not responding (HTTP 503)."]
    }

    def "the start-up load is repeated in the background until the IDF service answers and then stops"() {
        given:
        def attempts = new AtomicInteger()
        secureDataServiceMock.loadSensitiveDataOnce() >> {
            if (attempts.incrementAndGet() == 1) {
                throw new IllegalStateException("IDF service is starting")
            }
            ["confidential source", "bloomberg evaluations"] as Set
        }

        when:
        refreshDLPSecureDataJob.startUpLoad.scheduleWithFixedDelay(refreshDLPSecureDataJob.&loadOnce, 0, 20, TimeUnit.MILLISECONDS)

        then:
        refreshDLPSecureDataJob.startUpLoad.awaitTermination(5, TimeUnit.SECONDS)
        attempts.get() == 2
        refreshDLPSecureDataJob.entries == 2
        refreshDLPSecureDataJob.lastFailure == null
    }

    def "the load starts when the application is ready and does not hold the start"() {
        given:
        def asked = new CountDownLatch(1)
        def released = new CountDownLatch(1)
        secureDataServiceMock.loadSensitiveDataOnce() >> {
            asked.countDown()
            released.await(5, TimeUnit.SECONDS)
            ["bloomberg evaluations"] as Set
        }

        when:
        refreshDLPSecureDataJob.loadInBackgroundUntilIdfAnswers()

        then:
        asked.await(5, TimeUnit.SECONDS)
        refreshDLPSecureDataJob.lastRefreshed == null

        cleanup:
        released.countDown()
    }
}
