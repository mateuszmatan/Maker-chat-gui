package com.bbh.itss.makerchat.controller

import com.bbh.itss.makerchat.config.db.DbSchemaDiagnostics
import com.bbh.itss.makerchat.dto.Domain
import com.bbh.itss.makerchat.dto.UserData
import com.bbh.itss.makerchat.service.DomainService
import com.bbh.securityrequest.validatesession.UserProfile
import com.bbh.ta.platform.auth2.wrapper.SecurityContextAccessor
import org.springframework.http.HttpStatus
import spock.lang.Specification

import java.sql.SQLException

class UserControllerSpec extends Specification {

    def security = Mock(SecurityContextAccessor)
    def domains = Mock(DomainService)
    def diagnostics = Mock(DbSchemaDiagnostics)
    def controller = new UserController(security, domains, diagnostics)

    private void signedIn(String name) {
        security.getUserProfile() >> Optional.of(Stub(UserProfile) {
            getName() >> name
            getProductPermissions() >> (["chat-user"] as String[])
        })
    }

    def "the signed-in user is returned in upper case with the available domains"() {
        given:
        signedIn("ann")
        domains.getAllUserDomains() >> [new Domain(2L, "Foreign Exchange")]

        when:
        def response = controller.displayInfo()

        then:
        response.statusCode == HttpStatus.OK
        response.body == new UserData("ANN", [new Domain(2L, "Foreign Exchange")])
    }

    def "a request without a user in the security context is answered with not found"() {
        given:
        security.getUserProfile() >> Optional.empty()

        when:
        def response = controller.displayInfo()

        then:
        response.statusCode == HttpStatus.NOT_FOUND
        0 * domains._
    }

    def "an unexpected failure is answered with its message and without schema diagnostics"() {
        given:
        signedIn("ann")
        domains.getAllUserDomains() >> { throw new IllegalStateException("connection pool exhausted") }

        when:
        def response = controller.displayInfo()

        then:
        response.statusCode == HttpStatus.INTERNAL_SERVER_ERROR
        response.body == "An unexpected error occurred: connection pool exhausted"
        0 * diagnostics.runDiagnostics(_)
    }

    def "a missing table starts the schema diagnostics"() {
        given:
        signedIn("ann")
        domains.getAllUserDomains() >> {
            throw new IllegalStateException("could not extract ResultSet", new SQLException("table or view does not exist", "42000", 942))
        }

        when:
        def response = controller.displayInfo()

        then:
        response.statusCode == HttpStatus.INTERNAL_SERVER_ERROR
        1 * diagnostics.runDiagnostics("ORA-00942 in GET /api/user/info")
    }
}
