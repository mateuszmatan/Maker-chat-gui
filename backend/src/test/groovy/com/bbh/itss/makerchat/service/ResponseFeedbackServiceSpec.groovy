package com.bbh.itss.makerchat.service

import com.bbh.itss.makerchat.dto.FeedbackRequestDTO
import com.bbh.itss.makerchat.entity.feedback.ResponseFeedback
import com.bbh.itss.makerchat.entity.user.UserProfile
import com.bbh.itss.makerchat.repository.ResponseFeedbackRepository
import com.bbh.itss.makerchat.service.exception.FeedbackAlreadyExistsException
import org.springframework.dao.DataIntegrityViolationException
import spock.lang.Specification

class ResponseFeedbackServiceSpec extends Specification {

    def repositoryMock = Mock(ResponseFeedbackRepository)
    def userServiceMock = Mock(UserService)

    ResponseFeedbackService service = new ResponseFeedbackService(repositoryMock, userServiceMock)

    def "submitFeedback - should save positive feedback successfully"() {
        given:
        def request = new FeedbackRequestDTO()
        request.setEventId(4581L)
        request.setPositive(true)
        request.setIssueReasonId(null)
        request.setComment(null)
        def userProfile = Mock(UserProfile)

        when:
        def result = service.submitFeedback(request)

        then:
        1 * userServiceMock.findOrCreateUserProfile() >> userProfile
        1 * userProfile.getUserLanId() >> "MSC-177"
        1 * repositoryMock.save(_ as ResponseFeedback) >> { ResponseFeedback fb -> fb }
        result.eventId == 4581L
        result.isPositive == 1
        result.issueReasonId == null
        result.createdBy == "MSC-177"
    }

    def "submitFeedback - should save negative feedback with a reason successfully"() {
        given:
        def request = new FeedbackRequestDTO()
        request.setEventId(4581L)
        request.setPositive(false)
        request.setIssueReasonId(1L)
        request.setComment("The numbers were off")
        def userProfile = Mock(UserProfile)
        when:
        def result = service.submitFeedback(request)
        then:
        1 * userServiceMock.findOrCreateUserProfile() >> userProfile
        1 * userProfile.getUserLanId() >> "MSC-177"
        1 * repositoryMock.save(_ as ResponseFeedback) >> { ResponseFeedback fb -> fb }
        result.isPositive == 0
        result.issueReasonId == 1L
        result.comment == "The numbers were off"
        result.createdBy == "MSC-177"
    }

    def "submitFeedback - should throw IllegalArgumentException for negative feedback without a reason"() {
        given:
        def request = new FeedbackRequestDTO()
        request.setEventId(4581L)
        request.setPositive(false)
        request.setIssueReasonId(null)
        when:
        service.submitFeedback(request)
        then:
        def exception = thrown(IllegalArgumentException)
        exception.message == "An issue reason is required to submit negative feedback"
        0 * userServiceMock.findOrCreateUserProfile()
        0 * repositoryMock.save(_)
    }

    def "submitFeedback - should throw FeedbackAlreadyExistsException on duplicate"() {
        given:
        def request = new FeedbackRequestDTO()
        request.setEventId(4581L)
        request.setPositive(true)
        def userProfile = Mock(UserProfile)
        when:
        service.submitFeedback(request)
        then:
        1 * userServiceMock.findOrCreateUserProfile() >> userProfile
        1 * userProfile.getUserLanId() >> "MSC-177"
        1 * repositoryMock.save(_ as ResponseFeedback) >> { throw new DataIntegrityViolationException("unique constraint") }
        def exception = thrown(FeedbackAlreadyExistsException)
        exception.message == "Feedback already submitted for this answer."
    }

    def "submitFeedback - should set createdBy from the authenticated session, not the request"() {
        given:
        def request = new FeedbackRequestDTO()
        request.setEventId(4581L)
        request.setPositive(true)
        def userProfile = Mock(UserProfile)
        when:
        def result = service.submitFeedback(request)
        then:
        1 * userServiceMock.findOrCreateUserProfile() >> userProfile
        1 * userProfile.getUserLanId() >> "SESSION-USER"
        1 * repositoryMock.save(_ as ResponseFeedback) >> { ResponseFeedback fb -> fb }
        result.createdBy == "SESSION-USER"
    }
}