package com.bbh.itss.makerchat.controller.advice

import com.bbh.itss.makerchat.controller.admin.AdminController
import com.bbh.itss.makerchat.controller.admin.GpmController
import com.bbh.itss.makerchat.service.admin.AccessService
import com.bbh.itss.makerchat.service.admin.EventLogService
import com.bbh.itss.makerchat.service.admin.PromptAdminService
import com.bbh.itss.makerchat.service.admin.UserAdminService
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
    def users = Mock(UserAdminService)
    def events = Mock(EventLogService)
    MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new AdminController(prompts, users, events), new GpmController(events, Mock(AccessService)))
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

    def "an invalid request body names every rejected field"() {
        when:
        def answer = mvc.perform(post("/api/admin/roles").contentType(MediaType.APPLICATION_JSON).content('{"role":" "}'))

        then:
        answer.andExpect(status().isBadRequest())
                .andExpect(jsonPath('$.detail').value("configId must not be null; role must not be blank"))
        0 * users.saveRole(*_)
    }

    def "a malformed date is answered as a bad request"() {
        expect:
        mvc.perform(get("/api/admin/metrics").param("from", "yesterday"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath('$.detail').exists())
    }
}
