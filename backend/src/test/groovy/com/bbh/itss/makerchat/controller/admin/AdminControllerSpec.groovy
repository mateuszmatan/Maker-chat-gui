package com.bbh.itss.makerchat.controller.admin

import com.bbh.itss.makerchat.config.AccessConfig
import com.bbh.itss.makerchat.dto.admin.AdminDtos.Access
import com.bbh.itss.makerchat.dto.admin.AdminDtos.PromptRequest
import com.bbh.itss.makerchat.dto.admin.AdminDtos.RoleRequest
import com.bbh.itss.makerchat.dto.admin.AdminDtos.UserRequest
import com.bbh.itss.makerchat.service.admin.AccessService
import com.bbh.itss.makerchat.service.admin.EventLogService
import com.bbh.itss.makerchat.service.admin.PromptAdminService
import com.bbh.itss.makerchat.service.admin.UserAdminService
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.util.ServletRequestPathUtils
import spock.lang.Specification
import spock.lang.Unroll

import java.time.LocalDate

class AdminControllerSpec extends Specification {

    def prompts = Mock(PromptAdminService)
    def users = Mock(UserAdminService)
    def events = Mock(EventLogService)
    def accessService = Mock(AccessService)
    def admin = new AdminController(prompts, users, events)
    def gpm = new GpmController(events, accessService)

    def "admin endpoints delegate to the services"() {
        given:
        def prompt = new PromptRequest("p", true)
        def user = new UserRequest("A1", "Ann", ["read"], false)
        def role = new RoleRequest("R", 1L)
        def day = LocalDate.of(2026, 1, 1)

        when:
        admin.domains()
        admin.versions(2L)
        admin.addPrompt(2L, prompt)
        admin.editPrompt(10L, prompt)
        admin.activatePrompt(10L)
        admin.deletePrompt(10L)
        admin.users()
        admin.addUser(user)
        admin.editUser(1L, user)
        admin.roles()
        admin.addRole(role)
        admin.editRole(4L, role)
        admin.deleteRole(4L)
        admin.metrics(day, day)

        then:
        1 * prompts.domains()
        1 * prompts.versions(2L)
        1 * prompts.add(2L, prompt)
        1 * prompts.edit(10L, prompt)
        1 * prompts.activate(10L)
        1 * prompts.delete(10L)
        1 * users.users()
        1 * users.saveUser(null, user)
        1 * users.saveUser(1L, user)
        1 * users.roles()
        1 * users.saveRole(null, role)
        1 * users.saveRole(4L, role)
        1 * users.deleteRole(4L)
        1 * events.metrics(day, day)
    }

    def "gpm endpoints delegate and cap the page size"() {
        when:
        gpm.access()
        gpm.events("A1", "fx", null, null, true, 2, 5000, "lanId", false)
        gpm.details(7L)

        then:
        1 * accessService.current()
        1 * events.search(new EventLogService.Filter("A1", "fx", null, null, true), 2, 200, "lanId", false)
        1 * events.details(7L)
    }

    @Unroll
    def "access rules - #path with admin=#isAdmin gpm=#isGpm disabled=#isDisabled is allowed=#allowed"() {
        given:
        accessService.current() >> new Access("A1", isAdmin, isGpm, isDisabled)
        def registry = new InterceptorRegistry()
        new AccessConfig(accessService).addInterceptors(registry)
        def request = new MockHttpServletRequest("GET", path)
        ServletRequestPathUtils.parseAndCache(request)

        when:
        def result = null
        try {
            result = registry.interceptors.findAll { it.matches(request) }
                    .every { it.interceptor.preHandle(request, new MockHttpServletResponse(), new Object()) }
        } catch (ResponseStatusException refused) {
            result = !(refused.statusCode.value() == 403 && refused.reason == "User A1 has no access to " + path)
        }

        then:
        result == allowed

        where:
        path                    | isAdmin | isGpm | isDisabled || allowed
        "/api/admin/users"      | true    | true  | false      || true
        "/api/admin/users"      | false   | true  | false      || false
        "/api/admin"            | false   | true  | false      || false
        "/api/gpm/events"       | false   | true  | false      || true
        "/api/gpm/events/7"     | false   | false | false      || false
        "/api/chat"             | false   | false | false      || true
        "/api/chat"             | false   | false | true       || false
        "/api/chat-history/all" | false   | false | true       || false
        "/api/export/csv/7"     | false   | false | true       || false
        "/api/feedback"         | false   | false | true       || false
        "/api/feedback/reasons" | false   | false | false      || true
        "/api/access"           | false   | false | true       || true
        "/api/user/info"        | false   | false | true       || true
    }
}
