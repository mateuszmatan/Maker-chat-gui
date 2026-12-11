package com.bbh.itss.makerchat.service

import com.bbh.itss.makerchat.dto.UserDomainContext
import spock.lang.Specification

class UserDomainContextServiceSpec extends Specification {

    def service = new UserDomainContextService()

    def "the latest domain context of a user is kept until it is removed"() {
        when:
        service.setContext("A100001", 11L, "2")
        service.setContext("A100001", 12L, "2,3")
        service.setContext("A100002", 13L, "3")

        then:
        service.getContextByLanId("A100001") == new UserDomainContext(12L, "2,3")
        service.getContextByLanId("A100002") == new UserDomainContext(13L, "3")

        when:
        service.removeByLanId("A100001")

        then:
        service.getContextByLanId("A100001") == null
        service.getContextByLanId("A100002") != null
    }
}
