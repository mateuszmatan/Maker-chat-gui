package com.bbh.itss.makerchat.repository


import com.bbh.itss.makerchat.entity.Event
import com.bbh.itss.makerchat.entity.chat.ChatGroup
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager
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

    @Autowired
    TestEntityManager entityManager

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

    def "findUsedConfigVersions - returns the prompt versions that the events of the domain refer to"() {
        given:
        storeEvent(2L, 1L)
        storeEvent(2L, 1L)
        storeEvent(2L, 3L)
        storeEvent(2L, null)
        storeEvent(3L, 7L)

        expect:
        eventRepository.findUsedConfigVersions(2L) == [1L, 3L] as Set
        eventRepository.findUsedConfigVersions(3L) == [7L] as Set
        eventRepository.findUsedConfigVersions(4L).isEmpty()
    }

    def "existsByChatGroupDomainIdAndActiveConfigVersion - tells whether an event of the domain refers to the prompt version"() {
        given:
        storeEvent(2L, 1L)
        storeEvent(3L, 7L)

        expect:
        eventRepository.existsByChatGroupDomainIdAndActiveConfigVersion(2L, 1L)
        !eventRepository.existsByChatGroupDomainIdAndActiveConfigVersion(2L, 7L)
        !eventRepository.existsByChatGroupDomainIdAndActiveConfigVersion(3L, 1L)
    }

    private void storeEvent(Long domainId, Long promptVersion) {
        def chat = entityManager.persist(new ChatGroup(domainId: domainId, groupName: "chat", createdTimestamp: LocalDateTime.now()))
        eventRepository.save(new Event(chatGroup: chat, sessionId: "session", requestId: UUID.randomUUID().toString(),
                requestTimestamp: LocalDateTime.now(), activeConfigVersion: promptVersion))
    }
}
