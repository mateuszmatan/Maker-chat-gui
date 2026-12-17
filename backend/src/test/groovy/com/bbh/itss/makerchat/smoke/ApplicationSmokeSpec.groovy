package com.bbh.itss.makerchat.smoke

import com.bbh.itss.makerchat.entity.feedback.FeedbackIssueReason
import com.bbh.itss.makerchat.support.ApplicationSpecification
import com.bbh.itss.makerchat.support.ExternalServices
import org.slf4j.LoggerFactory
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import org.springframework.transaction.annotation.Transactional
import spock.lang.Unroll

import java.nio.charset.StandardCharsets

@Transactional
class ApplicationSmokeSpec extends ApplicationSpecification {

    static final String QUESTION = 'Show me the total FX volume by currency pair since January 2026'
    static final String SECOND_PROMPT = 'You generate ANSI SQL for the foreign exchange volume dataset. Always filter by a date range.'

    def setup() {
        storeReferenceData()
    }

    def "a business user opens the application, asks a question and receives the data table"() {
        when:
        def user = openApplication()
        def answer = ask(QUESTION)

        then:
        user.name == BUSINESS_USER
        user.domains == [[id: 2, name: 'Foreign Exchange'], [id: 3, name: 'Fund Accounting Central Pricing']]
        answer.message == null
        answer.sql == ExternalServices.VOLUME_SQL
        answer.kdbSql == ExternalServices.VOLUME_KDB_SQL
        answer.dataTable.dataTableDetails.headers == ExternalServices.VOLUME_COLUMNS
        answer.dataTable.dataTableDetails.rows == ExternalServices.VOLUME_ROWS
        answer.dataTable.totalCount == 2

        and:
        services.aiLabCalls.size() == 1
        services.aiLabCalls[0].authorization == "Bearer ${ExternalServices.AI_LAB_TOKEN}"
        services.aiLabCalls[0].json.params.prompt.startsWith(QUESTION)
        services.aiLabCalls[0].json.params.system_prompt == FIRST_PROMPT
        services.dataServiceCalls*.body == [ExternalServices.VOLUME_SQL]
    }

    def "the question is kept in the chat history and its table can be exported"() {
        given:
        openApplication()
        def answer = ask(QUESTION)

        when:
        def history = getJson('/api/chat-history/all')
        def chat = getJson("/api/chat-history/detailed/${answer.groupId}")
        def csv = send(MockMvcRequestBuilders.get("/api/export/csv/${answer.eventId}"))
        def workbook = send(MockMvcRequestBuilders.get("/api/export/xlsx/${answer.eventId}").queryParam('filenameBase', 'volume'))

        then:
        history.content*.groupName == [QUESTION]
        chat.chatGroupEvents*.requestMessage == [QUESTION]
        chat.chatGroupEvents[0].responseDataTable.dataTableDetails.rows == ExternalServices.VOLUME_ROWS

        and:
        csv.status == 200
        csv.contentType.startsWith('text/csv')
        csv.getContentAsString(StandardCharsets.UTF_8).readLines().take(2)*.replaceAll('[^\\x20-\\x7E]', '') ==
                ['currency_pair,volume_usd', 'EUR/USD,1284500000']
        workbook.status == 200
        workbook.getHeader('Content-Disposition').contains('volume')
        new String(workbook.contentAsByteArray, 0, 2, StandardCharsets.ISO_8859_1) == 'PK'
    }

    def "the user rates an answer and a second rating of the same answer is refused"() {
        given:
        entityManager.persist(new FeedbackIssueReason(reasonName: 'The answer is incorrect', createdBy: 'SYSTEM'))
        openApplication()
        def answer = ask(QUESTION)
        def reason = getJson('/api/feedback/reasons')[0]
        def rating = [eventId: answer.eventId, isPositive: false, issueReasonId: reason.reasonId, comment: 'Volume of one pair is missing']

        when:
        def first = send(MockMvcRequestBuilders.post('/api/feedback'), rating)
        def second = send(MockMvcRequestBuilders.post('/api/feedback'), rating)

        then:
        reason.reasonName == 'The answer is incorrect'
        first.status == 200
        second.status == 409
        second.contentAsString == 'Feedback already submitted for this answer.'
    }

    def "a production manager finds the request in the GPM view with its whole communication path"() {
        given:
        openApplication()
        def answer = ask(QUESTION)
        signInAsProductionManager()

        when:
        def events = getJson('/api/gpm/events', [lanId: BUSINESS_USER])
        def details = getJson("/api/gpm/events/${answer.eventId}")

        then:
        events.totalElements == 1
        events.content[0].eventId == answer.eventId
        events.content[0].lanId == BUSINESS_USER
        events.content[0].promptStart == QUESTION.take(30)
        !events.content[0].failed

        and:
        details.stages*.key == ['gui', 'ai', 'backend']
        details.stages*.name == ['AIden GUI', 'AI Lab', 'KDB service']
        details.stages*.status.every { it == 'SUCCESS' }
        details.participants*.key == ['user', 'browser', 'server', 'aiProxy', 'llm', 'dataService', 'database']
        details.path*.step == (1..15).toList()
        details.path*.status.every { it == 'SUCCESS' }
        details.path[3].label == 'Sends the question and system prompt version 1'
        details.path[11].details.rows == [['EUR/USD', '1284500000'], ['USD/JPY', '902300000']]
        details.path[8].details.traceId == services.dataServiceCalls[0].requestId
    }

    def "an administrator publishes a new prompt version and the next question is sent with it"() {
        given:
        openApplication()
        signInAsAdministrator()

        when:
        def published = postJson("/api/admin/domains/${FOREIGN_EXCHANGE}/prompts", [prompt: SECOND_PROMPT, activate: true])
        def domains = getJson('/api/admin/domains')
        def versions = getJson("/api/admin/domains/${FOREIGN_EXCHANGE}/prompts")

        then:
        published.version == 2
        published.active
        published.createdBy == ADMINISTRATOR
        domains.find { it.id == FOREIGN_EXCHANGE }.activeVersion == 2
        domains.find { it.id == FOREIGN_EXCHANGE }.backend == 'KDB service'
        versions*.version == [2, 1]
        versions*.active == [true, false]

        when:
        signIn(BUSINESS_USER)
        def answer = ask(QUESTION)
        signInAsProductionManager()
        def details = getJson("/api/gpm/events/${answer.eventId}")
        signInAsAdministrator()
        def versionsAfterTheQuestion = getJson("/api/admin/domains/${FOREIGN_EXCHANGE}/prompts")

        then:
        services.aiLabCalls.last().json.params.system_prompt == SECOND_PROMPT
        details.path[3].label == 'Sends the question and system prompt version 2'
        versions*.used == [false, false]
        versionsAfterTheQuestion*.used == [true, false]
    }

    def "an administrator adds a domain, disables it and deletes it while it has no prompts"() {
        given:
        signInAsAdministrator()

        when:
        def created = send(MockMvcRequestBuilders.post('/api/admin/domains'), [name: 'Securities Lending'])
        def added = json(created)
        signIn(BUSINESS_USER)
        def offered = openApplication().domains*.name
        signInAsAdministrator()
        def disabled = putJson("/api/admin/domains/${added.id}", [name: 'Securities Lending', enabled: false])
        signIn(BUSINESS_USER)
        def offeredWhileDisabled = openApplication().domains*.name
        signInAsAdministrator()
        def deleted = delete("/api/admin/domains/${added.id}")

        then:
        created.status == 201
        added.enabled
        added.deletable
        offered == ['Foreign Exchange', 'Fund Accounting Central Pricing', 'Securities Lending']
        !disabled.enabled
        offeredWhileDisabled == ['Foreign Exchange', 'Fund Accounting Central Pricing']
        deleted.status == 200
        getJson('/api/admin/domains')*.name == ['Foreign Exchange', 'Fund Accounting Central Pricing']
    }

    def "an administrator reads the prompt metrics per day, user and domain"() {
        given:
        openApplication()
        ask(QUESTION)
        ask('FX volume for EUR/USD in 2026 by settlement desk')
        signInAsAdministrator()

        when:
        def metrics = getJson('/api/admin/metrics')

        then:
        metrics.total.prompts == 2
        metrics.total.failures == 1
        metrics.total.failurePct == 50.0
        metrics.perDay*.prompts == [2]
        metrics.perUser*.key == [BUSINESS_USER]
        metrics.perDomain*.key == ['2']
    }

    @Unroll
    def "#path is refused for a user without the #permission permission"() {
        when:
        def refused = send(MockMvcRequestBuilders.get(path))

        then:
        refused.status == 403
        refused.contentType == 'application/problem+json'
        json(refused).detail == "User ${BUSINESS_USER} has no access to ${path}"

        where:
        path                  | permission
        '/api/admin/domains'  | 'admin'
        '/api/admin/services' | 'admin'
        '/api/gpm/events'     | 'gpm'
        '/api/gpm/services'   | 'gpm'
    }

    def "an administrator reads the status of every service, of the audit database and of the DLP dictionary"() {
        given:
        signInAsAdministrator()

        expect:
        getJson('/api/admin/services')*.name == ['KDB service', 'IDF service', 'AI Lab', 'Audit database', 'DLP dictionary']
    }

    def "the session validation of the single sign-on library writes warnings and errors only"() {
        given:
        def sessionValidation = LoggerFactory.getLogger('com.bbh.securityrequest.validatesession.SessionValidator')

        expect:
        !sessionValidation.infoEnabled
        sessionValidation.warnEnabled
    }

    def "the API description lists the chat, the admin and the GPM operations"() {
        when:
        def description = getJson('/v3/api-docs')

        then:
        description.paths.keySet().containsAll(['/api/chat', '/api/access', '/api/gpm/events', '/api/gpm/events/{eventId}',
                                                '/api/gpm/services'])
        description.paths.keySet().findAll { it.startsWith('/api/admin') } ==
                ['/api/admin/domains', '/api/admin/domains/{id}', '/api/admin/domains/{domainId}/prompts', '/api/admin/prompts/{id}',
                 '/api/admin/prompts/{id}/active', '/api/admin/metrics', '/api/admin/services', '/api/admin/backend-services',
                 '/api/admin/backend-services/{id}'] as Set
        description.tags*.name.containsAll(['Admin panel', 'GPM view'])
    }

    @Unroll
    def "the page route #route is handed over to the single page application"() {
        expect:
        send(MockMvcRequestBuilders.get(route)).forwardedUrl == '/index.html'

        where:
        route << ['/chat', '/gpm', '/admin']
    }
}
