package com.bbh.itss.makerchat.service

import com.bbh.itss.makerchat.dto.ChatGroupDTO
import com.bbh.itss.makerchat.entity.chat.ChatGroup
import com.bbh.itss.makerchat.entity.Event
import com.bbh.itss.makerchat.mapper.ChatGroupMapperImpl
import com.bbh.itss.makerchat.repository.ChatGroupRepository
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import spock.lang.Specification

import java.time.LocalDateTime
import java.util.stream.Collectors

class ChatHistoryServiceSpec extends Specification {

    def chatGroupRepository = Mock(ChatGroupRepository)

    def chatGroupMapper = new ChatGroupMapperImpl()

    ChatHistoryService chatHistoryService = new ChatHistoryService(chatGroupRepository, chatGroupMapper)


    def "getChatGroupMetadata - returns chat groups for user"() {
        given:
        def chatGroup1 = new ChatGroup().setCreatedTimestamp(LocalDateTime.now()).setUserId(1).setGroupName("First prompt...")
        chatGroup1.addEvent(new Event().setUserId(1).setSessionId("sessionId1").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql11"))
        chatGroup1.addEvent(new Event().setUserId(1).setSessionId("sessionId2").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql111"))
        def chatGroup2 = new ChatGroup().setCreatedTimestamp(LocalDateTime.now()).setUserId(1).setGroupName("Second prompt...")
        chatGroup2.addEvent(new Event().setUserId(1).setSessionId("sessionId3").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql22"))
        chatGroup2.addEvent(new Event().setUserId(1).setSessionId("sessionId4").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql222"))

        def pageable = PageRequest.of(0, 10)
        def chatGroups = Arrays.asList(chatGroup1, chatGroup2)
        when:
        def result = chatHistoryService.getChatGroupMetadata(1, pageable)

        then:
        1 * chatGroupRepository.findByUserId(_ as Long, pageable) >> new PageImpl<>(chatGroups)
        result != null
        result.size() == 2
        def mappedChatGroupHistory = chatGroups.stream().map { it -> chatGroupMapper.chatGroupToChatGroupHistoryDTO(it) }.collect(Collectors.toList())
        result.content.containsAll(mappedChatGroupHistory)
    }

    def "getChatGroupWithDetails - returns chat group for a specified groupId"() {
        given:
        def chatGroup = new ChatGroup().setCreatedTimestamp(LocalDateTime.now()).setUserId(1).setGroupName("First prompt...")
        chatGroup.addEvent(new Event().setUserId(1).setRequestId("requestId1").setSessionId("sessionId1").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql11"))
        chatGroup.addEvent(new Event().setUserId(1).setRequestId("requestId2").setSessionId("sessionId2").setRequestTimestamp(LocalDateTime.now()).setResponseFromLLM("sparql111"))

        when:
        1 * chatGroupRepository.findByGroupId(_ as Long) >> chatGroup

        def result = chatHistoryService.getChatGroupWithDetails(1)

        then:
        result != null
        result.getClass() == ChatGroupDTO
        result.groupName() == chatGroup.groupName
        result.userId() == chatGroup.userId
        result.createdTimestamp() == chatGroup.createdTimestamp
        !result.chatGroupEvents().isEmpty()
        def chatGroupEventsDTO = result.chatGroupEvents()
        def originalEventsMapped = chatGroup.getChatGroupEvents().stream().map { it -> chatGroupMapper.eventToEventDto(it) }.collect(Collectors.toList())
        chatGroupEventsDTO.size() == 2
        chatGroupEventsDTO.containsAll(originalEventsMapped)
    }

}
