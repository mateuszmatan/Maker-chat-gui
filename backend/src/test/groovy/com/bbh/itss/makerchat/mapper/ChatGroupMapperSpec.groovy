package com.bbh.itss.makerchat.mapper


import com.bbh.itss.makerchat.entity.chat.ChatGroup
import com.bbh.itss.makerchat.entity.Event
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.test.util.ReflectionTestUtils
import spock.lang.Specification

import java.time.LocalDateTime

class ChatGroupMapperSpec extends Specification {

    def "should map chat entity to chat group dto with underlying event entity to event dto"() {
        given:

        def chatMapper = new ChatGroupMapperImpl()

        def event = new Event()
                .setEventId(9)
                .setSessionId("sessionId")
                .setRequestTimestamp(LocalDateTime.now())
                .setUserId(1)
                .setRequestMessage("request message")
                .setResponseFromLLM("sparql")
                .setResponseFromLLMTimestamp(LocalDateTime.now())
                .setSqlExecutionTimestamp(LocalDateTime.now())
                .setResponseMessage("response message")
                .setResponseTimestamp(LocalDateTime.now())
        def chatGroup = new ChatGroup()
                .setGroupId(1)
                .setUserId(12)
                .setGroupName("Prompt blablabla...")


        chatGroup.addEvent(event)

        when:
        def chatGroupDto = chatMapper.chatGroupToChatGroupDTO(chatGroup)

        then:

        chatGroupDto.groupId() == chatGroup.groupId
        chatGroupDto.userId() == chatGroup.userId
        chatGroupDto.groupName() == chatGroup.groupName
        chatGroupDto.createdTimestamp() == chatGroup.createdTimestamp
        !chatGroupDto.chatGroupEvents().isEmpty()
        chatGroupDto.chatGroupEvents().size() == 1
        def eventDto = chatGroupDto.chatGroupEvents().get(0)
        eventDto.userId() == event.userId
        eventDto.eventId() == event.eventId
        eventDto.sessionId() == event.sessionId
        eventDto.requestMessage() == event.requestMessage
        eventDto.responseMessage() == event.responseMessage

    }

    def "should map chat entity to chat group history dto with underlying event entity to event dto"() {
        given:

        def chatMapper = new ChatGroupMapperImpl()

        def chat = new ChatGroup()
                .setGroupId(1)
                .setUserId(12)
                .setGroupName("Prompt blablabla...")

        when:
        def chatGroupHistoryDto = chatMapper.chatGroupToChatGroupHistoryDTO(chat)

        then:
        chatGroupHistoryDto.groupId() == chat.groupId
        chatGroupHistoryDto.userId() == chat.userId
        chatGroupHistoryDto.groupName() == chat.groupName
        chatGroupHistoryDto.createdTimestamp() == chat.createdTimestamp

    }

    private static ChatGroupMapper mapperShowingAtMost(int rows) {
        def mapper = new ChatGroupMapperImpl()
        ReflectionTestUtils.setField(mapper, "objectMapper", new ObjectMapper())
        ReflectionTestUtils.setField(mapper, "dataTableMessagesMaxCount", rows)
        mapper
    }

    private static Event answered(String generated, String stored) {
        new Event(eventId: 9L, requestMessage: "Which pairs traded in 2026?", responseFromLLM: generated, responseMessage: stored)
    }

    def "a stored answer of the data service becomes a table limited to the configured rows, with both statements"() {
        given:
        def stored = '''{"columns":["currency_pair","trades"],
            "dataTable":[{"currency_pair":"EURUSD","trades":"412"},{"currency_pair":"USDJPY","trades":"301"},{"currency_pair":"GBPUSD","trades":"198"}],
            "executedSql":"SELECT currency_pair, trades FROM fx_trades","executedKdbSql":"select currency_pair, trades from fx_trades"}'''

        when:
        def event = mapperShowingAtMost(2).eventToEventDto(answered("SELECT generated FROM fx_trades", stored))

        then:
        event.responseMessage() == null
        event.responseDataTable().totalCount() == 3
        event.responseDataTable().actualCount() == 2
        event.responseDataTable().dataTableDetails().eventId == 9L
        event.responseDataTable().dataTableDetails().headers == ["currency_pair", "trades"]
        event.responseDataTable().dataTableDetails().rows == [[currency_pair: "EURUSD", trades: "412"], [currency_pair: "USDJPY", trades: "301"]]
        event.executedSql() == "SELECT currency_pair, trades FROM fx_trades"
        event.executedKdbSql() == "select currency_pair, trades from fx_trades"
    }

    def "a stored answer without columns, rows or statements becomes an empty table and keeps the generated SQL"() {
        when:
        def event = mapperShowingAtMost(2).eventToEventDto(answered("SELECT generated FROM fx_trades", '{"dataTable":null,"executedSql":" "}'))

        then:
        event.responseDataTable().totalCount() == 0
        event.responseDataTable().dataTableDetails().headers == []
        event.executedSql() == "SELECT generated FROM fx_trades"
        event.executedKdbSql() == null
    }

    def "rows stored as a plain list use the keys of the first row as headers"() {
        when:
        def event = mapperShowingAtMost(5).eventToEventDto(answered("PREFIX fund: <urn:fund>", stored))

        then:
        event.responseDataTable().dataTableDetails().headers == headers
        event.responseDataTable().totalCount() == rows
        event.executedSql() == null

        where:
        stored                                                   | headers         | rows
        '[{"fund":"A","nav":"100.25"},{"fund":"B","nav":"99"}]' | ["fund", "nav"] | 2
        '[]'                                                     | []              | 0
    }

    def "a failed event keeps its message and the generated SQL so that both can still be shown"() {
        when:
        def event = mapperShowingAtMost(5).eventToEventDto(answered("  select generated from fx_trades ",
                "Error occurred during execution in KDB: type mismatch"))

        then:
        event.responseMessage() == "Error occurred during execution in KDB: type mismatch"
        event.responseDataTable() == null
        event.executedSql() == "select generated from fx_trades"
    }

    def "a refusal of the language model is not presented as SQL and JSON that is no table stays text"() {
        when:
        def event = mapperShowingAtMost(5).eventToEventDto(answered("REJECT_AT_LLM_OUT_OF_SCOPE", '"out of scope"'))

        then:
        event.responseMessage() == '"out of scope"'
        event.responseDataTable() == null
        event.executedSql() == null
    }

    def "missing chats and events are mapped to nothing"() {
        given:
        def mapper = mapperShowingAtMost(5)

        expect:
        mapper.chatGroupToChatGroupDTO(null) == null
        mapper.chatGroupToChatGroupHistoryDTO(null) == null
        mapper.eventToEventDto(null) == null
    }

}
