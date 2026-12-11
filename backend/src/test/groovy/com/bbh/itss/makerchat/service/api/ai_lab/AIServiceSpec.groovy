package com.bbh.itss.makerchat.service.api.ai_lab

import com.bbh.itss.makerchat.dto.ai.AIRequest
import com.bbh.itss.makerchat.service.admin.PromptAdminService
import com.bbh.itss.makerchat.service.exception.AiLabException
import com.bbh.itss.makerchat.service.exception.AiLabException.Reason
import com.bbh.ta.platform.monitoring.splunk.SplunkLogger
import spock.lang.Specification

class AIServiceSpec extends Specification {

    def aiApi = Mock(AIApiService)
    def prompts = Mock(PromptAdminService)
    def service = new AIService(Mock(AIDomainFileService), aiApi, Mock(SplunkLogger), prompts)

    def "the prompt of the version recorded for the request is sent as the system prompt"() {
        given:
        prompts.promptText(2L, 4L) >> Optional.of("Answer FX questions with one SQL statement")
        AIRequest sent = null

        when:
        def answer = service.translatePromptToQuery("Total volume in 2026?", 2L, 4L)

        then:
        1 * aiApi.callAIApi(_ as AIRequest) >> { AIRequest request ->
            sent = request
            "SELECT SUM(notional_usd) FROM fx_trades"
        }
        answer == "SELECT SUM(notional_usd) FROM fx_trades"
        sent.workflow_id == AIService.WORKFLOW_SQL
        sent.space_code == AIService.SPACE_CODE_BAT
        sent.params.system_prompt == "Answer FX questions with one SQL statement"
        sent.params.prompt.startsWith("Total volume in 2026?")
        sent.params.prompt.contains('{"sql":""}')
    }

    def "the built-in prompt is used for a domain without an active prompt"() {
        given:
        prompts.promptText(null, null) >> Optional.empty()
        AIRequest sent = null

        when:
        service.translatePromptToQuery("Total volume in 2026?")

        then:
        1 * aiApi.callAIApi(_ as AIRequest) >> { AIRequest request ->
            sent = request
            "SELECT 1"
        }
        sent.params.system_prompt == AIService.SYSTEM_PROMPT_SQL
    }

    def "an empty question is answered without calling the AI service"() {
        when:
        def answer = service.translatePromptToQuery(question, 2L, 4L)

        then:
        answer == ""
        0 * aiApi.callAIApi(_)

        where:
        question << [null, "", "   "]
    }

    def "a failure reported by the AI service is passed on unchanged"() {
        given:
        prompts.promptText(2L, 4L) >> Optional.empty()
        def unavailable = AiLabException.fromHttpStatus(503, "maintenance")
        aiApi.callAIApi(_) >> { throw unavailable }

        when:
        service.translatePromptToQuery("Total volume in 2026?", 2L, 4L)

        then:
        def failure = thrown(AiLabException)
        failure.is(unavailable)
    }

    def "any other failure is reported as an unexpected AI service failure"() {
        given:
        prompts.promptText(2L, 4L) >> Optional.empty()
        aiApi.callAIApi(_) >> { throw new IllegalArgumentException("request could not be serialised") }

        when:
        service.translatePromptToQuery("Total volume in 2026?", 2L, 4L)

        then:
        def failure = thrown(AiLabException)
        failure.reason == Reason.UNEXPECTED
        failure.userMessage.contains("request could not be serialised")
    }
}
