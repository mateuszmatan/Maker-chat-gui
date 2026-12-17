package com.bbh.itss.makerchat.controller.admin

import com.bbh.itss.makerchat.config.AccessConfig
import com.bbh.itss.makerchat.dto.admin.AdminDtos.Access
import com.bbh.itss.makerchat.dto.admin.AdminDtos.BackendServiceRequest
import com.bbh.itss.makerchat.dto.admin.AdminDtos.DomainRequest
import com.bbh.itss.makerchat.dto.admin.AdminDtos.PromptRequest
import com.bbh.itss.makerchat.dto.admin.AdminDtos.ServiceStatus
import com.bbh.itss.makerchat.entity.service.BackendServiceType
import com.bbh.itss.makerchat.service.admin.AccessService
import com.bbh.itss.makerchat.service.admin.BackendServiceRegistry
import com.bbh.itss.makerchat.service.admin.DomainAdminService
import com.bbh.itss.makerchat.service.admin.EventLogService
import com.bbh.itss.makerchat.service.admin.PromptAdminService
import com.bbh.itss.makerchat.service.admin.ServiceStatusService
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.util.ServletRequestPathUtils
import spock.lang.Specification
import spock.lang.Unroll

import java.time.LocalDate
import java.time.LocalDateTime

class AdminControllerSpec extends Specification {

    def prompts = Mock(PromptAdminService)
    def events = Mock(EventLogService)
    def accessService = Mock(AccessService)
    def services = Mock(ServiceStatusService)
    def registry = Mock(BackendServiceRegistry)
    def domains = Mock(DomainAdminService)
    def admin = new AdminController(prompts, events, services, registry, domains)
    def gpm = new GpmController(events, accessService, services)

    def "admin endpoints delegate to the services"() {
        given:
        def prompt = new PromptRequest("p", true)
        def day = LocalDate.of(2026, 1, 1)

        when:
        admin.versions(2L)
        admin.addPrompt(2L, prompt)
        admin.editPrompt(10L, prompt)
        admin.activatePrompt(10L)
        admin.deletePrompt(10L)
        admin.metrics(day, day)

        then:
        1 * prompts.versions(2L)
        1 * prompts.add(2L, prompt)
        1 * prompts.edit(10L, prompt)
        1 * prompts.activate(10L)
        1 * prompts.delete(10L)
        1 * events.metrics(day, day)
    }

    def "the domain endpoints delegate to the domain administration"() {
        given:
        def request = new DomainRequest("Securities Lending", true)

        when:
        admin.domains()
        admin.addDomain(request)
        admin.editDomain(4L, request)
        admin.deleteDomain(4L)

        then:
        1 * domains.list()
        1 * domains.add(request)
        1 * domains.edit(4L, request)
        1 * domains.delete(4L)
    }

    def "the backend service endpoints delegate to the registry"() {
        given:
        def request = new BackendServiceRequest("KDB service", BackendServiceType.SQL, 2L, "http://kdb/api/kdb/query", "/actuator/health", 8082)

        when:
        admin.backendServices()
        admin.addBackendService(request)
        admin.editBackendService(5L, request)
        admin.deleteBackendService(5L)

        then:
        1 * registry.list()
        1 * registry.add(request)
        1 * registry.edit(5L, request)
        1 * registry.delete(5L)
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

    def "the admin panel and the GPM view read the same service status"() {
        given:
        def checked = LocalDateTime.of(2026, 12, 15, 10, 0)
        def status = [new ServiceStatus("service:1", "KDB service", "http://kdb/actuator/health", true, checked, checked, 12L, "HTTP 200", 1L)]

        when:
        def forAdministrators = admin.services()
        def forProductionManagers = gpm.services()

        then:
        2 * services.current() >> status
        forAdministrators == status
        forProductionManagers == status
    }

    @Unroll
    def "access rules - #path with admin=#isAdmin gpm=#isGpm is allowed=#allowed"() {
        given:
        accessService.current() >> new Access("A1", isAdmin, isGpm)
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
        path                    | isAdmin | isGpm || allowed
        "/api/admin/domains"    | true    | true  || true
        "/api/admin/domains"    | false   | true  || false
        "/api/admin/metrics"    | false   | false || false
        "/api/admin"            | false   | true  || false
        "/api/admin/services"   | true    | false || true
        "/api/admin/services"   | false   | true  || false
        "/api/gpm/services"     | false   | true  || true
        "/api/gpm/services"     | false   | false || false
        "/api/gpm/events"       | true    | true  || true
        "/api/gpm/events"       | false   | true  || true
        "/api/gpm/events/7"     | false   | false || false
        "/api/chat"             | false   | false || true
        "/api/chat-history/all" | false   | false || true
        "/api/export/csv/7"     | false   | false || true
        "/api/feedback"         | false   | false || true
        "/api/access"           | false   | false || true
        "/api/user/info"        | false   | false || true
    }
}
