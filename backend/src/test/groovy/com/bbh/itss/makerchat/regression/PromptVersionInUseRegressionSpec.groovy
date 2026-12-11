package com.bbh.itss.makerchat.regression

import com.bbh.itss.makerchat.support.ApplicationSpecification
import com.bbh.securityrequest.validatesession.UserProfile as SecurityProfile
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import org.springframework.transaction.support.TransactionTemplate
import spock.util.concurrent.PollingConditions

import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PromptVersionInUseRegressionSpec extends ApplicationSpecification {

    static final String PROMPTS = "/api/admin/domains/${FOREIGN_EXCHANGE}/prompts"
    static final String SECOND_PROMPT = 'You generate ANSI SQL for the foreign exchange volume dataset. Always filter by a date range.'
    static final String THIRD_PROMPT = 'You generate ANSI SQL for the foreign exchange volume dataset. Never return more than 500 rows.'
    static final String QUESTION = 'Which currency pairs had the highest volume last month?'

    @Autowired
    TransactionTemplate transactions

    ThreadLocal<SecurityProfile> signedInOnThisThread = new ThreadLocal<>()

    @Override
    protected SecurityProfile currentUser() {
        signedInOnThisThread.get() ?: signedIn
    }

    def "a version cannot be changed while its first request is still waiting for the AI service"() {
        given:
        transactions.executeWithoutResult { storeReferenceData() }
        openApplication()
        def businessUser = signedIn
        signInAsAdministrator()
        def second = postJson(PROMPTS, [prompt: SECOND_PROMPT, activate: true])
        def aiLabAnswer = services.holdAiLabAnswer()
        def asking = Executors.newSingleThreadExecutor()
        def answer = asking.submit({
            signedInOnThisThread.set(businessUser)
            ask(QUESTION)
        } as Callable<Map>)
        new PollingConditions(timeout: 10).eventually { assert services.aiLabCalls.size() == 1 }

        when:
        def edit = send(MockMvcRequestBuilders.put("/api/admin/prompts/${second.id}"), [prompt: THIRD_PROMPT, activate: false])
        boolean answeredBeforeTheEdit = answer.done
        aiLabAnswer.countDown()
        def answered = answer.get(30, TimeUnit.SECONDS)

        then:
        !answeredBeforeTheEdit
        edit.status == 409
        json(edit).detail == 'Prompt version 2 has been used by requests and cannot be changed. Save the text as a new version instead.'
        answered.message == null
        services.aiLabCalls[0].json.params.system_prompt == SECOND_PROMPT
        getJson(PROMPTS).find { it.version == 2 }.prompt == SECOND_PROMPT

        cleanup:
        aiLabAnswer?.countDown()
        asking?.shutdownNow()
    }
}
