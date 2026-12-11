package com.bbh.itss.makerchat.controller

import com.bbh.itss.makerchat.dto.ChatRequest
import com.bbh.itss.makerchat.dto.ChatResponse
import com.bbh.itss.makerchat.service.ChatRequestService
import spock.lang.Specification

class ChatControllerSpec extends Specification {

    def chatRequests = Mock(ChatRequestService)
    def controller = new ChatController(chatRequests)

    def "a question is answered by the chat request service"() {
        given:
        def request = new ChatRequest("Which pairs traded in 2026?", 9L, 2L)
        def answer = new ChatResponse(null, "No rows were found.", 9L, 41L, "SELECT currency_pair FROM fx_trades", null)

        when:
        def response = controller.chat(request)

        then:
        1 * chatRequests.processChatRequest(request) >> answer
        response.is(answer)
    }
}
