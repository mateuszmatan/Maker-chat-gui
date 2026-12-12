package com.bbh.itss.makerchat.service.admin

import com.bbh.itss.makerchat.service.SecurityService
import com.bbh.securityrequest.validatesession.UserProfile
import spock.lang.Specification
import spock.lang.Unroll

class AccessServiceSpec extends Specification {

    def securityService = Mock(SecurityService)
    def service = new AccessService(securityService)

    @Unroll
    def "current - product permissions #product give admin=#admin gpm=#gpm"() {
        given:
        securityService.getCurrentUser() >> Mock(UserProfile) {
            getWebId() >> "A1"
            getProductPermissions() >> (product as String[])
        }

        when:
        def access = service.current()

        then:
        access.lanId() == "A1"
        access.admin() == admin
        access.gpm() == gpm

        where:
        product              || admin | gpm
        ["Admin"]            || true  | true
        ["reader", "GPM"]    || false | true
        ["reader, gpm"]      || false | true
        ["reader", "writer"] || false | false
        []                   || false | false
        null                 || false | false
    }

    @Unroll
    def "current - with configured permission names, #product give admin=#admin gpm=#gpm"() {
        given:
        service.adminPermission = "Aiden_Administrator"
        service.gpmPermission = "Aiden_Production"
        securityService.getCurrentUser() >> Mock(UserProfile) {
            getWebId() >> "A1"
            getProductPermissions() >> (product as String[])
        }

        when:
        def access = service.current()

        then:
        access.admin() == admin
        access.gpm() == gpm

        where:
        product                 || admin | gpm
        ["aiden_administrator"] || true  | true
        ["AIDEN_PRODUCTION"]    || false | true
        ["admin", "gpm"]        || false | false
    }

    def "parse - splits, trims, lower-cases and removes duplicates"() {
        expect:
        AccessService.parse(" Read ,ADMIN", null, "read,,gpm") == ["read", "admin", "gpm"]
        AccessService.parse((String[]) null) == []
    }

    def "currentLanId - comes from the security context"() {
        given:
        securityService.getCurrentUser() >> Mock(UserProfile) { getWebId() >> "B2" }

        expect:
        service.currentLanId() == "B2"
    }
}
