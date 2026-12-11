package com.bbh.itss.makerchat.service

import com.bbh.itss.makerchat.dto.ChatRequest
import com.bbh.itss.makerchat.entity.chat.ChatGroup
import com.bbh.itss.makerchat.entity.config.Config
import com.bbh.itss.makerchat.entity.Event
import com.bbh.itss.makerchat.repository.ChatGroupRepository
import com.bbh.itss.makerchat.repository.ConfigRepository
import com.bbh.itss.makerchat.repository.EventRepository
import com.bbh.itss.makerchat.service.exception.NoConfigFoundException
import com.bbh.securityrequest.validatesession.UserProfile
import com.bbh.ta.platform.monitoring.splunk.SplunkLogger
import com.fasterxml.jackson.databind.ObjectMapper

import java.lang.reflect.Method
import java.time.LocalDateTime

class ChatAuditServiceSpec /* extends Specification*/ {

    def securityService = Mock(SecurityService)
    def userService = Mock(UserService)
    def eventRepository = Mock(EventRepository)
    def configRepository = Mock(ConfigRepository)
    def chatGroupRepository = Mock(ChatGroupRepository)
    def splunkLogger = Mock(SplunkLogger)
    def objectMapper = Mock(ObjectMapper)

    def service = new ChatAuditService(
            securityService,
            userService,
            eventRepository,
            configRepository,
            chatGroupRepository,
            objectMapper,
            splunkLogger
    )

    // ---------------- recordChatAuditInitEntry ----------------

    def "recordChatAuditInitEntry - happy path with creation of a new chat"() {
        given:
        def question = "What is the NAV of Fund X?"
        def request = new ChatRequest(question, null, 2)
        def config = new Config(configId: 1L)
        def sessionId = "uuid-123"
        def userProfile = Mock(UserProfile) {
            getWebId() >> "a06300"
            getProductPermissions() >> (["READ"] as String[])
        }
        def chatUser = new com.bbh.itss.makerchat.entity.user.UserProfile(userId: 99L, userName: "user123")
        def savedEvent = new Event(eventId: 555L)
        def savedChat = new ChatGroup(groupId: 555L)
        savedChat.setChatGroupEvents(Arrays.asList(savedEvent))

        configRepository.findByConfigId(1L) >> Optional.of(config)
        securityService.getCurrentUser() >> userProfile
        userService.findOrCreateUserProfile() >> chatUser
        chatGroupRepository.save(_ as ChatGroup) >> savedChat

        when:
        def result = service.recordChatAuditInitEntry(request)

        then:
        result.getEventId() == 555L
    }

    def "recordChatAuditInitEntry - happy path with usage of an existing chat"() {
        given:
        def question = "What is the NAV of Fund X?"
        def request = new ChatRequest(question, 1, 2)
        def config = new Config(configId: 1L)
        def sessionId = "uuid-123"
        def userProfile = Mock(UserProfile) {
            getWebId() >> "a06300"
            getProductPermissions() >> (["READ"] as String[])
        }
        def chatUser = new com.bbh.itss.makerchat.entity.user.UserProfile(userId: 99L, userName: "user123")
        def savedChat = new ChatGroup(groupId: 1L, groupName: "First prompt...", createdTimestamp: LocalDateTime.now())

        configRepository.findByConfigId(1L) >> Optional.of(config)
        chatGroupRepository.findByGroupId(1L) >> savedChat
        securityService.getCurrentUser() >> userProfile
        userService.findOrCreateUserProfile()  >> chatUser
        chatGroupRepository.save(_ as ChatGroup) >> savedChat

        when:
        def result = service.recordChatAuditInitEntry(request)

        then:
        result.getChatGroup().groupId == savedChat.groupId
        result.requestMessage == question
        result.userId == chatUser.userId
    }

    def "recordChatAuditInitEntry - no config found"() {
        given:
        def request = new ChatRequest("Test question", null, 1)
        configRepository.findByConfigId(1L) >> Optional.empty()

        when:
        service.recordChatAuditInitEntry(request)

        then:
        thrown(NoConfigFoundException)
    }

    // ---------------- recordChatAuditResult ----------------

    def "recordChatAuditResult - updates event when found"() {
        given:
        def eventId = 10L
        def resultText = "Some dataTable"
        def event = new Event(eventId: eventId)
        eventRepository.findById(eventId) >> Optional.of(event)
        eventRepository.save(_ as Event) >> { Event e ->
            assert e.responseMessage == resultText
            return e
        }

        when:
        service.recordChatAuditResult(eventId, resultText)

        then:
        1 * eventRepository.findById(eventId) >> Optional.of(event)
        1 * eventRepository.save(_ as Event)
    }

    def "recordChatAuditResult - does nothing when event not found"() {
        given:
        eventRepository.findById(99L) >> Optional.empty()

        when:
        service.recordChatAuditResult(99L, "Result text")

        then:
        1 * eventRepository.findById(99L) >> Optional.empty()
        0 * eventRepository.save(_)
    }

    // ---------------- recordChatAuditSparql ----------------

    def "recordChatAuditSparql - updates event when found"() {
        given:
        def eventId = 20L
        def sparql = "SELECT * WHERE { ?s ?p ?o }"
        def event = new Event(eventId: eventId)
        eventRepository.findByEventId(eventId) >> Optional.of(event)
        eventRepository.save(_ as Event) >> { Event e ->
            assert e.sparqlQuery == sparql
            return e
        }

        when:
        service.recordChatAuditResponseFromLLM(eventId, sparql)

        then:
        1 * eventRepository.findByEventId(eventId) >> Optional.of(event)
        1 * eventRepository.save(_ as Event)
    }

    def "recordChatAuditSparql - does nothing when event not found"() {
        given:
        eventRepository.findByEventId(77L) >> Optional.empty()

        when:
        service.recordChatAuditResponseFromLLM(77L, "SPARQL query")

        then:
        1 * eventRepository.findByEventId(77L) >> Optional.empty()
        0 * eventRepository.save(_)
    }

    // ---------------- saveEvent ----------------

    def 'saveEventToChat - creates and saves chat correctly'() {
        given:
        def sessionId = "uuid-xyz"
        def question = "Test question"
        def userId = 5L
        def configId = 42L
        def chatGroup = new ChatGroup()
                .setGroupName(question)

        when:
        Method method = ChatAuditService.getDeclaredMethod(
                "saveEventToChat",
                ChatGroup, String, String, Long, Long
        )
        method.setAccessible(true)
        method.invoke(service, chatGroup, sessionId, question, userId, configId)

        then:
        1 * chatGroupRepository.save(_ as ChatGroup) >> { args ->
            ChatGroup savedEvent = args[0] as ChatGroup

            assert savedEvent.groupName == chatGroup.getGroupName()
            assert savedEvent.chatGroupEvents.get(0).sessionId == sessionId
            assert savedEvent.chatGroupEvents.get(0).requestMessage == question
            assert savedEvent.chatGroupEvents.get(0).userId == userId
            assert savedEvent.chatGroupEvents.get(0).requestTimestamp instanceof LocalDateTime

            return savedEvent
        }
    }

}