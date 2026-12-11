package com.bbh.itss.makerchat.service.admin

import com.bbh.itss.makerchat.entity.user.UserProfile
import com.bbh.itss.makerchat.repository.UserRepository
import com.bbh.itss.makerchat.service.SecurityService
import spock.lang.Specification
import spock.lang.Unroll

class AccessServiceSpec extends Specification {

    def securityService = Mock(SecurityService)
    def userRepository = Mock(UserRepository)
    def service = new AccessService(securityService, userRepository)

    @Unroll
    def "current - product permissions #product and stored '#stored' give admin=#admin gpm=#gpm disabled=#disabled"() {
        given:
        securityService.getCurrentUser() >> Mock(com.bbh.securityrequest.validatesession.UserProfile) {
            getWebId() >> "A1"
            getProductPermissions() >> (product as String[])
        }
        userRepository.findByUserLanId("A1") >> Optional.ofNullable(stored == null ? null : new UserProfile(permissionList: stored))

        when:
        def access = service.current()

        then:
        access.lanId() == "A1"
        access.admin() == admin
        access.gpm() == gpm
        access.disabled() == disabled

        where:
        product            | stored            || admin | gpm   | disabled
        ["Admin"]          | null              || true  | true  | false
        ["reader"]         | "read, GPM"       || false | true  | false
        ["reader"]         | "read,admin"      || true  | true  | false
        ["admin"]          | "admin,disabled"  || false | false | true
        null               | "read"            || false | false | false
    }

    def "parse - splits, trims, lower-cases and removes duplicates"() {
        expect:
        AccessService.parse(" Read ,ADMIN", null, "read,,gpm") == ["read", "admin", "gpm"]
        AccessService.parse((String[]) null) == []
    }

    def "currentLanId - comes from the security context"() {
        given:
        securityService.getCurrentUser() >> Mock(com.bbh.securityrequest.validatesession.UserProfile) { getWebId() >> "B2" }

        expect:
        service.currentLanId() == "B2"
    }
}
