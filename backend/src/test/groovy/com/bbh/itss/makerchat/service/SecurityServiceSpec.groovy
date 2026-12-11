package com.bbh.itss.makerchat.service


import com.bbh.securityrequest.validatesession.UserProfileImpl
import com.bbh.ta.platform.auth2.wrapper.SecurityContextAccessor
import jakarta.servlet.http.Cookie
import jakarta.servlet.http.HttpServletRequest
import org.springframework.beans.factory.ObjectFactory
import spock.lang.Specification

class SecurityServiceSpec extends Specification {

    def securityContextAccessorMock = Mock(SecurityContextAccessor)

    def requestFactory  = Mock(ObjectFactory<HttpServletRequest>)

    def securityService = new SecurityService(securityContextAccessorMock, requestFactory)


    def "should call getUserProfile method"() {
        given:
        def userProfile = new UserProfileImpl()

        when:
        securityService.getCurrentUser()

        then:
        1 * securityContextAccessorMock.getUserProfile() >> Optional.of(userProfile)

    }

    def "should retrieve session id"() {
        given:
        def requestMock = Mock(HttpServletRequest)

        and:
        requestMock.getCookies() >> ([new Cookie("JSESSIONID", "SESSION123")] as Cookie[])

        when:
        def result = securityService.getCurrentUserSessionId()

        then:
        1 * requestFactory.getObject() >> requestMock
        result == "SESSION123"
    }

    def "should return null when there are no cookies"() {
        given:
        def requestMock = Mock(HttpServletRequest)

        when:
        def result = securityService.getCurrentUserSessionId()

        then:
        1 * requestFactory.getObject() >> requestMock
        result == null
    }

    def "should return null when there are is no JSESSIONID cookie"() {
        given:
        def requestMock = Mock(HttpServletRequest)

        and:
        requestMock.getCookies() >> ([new Cookie("randomCookie", "cookieValue")] as Cookie[])

        when:
        def result = securityService.getCurrentUserSessionId()

        then:
        1 * requestFactory.getObject() >> requestMock
        result == null
    }

}
