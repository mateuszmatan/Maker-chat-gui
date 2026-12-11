package com.bbh.itss.makerchat.repository

import com.bbh.itss.makerchat.entity.chat.ChatGroup
import com.bbh.itss.makerchat.entity.Event
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager
import org.springframework.data.domain.PageRequest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.ContextConfiguration
import spock.lang.Specification

import java.time.LocalDateTime

@DataJpaTest
@EnableAutoConfiguration
@EntityScan(basePackages = "com.bbh.itss.makerchat.entity")
@ContextConfiguration(classes = [ChatGroupRepository.class, EventRepository.class])
@ActiveProfiles("test")
class ChatGroupRepositorySpec extends Specification {

    @Autowired
    ChatGroupRepository chatGroupRepository

    @Autowired
    TestEntityManager testEntityManager

    def "findByUserId - should correctly retrieve chat history"() {

        setup: "save test chats"
        def chatGroup1 = new ChatGroup().setCreatedTimestamp(LocalDateTime.now()).setUserId(1).setGroupName("First prompt...")
        def chatGroup2 = new ChatGroup().setCreatedTimestamp(LocalDateTime.now()).setUserId(2).setGroupName("Second prompt...")
        chatGroup1.addEvent(new Event().setUserId(1).setSessionId("sessionId1").setRequestId("requestId1").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql11"))
        chatGroup1.addEvent(new Event().setUserId(1).setSessionId("sessionId2").setRequestId("requestId2").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql111"))
        chatGroup2.addEvent(new Event().setUserId(2).setSessionId("sessionId3").setRequestId("requestId3").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql2"))
        chatGroup2.addEvent(new Event().setUserId(2).setSessionId("sessionId4").setRequestId("requestId4").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql22"))
        chatGroup2.addEvent(new Event().setUserId(2).setSessionId("sessionId5").setRequestId("requestId5").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql222"))
        chatGroup2.addEvent(new Event().setUserId(2).setSessionId("sessionId6").setRequestId("requestId6").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql2222"))
        List<ChatGroup> chats = [chatGroup1, chatGroup2]

        chatGroupRepository.saveAll(chats)

        when: "retrieving chats for a particular userId"
        def result = chatGroupRepository.findByUserId(1, PageRequest.of(0, 10))

        then: "records should be as expected"
        result.content.contains(chatGroup1)
        result.content.size() == 1
        result.content.get(0).getChatGroupEvents().size() == 2

        when: "retrieving chats for a particular userId"
        def result2 = chatGroupRepository.findByUserId(2, PageRequest.of(0, 10))

        then: "records should be as expected"
        result2.content.contains(chatGroup2)
        result2.content.size() == 1
        result2.content.get(0).getChatGroupEvents().size() == 4

        when: "retrieving chats for a non existing userId"
        def result3 = chatGroupRepository.findByUserId(3, PageRequest.of(0, 10))

        then: "records should be as expected"
        result3.content.isEmpty()
    }

    def "findByUserId - should correctly retrieve chat history"() {

        setup: "save test chats"
        def chatGroup1 = new ChatGroup().setCreatedTimestamp(LocalDateTime.now()).setUserId(1).setGroupName("First prompt...")
        def chatGroup2 = new ChatGroup().setCreatedTimestamp(LocalDateTime.now()).setUserId(2).setGroupName("Second prompt...")
        chatGroup1.addEvent(new Event().setUserId(1).setSessionId("sessionId1").setRequestId("requestId1").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql11"))
        chatGroup1.addEvent(new Event().setUserId(1).setSessionId("sessionId2").setRequestId("requestId2").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql111"))
        chatGroup2.addEvent(new Event().setUserId(2).setSessionId("sessionId3").setRequestId("requestId3").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql2"))
        chatGroup2.addEvent(new Event().setUserId(2).setSessionId("sessionId4").setRequestId("requestId4").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql22"))
        chatGroup2.addEvent(new Event().setUserId(2).setSessionId("sessionId5").setRequestId("requestId5").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql222"))
        chatGroup2.addEvent(new Event().setUserId(2).setSessionId("sessionId6").setRequestId("requestId6").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql2222"))
        List<ChatGroup> chats = [chatGroup1, chatGroup2]

        chatGroupRepository.saveAll(chats)

        when: "retrieving chats for a particular userId"
        def result = chatGroupRepository.findByUserId(1, PageRequest.of(0, 10))

        then: "records should be as expected"
        result.content.contains(chatGroup1)
        result.content.size() == 1
        result.content.get(0).getChatGroupEvents().size() == 2

        when: "retrieving chats for a particular userId"
        def result2 = chatGroupRepository.findByUserId(2, PageRequest.of(0, 10))

        then: "records should be as expected"
        result2.content.contains(chatGroup2)
        result2.content.size() == 1
        result2.content.get(0).getChatGroupEvents().size() == 4

        when: "retrieving chats for a non existing userId"
        def result3 = chatGroupRepository.findByUserId(3, PageRequest.of(0, 10))

        then: "records should be as expected"
        result3.content.isEmpty()
    }

    def "should correctly retrieve defined number of chats"() {

        setup: "save test chats"
        def chatGroup1 = new ChatGroup().setCreatedTimestamp(LocalDateTime.now()).setUserId(1).setGroupName("First prompt...")
        def chatGroup2 = new ChatGroup().setCreatedTimestamp(LocalDateTime.now()).setUserId(1).setGroupName("Second prompt...")
        def chatGroup3 = new ChatGroup().setCreatedTimestamp(LocalDateTime.now()).setUserId(1).setGroupName("Third prompt...")
        def chatGroup4 = new ChatGroup().setCreatedTimestamp(LocalDateTime.now()).setUserId(1).setGroupName("Fourth prompt...")
        def chatGroup5 = new ChatGroup().setCreatedTimestamp(LocalDateTime.now()).setUserId(1).setGroupName("Fifth prompt...")
        def chatGroup6 = new ChatGroup().setCreatedTimestamp(LocalDateTime.now()).setUserId(1).setGroupName("Sixth prompt...")
        chatGroup1.addEvent(new Event().setUserId(1).setSessionId("sessionId1").setRequestId("requestId1").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql1"))
        chatGroup2.addEvent(new Event().setUserId(1).setSessionId("sessionId2").setRequestId("requestId2").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql2"))
        chatGroup3.addEvent(new Event().setUserId(1).setSessionId("sessionId3").setRequestId("requestId3").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql3"))
        chatGroup4.addEvent(new Event().setUserId(1).setSessionId("sessionId4").setRequestId("requestId4").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql4"))
        chatGroup5.addEvent(new Event().setUserId(1).setSessionId("sessionId5").setRequestId("requestId5").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql5"))
        chatGroup6.addEvent(new Event().setUserId(1).setSessionId("sessionId6").setRequestId("requestId6").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql6"))
        List<ChatGroup> chats = [chatGroup1, chatGroup2, chatGroup3, chatGroup4, chatGroup5, chatGroup6]

        chatGroupRepository.saveAll(chats)

        when: "retrieving chats for a particular userId should return defined number of chats"
        def result = chatGroupRepository.findByUserId(1, PageRequest.of(0, pageSize))

        then: "retrieved number of records should be as expected"
        result.content.size() == resultsCount

        where:
        pageSize | resultsCount
        2        | 2
        4        | 4
        6        | 6
        10       | 6
    }

    def "findByGroupId - should correctly retrieve a single chat"() {

        setup: "save test chats"
        def chatGroup1 = new ChatGroup().setCreatedTimestamp(LocalDateTime.now()).setUserId(1).setGroupName("First prompt...")
        def chatGroup2 = new ChatGroup().setCreatedTimestamp(LocalDateTime.now()).setUserId(1).setGroupName("Second prompt...")

        List<Event> chatGroup1Events = List.of(new Event().setUserId(1).setSessionId("sessionId1").setRequestId("requestId1").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql1"),
                new Event().setUserId(1).setSessionId("sessionId2").setRequestId("requestId2").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql2"),
                new Event().setUserId(1).setSessionId("sessionId3").setRequestId("requestId3").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql3"),
                new Event().setUserId(1).setSessionId("sessionId4").setRequestId("requestId4").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql4")
        )
        for (Event event : chatGroup1Events) {
            chatGroup1.addEvent(event)
        }

        chatGroup2.addEvent(new Event().setUserId(1).setSessionId("sessionId5").setRequestId("requestId5").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql5"))
        chatGroup2.addEvent(new Event().setUserId(1).setSessionId("sessionId6").setRequestId("requestId6").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql6"))


        def savedChat = chatGroupRepository.save(chatGroup1)
        chatGroupRepository.save(chatGroup2)

        when: "retrieving chats for a particular groupId should return a specific chat group with connected events"
        def result = chatGroupRepository.findByGroupId(savedChat.groupId)

        then: "dataTable should be as expected"

        result.userId == 1
        result.getGroupName() == "First prompt..."
        result.getChatGroupEvents().size() == 4
        result.getChatGroupEvents().containsAll(chatGroup1Events)

    }

    def "findByGroupId - should return null for non existing groupId"() {

        setup: "save test chats"
        def chatGroup = new ChatGroup().setCreatedTimestamp(LocalDateTime.now()).setUserId(1).setGroupName("First prompt...")

        List<Event> chatGroupEvents = List.of(new Event().setUserId(1).setSessionId("sessionId1").setRequestId("requestId1").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql1"),
                new Event().setUserId(1).setSessionId("sessionId2").setRequestId("requestId2").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql2"),
                new Event().setUserId(1).setSessionId("sessionId3").setRequestId("requestId3").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql3"),
                new Event().setUserId(1).setSessionId("sessionId4").setRequestId("requestId4").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql4")
        )
        for (Event event : chatGroupEvents) {
            chatGroup.addEvent(event)
        }

        chatGroupRepository.save(chatGroup)

        when: "retrieving chats for a particular groupId should return a specific chat group with connected events"
        def result = chatGroupRepository.findByGroupId(2)

        then: "dataTable should be as expected"

        result == null

    }
}
