package com.bbh.itss.makerchat.controller

import com.bbh.itss.makerchat.service.DlpSpringService
import org.springframework.http.HttpStatus
import spock.lang.Specification

class RefreshSensitiveDataControllerSpec extends Specification {

    def sensitiveData = Mock(DlpSpringService)
    def controller = new RefreshSensitiveDataController(sensitiveData)

    def "a successful refresh is confirmed without a body"() {
        when:
        def response = controller.refreshSensitiveData()

        then:
        1 * sensitiveData.refreshSensitiveData() >> (["confidential source"] as Set)
        response.statusCode == HttpStatus.OK
        response.body == null
    }

    def "a failed refresh is answered with a server error instead of an exception"() {
        given:
        sensitiveData.refreshSensitiveData() >> { throw new IllegalStateException("IDF is not reachable") }

        expect:
        controller.refreshSensitiveData().statusCode == HttpStatus.INTERNAL_SERVER_ERROR
    }
}
