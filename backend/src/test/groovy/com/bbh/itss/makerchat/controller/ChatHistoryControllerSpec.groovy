package com.bbh.itss.makerchat.controller

import com.bbh.itss.makerchat.dto.ChatGroupDTO
import com.bbh.itss.makerchat.dto.ChatGroupHistoryDTO
import com.bbh.itss.makerchat.entity.user.UserProfile
import com.bbh.itss.makerchat.service.ChatHistoryService
import com.bbh.itss.makerchat.service.SecurityService
import com.bbh.itss.makerchat.service.UserService
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import spock.lang.Specification

import java.time.LocalDateTime

class ChatHistoryControllerSpec extends Specification {

    def history = Mock(ChatHistoryService)
    def users = Mock(UserService)
    def controller = new ChatHistoryController(history, Mock(SecurityService), users)

    def "the history lists the chats of the signed-in user only"() {
        given:
        users.findOrCreateUserProfile() >> new UserProfile(userId: 5L)
        def firstPage = PageRequest.of(0, 10)
        def chats = new PageImpl<>([new ChatGroupHistoryDTO(9L, 2L, 5L, "Which pairs traded in 2026?", LocalDateTime.now())])

        when:
        def page = controller.getHistory(firstPage)

        then:
        1 * history.getChatGroupMetadata(5L, firstPage) >> chats
        page.is(chats)
    }

    def "the title row and the whole conversation of a chat are read by its id"() {
        given:
        def titleRow = new ChatGroupDTO(9L, 2L, 5L, "Which pairs traded in 2026?", LocalDateTime.now(), null, [])
        def conversation = new ChatGroupDTO(9L, 2L, 5L, "Which pairs traded in 2026?", LocalDateTime.now(), null, [])
        history.getChatGroupMetadata(9L) >> titleRow
        history.getChatGroupWithDetails(9L) >> conversation

        expect:
        controller.getChatGroupMetaData(9L).is(titleRow)
        controller.getChatGroupWithDetails(9L).is(conversation)
    }
}
