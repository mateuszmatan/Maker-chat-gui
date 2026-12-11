package com.bbh.itss.makerchat.mapper


import com.bbh.itss.makerchat.entity.chat.ChatGroup
import com.bbh.itss.makerchat.entity.Event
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

}
