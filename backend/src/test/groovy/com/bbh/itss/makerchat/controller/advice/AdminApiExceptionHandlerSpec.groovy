package com.bbh.itss.makerchat.controller.advice

import com.bbh.itss.makerchat.controller.admin.AdminController
import com.bbh.itss.makerchat.controller.admin.GpmController
import com.bbh.itss.makerchat.service.admin.AccessService
import com.bbh.itss.makerchat.service.admin.BackendServiceRegistry
import com.bbh.itss.makerchat.service.admin.DomainAdminService
import com.bbh.itss.makerchat.service.admin.EventLogService
import com.bbh.itss.makerchat.service.admin.PromptAdminService
import com.bbh.itss.makerchat.service.admin.ServiceStatusService
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.server.ResponseStatusException
import spock.lang.Specification

import static org.springframework.http.HttpStatus.CONFLICT
import static org.springframework.http.HttpStatus.NOT_FOUND
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

class AdminApiExceptionHandlerSpec extends Specification {

    def prompts = Mock(PromptAdminService)
    def events = Mock(EventLogService)
    def services = Mock(ServiceStatusService)
    MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new AdminController(prompts, events, services, Mock(BackendServiceRegistry), Mock(DomainAdminService)),
                    new GpmController(events, Mock(AccessService), services))
            .setControllerAdvice(new AdminApiExceptionHandler())
            .build()

    def "a business rule violation is answered as a problem document with the reason"() {
        given:
        prompts.delete(7L) >> { throw new ResponseStatusException(CONFLICT, "The active prompt cannot be deleted") }

        expect:
        mvc.perform(delete("/api/admin/prompts/7"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath('$.detail').value("The active prompt cannot be deleted"))
    }

    def "an unknown event is answered as a problem document"() {
        given:
        events.details(9L) >> { throw new ResponseStatusException(NOT_FOUND, "Event 9 not found") }

        expect:
        mvc.perform(get("/api/gpm/events/9"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath('$.detail').value("Event 9 not found"))
    }

    def "an invalid request body names the rejected field"() {
        when:
        def answer = mvc.perform(post("/api/admin/domains/2/prompts").contentType(MediaType.APPLICATION_JSON)
                .content('{"prompt":" "}'))

        then:
        answer.andExpect(status().isBadRequest())
                .andExpect(jsonPath('$.detail').value("prompt must not be blank"))
        0 * prompts.add(*_)
    }

    def "a malformed date is answered as a bad request"() {
        expect:
        mvc.perform(get("/api/admin/metrics").param("from", "yesterday"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath('$.detail').exists())
    }
}
