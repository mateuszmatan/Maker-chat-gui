package com.bbh.itss.makerchat.repository


import com.bbh.itss.makerchat.entity.Event
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.ContextConfiguration
import spock.lang.Specification

import java.time.LocalDateTime

@DataJpaTest
@EnableAutoConfiguration
@EntityScan(basePackages = "com.bbh.itss.makerchat.entity")
@ContextConfiguration(classes = [EventRepository.class])
@ActiveProfiles("test")
class EventRepositorySpec extends Specification {

    @Autowired
    EventRepository eventRepository

    def setup() {
        def event = new Event()
        event.setUserId(1)
        event.setSessionId("sessionId1")
        event.setRequestId("requestId1")
        event.setRequestTimestamp(LocalDateTime.now())
        event.setResponseFromLLM("sparql11")

        eventRepository.save(event)
    }

    def "findByEventId - should correctly retrieve event"() {
        when: "retrieving an event by configId should return a valid event entity"
        def result = eventRepository.findByEventId(1)

        then: "config should be present and match setup config object"
        result.isPresent()
        def unwrappedResult = result.get()
        unwrappedResult.eventId == 1
        unwrappedResult.sessionId == "sessionId1"
        unwrappedResult.responseFromLLM == "sparql11"
    }

    def "findByEventId - should return Optional empty for non existing eventId"() {
        when: "retrieving event by configId"
        def result = eventRepository.findByEventId(9999)

        then: "event should not be present"
        !result.isPresent()
    }
}
