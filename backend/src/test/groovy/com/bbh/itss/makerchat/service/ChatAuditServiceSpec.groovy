package com.bbh.itss.makerchat.service

import com.bbh.itss.makerchat.dto.ChatRequest
import com.bbh.itss.makerchat.entity.Event
import com.bbh.itss.makerchat.entity.chat.ChatGroup
import com.bbh.itss.makerchat.entity.user.UserProfile
import com.bbh.itss.makerchat.repository.ChatGroupRepository
import com.bbh.itss.makerchat.repository.ConfigRepository
import com.bbh.itss.makerchat.repository.EventRepository
import com.bbh.itss.makerchat.service.api.kdb.dto.KdbResponse
import com.bbh.ta.platform.monitoring.splunk.SplunkLogger
import com.fasterxml.jackson.databind.ObjectMapper
import spock.lang.Specification

import java.time.LocalDateTime

class ChatAuditServiceSpec extends Specification {

    def security = Mock(SecurityService)
    def users = Mock(UserService)
    def events = Mock(EventRepository)
    def chatGroups = Mock(ChatGroupRepository)
    def json = new ObjectMapper()

    def service = new ChatAuditService(security, users, events, Mock(ConfigRepository), chatGroups, json, Mock(SplunkLogger))

    def setup() {
        security.getCurrentUserSessionId() >> "SESSION-1"
        users.findOrCreateUserProfile() >> new UserProfile(userId: 5L, userLanId: "A100001")
    }

    def "the first question starts a chat named after the question and is stored as its first event"() {
        given:
        ChatGroup storedChat = null

        when:
        def event = service.recordChatAuditInitEntry(new ChatRequest("Which pairs traded in 2026?", null, 2L))

        then:
        1 * chatGroups.saveAndFlush(_ as ChatGroup) >> { ChatGroup chat ->
            storedChat = chat
            chat.setGroupId(9L)
        }
        1 * events.saveAndFlush(_ as Event) >> { Event stored -> stored.setEventId(41L) }
        0 * chatGroups.findByGroupId(_)

        and:
        storedChat.domainId == 2L
        storedChat.groupName == "Which pairs traded in 2026?"
        storedChat.userId == 5L
        storedChat.createdTimestamp != null
        storedChat.updatedTimestamp == storedChat.createdTimestamp
        storedChat.chatGroupEvents == [event]

        and:
        event.eventId == 41L
        event.sessionId == "SESSION-1"
        event.userId == 5L
        event.requestMessage == "Which pairs traded in 2026?"
        event.requestTimestamp != null
        event.requestId ==~ /[0-9a-f]{32}/
        event.chatGroup.groupId == 9L
    }

    def "a follow-up question is added to its chat and refreshes the time of the last change"() {
        given:
        def created = LocalDateTime.of(2026, 1, 5, 9, 0)
        def chat = new ChatGroup(groupId: 9L, domainId: 2L, groupName: "Which pairs traded in 2026?",
                createdTimestamp: created, updatedTimestamp: created)
        chatGroups.findByGroupId(9L) >> chat
        chatGroups.saveAndFlush(chat) >> chat
        events.saveAndFlush(_ as Event) >> { Event stored -> stored.setEventId(42L) }

        when:
        def event = service.recordChatAuditInitEntry(new ChatRequest("And in 2025?", 9L, 2L))

        then:
        event.chatGroup.is(chat)
        chat.groupName == "Which pairs traded in 2026?"
        chat.createdTimestamp == created
        chat.updatedTimestamp.isAfter(created)
        chat.chatGroupEvents == [event]
    }

    def "rows are stored as JSON text and a message is stored as it is"() {
        given:
        def event = new Event(eventId: 41L)
        events.findById(41L) >> Optional.of(event)

        when:
        service.recordChatAuditResult(41L, result)

        then:
        1 * events.save(event)
        event.responseMessage == stored
        event.responseTimestamp != null

        where:
        result                                | stored
        [[currency_pair: "EURUSD"], [currency_pair: "USDJPY"]]    | '[{"currency_pair":"EURUSD"},{"currency_pair":"USDJPY"}]'
        "Error occurred during execution in KDB: type mismatch" | "Error occurred during execution in KDB: type mismatch"
    }

    def "an answer of the data service is stored with its rows, columns and both statements"() {
        given:
        def event = new Event(eventId: 41L)
        events.findById(41L) >> Optional.of(event)
        def answer = new KdbResponse(columns: ["currency_pair"], dataTable: [[currency_pair: "EURUSD"]], executedSql: "SELECT currency_pair FROM fx_trades",
                executedKdbSql: "select currency_pair from fx_trades", durationMs: 85L, rowCount: 1L, traceId: "req-41")

        when:
        service.recordChatAuditResult(41L, answer)

        then:
        with(json.readValue(event.responseMessage, Map)) {
            columns == ["currency_pair"]
            dataTable == [[currency_pair: "EURUSD"]]
            executedSql == "SELECT currency_pair FROM fx_trades"
            executedKdbSql == "select currency_pair from fx_trades"
            durationMs == 85
            traceId == "req-41"
        }
    }

    def "a result without an event or for an unknown event is not stored"() {
        given:
        events.findById(404L) >> Optional.empty()

        when:
        service.recordChatAuditResult(null, "ignored")
        service.recordChatAuditResult(404L, "ignored")

        then:
        0 * events.save(_)
    }

    def "the times of the stages and the prompt version are copied to the stored event"() {
        given:
        def start = LocalDateTime.of(2026, 3, 5, 14, 0)
        def stored = new Event(eventId: 41L, requestMessage: "Which pairs traded in 2026?")
        events.findByEventId(41L) >> Optional.of(stored)
        def measured = new Event(eventId: 41L, activeConfigVersion: 4L, userDomainMapId: 77L, requestToLLMTimestamp: start,
                sqlExecutionTimestamp: start.plusSeconds(2), sqlResponseTimestamp: start.plusSeconds(3))

        when:
        service.recordChatAuditStages(measured)

        then:
        1 * events.save(stored)
        stored.activeConfigVersion == 4L
        stored.userDomainMapId == 77L
        stored.requestToLLMTimestamp == start
        stored.sqlExecutionTimestamp == start.plusSeconds(2)
        stored.sqlResponseTimestamp == start.plusSeconds(3)
        stored.requestMessage == "Which pairs traded in 2026?"
    }

    def "the answer of the language model and the final query are stored with the time they arrived"() {
        given:
        def stored = new Event(eventId: 41L)
        events.findByEventId(41L) >> Optional.of(stored)

        when:
        service.recordChatAuditResponseFromLLM(41L, "SELECT currency_pair FROM fx_trades")

        then:
        1 * events.save(stored)
        stored.responseFromLLM == "SELECT currency_pair FROM fx_trades"
        stored.responseFromLLMTimestamp != null

        when:
        service.recordChatAuditFinalSparql(41L, "SELECT ?fund WHERE { ?fund ?p ?o }")

        then:
        1 * events.save(stored)
        stored.finalSparql == "SELECT ?fund WHERE { ?fund ?p ?o }"
    }

    def "stage data of an unknown event is ignored"() {
        given:
        events.findByEventId(404L) >> Optional.empty()

        when:
        service.recordChatAuditStages(new Event(eventId: 404L))
        service.recordChatAuditResponseFromLLM(404L, "SELECT 1")
        service.recordChatAuditFinalSparql(404L, "SELECT ?s WHERE { ?s ?p ?o }")

        then:
        0 * events.save(_)
    }
}
