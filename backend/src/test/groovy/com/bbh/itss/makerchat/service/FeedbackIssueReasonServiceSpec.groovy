package com.bbh.itss.makerchat.service
import com.bbh.itss.makerchat.entity.feedback.FeedbackIssueReason
import com.bbh.itss.makerchat.repository.FeedbackIssueReasonRepository
import spock.lang.Specification

class FeedbackIssueReasonServiceSpec extends Specification {

    def repositoryMock = Mock(FeedbackIssueReasonRepository)
    FeedbackIssueReasonService service = new FeedbackIssueReasonService(repositoryMock)
    def "getAllReasons - should return all reasons from the repository"() {
        given:
        def reason1 = new FeedbackIssueReason()
        reason1.setReasonId(1L)
        reason1.setReasonName("Wrong result")
        def reason2 = new FeedbackIssueReason()
        reason2.setReasonId(2L)
        reason2.setReasonName("Missing information")
        when:
        def result = service.getAllReasons()
        then:
        1 * repositoryMock.findAll() >> [reason1, reason2]
        result.size() == 2
        result[0].reasonName == "Wrong result"
        result[1].reasonName == "Missing information"
    }
    def "getAllReasons - should return an empty list when no reasons exist"() {
        when:
        def result = service.getAllReasons()
        then:
        1 * repositoryMock.findAll() >> []
        result.isEmpty()
    }
}