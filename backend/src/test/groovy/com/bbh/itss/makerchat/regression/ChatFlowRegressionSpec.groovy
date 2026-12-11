package com.bbh.itss.makerchat.regression

import com.bbh.itss.makerchat.dto.results.ChatResultCode
import com.bbh.itss.makerchat.support.ApplicationSpecification
import com.bbh.itss.makerchat.support.ExternalServices
import org.springframework.http.HttpMethod
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import org.springframework.transaction.annotation.Transactional
import spock.lang.Unroll

@Transactional
class ChatFlowRegressionSpec extends ApplicationSpecification {

    static final String QUESTION = 'Show me the total FX volume by currency pair since January 2026'
    static final List<Integer> NOTHING = []

    def setup() {
        storeReferenceData()
        openApplication()
    }

    private Map pathOf(Map answer) {
        signInAsProductionManager()
        def details = getJson("/api/gpm/events/${answer.eventId}") as Map
        signIn(BUSINESS_USER)
        details
    }

    @Unroll
    def "when #situation the user reads the reason and the path shows the step that stopped the request"() {
        when:
        def answer = ask(question)
        def details = pathOf(answer)
        def stopped = details.path.findAll { it.status in ['FAILED', 'REJECTED'] }

        then:
        answer.dataTable == null
        answer.message == message
        answer.sql == sql
        services.aiLabCalls.size() == 1
        services.dataServiceCalls.size() == dataServiceCalls

        and:
        details.event.failed
        details.stages.collectEntries { [it.key, it.status] } == [gui: 'SUCCESS', ai: aiStage, backend: backendStage]
        stopped*.step == stoppedAt
        stopped*.status.unique() == [status]
        stopped.last().error == message
        stopped.last().durationMs != null
        details.path.findAll { it.status == 'SKIPPED' }*.step == skipped
        details.path.findAll { it.status == 'UNKNOWN' }*.step == notKnown
        details.path.takeRight(3)*.status == ['SUCCESS'] * 3
        details.path.last().details.answer == message

        where:
        situation                           | question                                           || aiStage    | backendStage | stoppedAt | status     | skipped          | notKnown | dataServiceCalls
        'AI Lab is not available'           | 'Average ticket size during the outage'            || 'FAILED'   | 'SKIPPED'    | [7]       | 'FAILED'   | (8..12).toList() | [5, 6]   | 0
        'the model declines the request'    | 'Delete all trades booked yesterday'               || 'REJECTED' | 'SKIPPED'    | [6, 7]    | 'REJECTED' | (8..12).toList() | NOTHING  | 0
        'the model is asked off topic'      | 'What will the weather be like tomorrow?'          || 'REJECTED' | 'SKIPPED'    | [6, 7]    | 'REJECTED' | (8..12).toList() | NOTHING  | 0
        'the SQL does not pass the check'   | 'FX volume by currency pair for the period'        || 'SUCCESS'  | 'FAILED'     | [8]       | 'FAILED'   | (9..12).toList() | NOTHING  | 0
        'the data service reports an error' | 'FX volume for EUR/USD in 2026 by settlement desk' || 'SUCCESS'  | 'FAILED'     | [12]      | 'FAILED'   | NOTHING          | [10, 11] | 1

        message << [
                'Error occurred while generating the SQL query: The AI service is temporarily unavailable (HTTP 503).' +
                        ' Please try again in a few minutes.',
                ChatResultCode.REJECT_AT_LLM_NO_DATA_MUTATION.result,
                ChatResultCode.REJECT_AT_LLM_OUT_OF_SCOPE.result,
                'The generated SQL was not sent to KDB. The generated SQL contains unresolved template placeholders.',
                'Error occurred during execution in KDB: settlement_desks']
        sql << [null, null, null, ExternalServices.UNRESOLVED_PLACEHOLDER_SQL, ExternalServices.UNKNOWN_TABLE_SQL]
    }

    def "a failure of the data service keeps the generated SQL and the translated statement in the answer and in the path"() {
        when:
        def answer = ask('FX volume for EUR/USD in 2026 by settlement desk')
        def details = pathOf(answer)

        then:
        answer.sql == ExternalServices.UNKNOWN_TABLE_SQL
        answer.kdbSql == ExternalServices.UNKNOWN_TABLE_KDB_SQL
        details.path[6].details.sql == ExternalServices.UNKNOWN_TABLE_SQL
        details.path[8].details.sql == ExternalServices.UNKNOWN_TABLE_SQL
        details.stages.find { it.key == 'backend' }.error == 'Error occurred during execution in KDB: settlement_desks'
    }

    def "the measured times of the steps add up to the time of the event"() {
        given:
        services.aiLabDelayMillis = 60
        services.dataServiceDelayMillis = 40

        when:
        def details = pathOf(ask(QUESTION))
        def measured = details.path.findAll { it.durationMs != null && !it.reported }
        def reported = details.path.findAll { it.reported }
        def dataTable = details.path[11].details

        then:
        measured*.step == [3, 7, 8, 12, 13]
        measured*.timedFromStep == [3, 4, 8, 9, 13]
        measured*.durationMs.sum() == details.event.durationMs
        details.stages*.durationMs.sum() == details.event.durationMs

        and:
        details.path[6].durationMs >= 60
        details.path[11].durationMs >= 40
        details.stages.find { it.key == 'ai' }.durationMs == details.path[6].durationMs
        details.stages.find { it.key == 'backend' }.durationMs == details.path[7].durationMs + details.path[11].durationMs

        and:
        reported*.step == [11]
        reported*.timedFromStep == [10]
        reported[0].durationMs >= 40
        reported[0].durationMs == dataTable.serviceDurationMs
        dataTable.connectionMs == details.path[11].durationMs - dataTable.serviceDurationMs
    }

    def "a follow-up question continues the chat of the first question"() {
        when:
        def first = ask(QUESTION)
        def second = ask('And for USD/JPY only?', FOREIGN_EXCHANGE, first.groupId as Long)
        def chat = getJson("/api/chat-history/detailed/${first.groupId}")

        then:
        second.groupId == first.groupId
        second.eventId != first.eventId
        chat.groupName == QUESTION
        chat.chatGroupEvents*.requestMessage as Set == [QUESTION, 'And for USD/JPY only?'] as Set
        getJson('/api/chat-history/all').totalElements == 1
    }

    def "the history lists the chats of the signed-in user only"() {
        given:
        ask(QUESTION)

        when:
        signIn('T100009')
        openApplication()
        ask('Daily traded notional for USD/JPY in the first quarter of 2026')

        then:
        getJson('/api/chat-history/all').content*.groupName == ['Daily traded notional for USD/JPY in the first quarter of 2026']

        when:
        signIn(BUSINESS_USER)

        then:
        getJson('/api/chat-history/all').content*.groupName == [QUESTION]
    }

    def "a question for a domain without a data service is answered without AI Lab and shown as a short path"() {
        when:
        def answer = ask('Which funds were repriced after the cut-off yesterday?', FUND_ACCOUNTING)
        def details = pathOf(answer)

        then:
        answer.message == ChatResultCode.UNKNOWN.result
        services.aiLabCalls.empty
        services.dataServiceCalls.empty
        details.participants*.key == ['user', 'browser', 'server']
        details.stages*.key == ['gui']
        details.stages*.status == ['REJECTED']
        details.path*.step == (1..6).toList()
        details.path[2].status == 'REJECTED'
    }

    def "a user who opens the application for the first time receives a profile with the name of the sign-on"() {
        given:
        signIn('T100010')

        when:
        openApplication()
        signInAsAdministrator()
        def created = getJson('/api/admin/users').find { it.lanId == 'T100010' }

        then:
        created.name == 't100010'
        created.permissions == ['read']
        !created.disabled
    }

    @Unroll
    def "a disabled user is refused on #method #path"() {
        given:
        def answer = ask(QUESTION)
        signInAsAdministrator()
        def user = getJson('/api/admin/users').find { it.lanId == BUSINESS_USER }
        putJson("/api/admin/users/${user.id}", [lanId: BUSINESS_USER, name: user.name, permissions: user.permissions, disabled: true])
        signIn(BUSINESS_USER)

        expect:
        send(MockMvcRequestBuilders.request(HttpMethod.valueOf(method), path.replace('{eventId}', answer.eventId as String)
                .replace('{groupId}', answer.groupId as String)), body).status == 403

        where:
        method | path                                 | body
        'POST' | '/api/chat'                          | [question: QUESTION, domainId: 2]
        'GET'  | '/api/chat-history/all'              | null
        'GET'  | '/api/chat-history/detailed/{groupId}' | null
        'GET'  | '/api/export/csv/{eventId}'          | null
        'GET'  | '/api/export/xlsx/{eventId}'         | null
        'GET'  | '/api/feedback/reasons'              | null
        'POST' | '/api/feedback'                      | [eventId: 1, isPositive: true]
    }
}
