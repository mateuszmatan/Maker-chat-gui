package com.bbh.itss.makerchat.controller

import com.bbh.itss.makerchat.controller.advice.FeedbackExceptionHandler
import com.bbh.itss.makerchat.dto.FeedbackRequestDTO
import com.bbh.itss.makerchat.entity.feedback.FeedbackIssueReason
import com.bbh.itss.makerchat.service.FeedbackIssueReasonService
import com.bbh.itss.makerchat.service.ResponseFeedbackService
import com.bbh.itss.makerchat.service.exception.FeedbackAlreadyExistsException
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import spock.lang.Specification

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

class FeedbackControllerSpec extends Specification {

    def reasons = Mock(FeedbackIssueReasonService)
    def feedback = Mock(ResponseFeedbackService)
    def api = MockMvcBuilders.standaloneSetup(new FeedbackController(reasons, feedback))
            .setControllerAdvice(new FeedbackExceptionHandler()).build()

    def "the reasons for negative feedback are listed"() {
        given:
        reasons.getAllReasons() >> [new FeedbackIssueReason(reasonId: 1L, reasonName: "Wrong result"),
                                    new FeedbackIssueReason(reasonId: 2L, reasonName: "Missing information")]

        expect:
        api.perform(get("/api/feedback/reasons"))
                .andExpect(status().isOk())
                .andExpect(jsonPath('$[0].reasonId').value(1))
                .andExpect(jsonPath('$[1].reasonName').value("Missing information"))
    }

    def "feedback is stored with the fields sent by the chat and acknowledged"() {
        given:
        FeedbackRequestDTO received = null

        when:
        def response = api.perform(post("/api/feedback").contentType(MediaType.APPLICATION_JSON)
                .content('{"eventId":4581,"isPositive":false,"issueReasonId":2,"comment":"Totals are missing"}'))

        then:
        1 * feedback.submitFeedback(_ as FeedbackRequestDTO) >> { FeedbackRequestDTO request -> received = request; null }
        response.andExpect(status().isOk()).andExpect(content().string("Thanks for your feedback!"))
        received.eventId == 4581L
        !received.positive
        received.issueReasonId == 2L
        received.comment == "Totals are missing"
    }

    def "feedback for an answer that already has feedback is answered with a conflict the chat can explain"() {
        given:
        feedback.submitFeedback(_) >> { throw new FeedbackAlreadyExistsException("Feedback already submitted for this answer.") }

        expect:
        api.perform(post("/api/feedback").contentType(MediaType.APPLICATION_JSON).content('{"eventId":4581,"isPositive":true}'))
                .andExpect(status().isConflict())
                .andExpect(content().string("Feedback already submitted for this answer."))
    }
}
