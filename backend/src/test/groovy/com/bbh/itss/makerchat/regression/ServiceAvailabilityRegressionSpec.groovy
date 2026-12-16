package com.bbh.itss.makerchat.regression

import com.bbh.itss.makerchat.support.ApplicationSpecification
import com.bbh.itss.makerchat.support.ExternalServices
import com.bbh.itss.makerchat.utils.PromptMock
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import org.springframework.transaction.annotation.Transactional
import spock.lang.Unroll
import spock.util.concurrent.PollingConditions

import java.time.LocalDateTime

import static com.bbh.itss.makerchat.support.ExternalServices.AI_LAB_PATH
import static com.bbh.itss.makerchat.support.ExternalServices.CLOSED_WITHOUT_ANSWER
import static com.bbh.itss.makerchat.support.ExternalServices.DATA_SERVICE_PATH
import static com.bbh.itss.makerchat.support.ExternalServices.HEALTH_PATH
import static com.bbh.itss.makerchat.support.ExternalServices.SPARQL_PATH

@Transactional
class ServiceAvailabilityRegressionSpec extends ApplicationSpecification {

    static final String QUESTION = 'Show me the total FX volume by currency pair since January 2026'
    static final List<String> SERVICES = ['KDB service', 'IDF service', 'AI Lab', 'Audit database', 'DLP dictionary']

    @Autowired
    PromptMock preparedQueries

    def soon = new PollingConditions(timeout: 10)

    def setup() {
        storeReferenceData()
        openApplication()
    }

    private List<Map> statusForAdministrator() {
        signInAsAdministrator()
        getJson('/api/admin/services') as List<Map>
    }

    private String preparedQuestion() {
        preparedQueries.promptsPerCurrentEnv.keySet().first()
    }

    def "every service the application calls, the audit database and the DLP dictionary are reported as responding"() {
        when:
        List<Map> status = null
        soon.eventually {
            status = statusForAdministrator()
            assert status.every { it.up }
        }

        then:
        status*.name == SERVICES
        status*.key.drop(2) == ['ai-lab', 'database', 'dlp-dictionary']
        status*.key.take(2) == status*.serviceId.take(2).collect { "service:${it}".toString() }
        status*.address == ["${services.baseUrl}${HEALTH_PATH}", "${services.baseUrl}${HEALTH_PATH}",
                            "${services.baseUrl}${AI_LAB_PATH}", null, null]
        status*.detail.take(3) == ['HTTP 200', 'HTTP 200', 'HTTP 405']
        status[3].detail ==~ /H2 \d+\.\d+/
        status[4].detail == "${ExternalServices.SENSITIVE_SOURCES.size() + 1} entries"
        status.take(4).every { it.lastResponse == it.checkedAt && it.responseMs >= 0 }
        status[4].lastResponse != null

        and:
        services.aiLabCalls.empty
        services.dataServiceCalls.empty
    }

    def "a service that stops responding is reported with the reason and keeps the time of its last answer"() {
        given:
        def whileResponding = statusForAdministrator()

        when:
        services.stopAnswering(HEALTH_PATH, AI_LAB_PATH)
        def afterwards = statusForAdministrator()

        then:
        whileResponding.take(3)*.up == [true, true, true]
        afterwards.take(3)*.up == [false, false, false]
        afterwards.take(3)*.detail == [CLOSED_WITHOUT_ANSWER] * 3
        afterwards.take(3)*.lastResponse == whileResponding.take(3)*.lastResponse
        afterwards.take(3).every { it.responseMs == null && LocalDateTime.parse(it.checkedAt) > LocalDateTime.parse(it.lastResponse) }
        afterwards[3].up
    }

    def "a service whose health check fails is reported as not responding and as responding again once it recovers"() {
        when:
        services.healthStatus = 503
        def failing = statusForAdministrator()
        services.healthStatus = 200
        def recovered = statusForAdministrator()

        then:
        failing.take(3)*.up == [false, false, true]
        failing.take(2)*.detail == ['HTTP 503', 'HTTP 503']
        recovered.take(3)*.up == [true, true, true]
    }

    def "a production manager reads the same status and a business user reads none"() {
        when:
        signInAsProductionManager()
        def forProductionManagers = getJson('/api/gpm/services')
        def adminPanel = send(MockMvcRequestBuilders.get('/api/admin/services'))
        signIn(BUSINESS_USER)
        def gpmView = send(MockMvcRequestBuilders.get('/api/gpm/services'))

        then:
        forProductionManagers*.name == SERVICES
        adminPanel.status == 403
        gpmView.status == 403
    }

    @Unroll
    def "when #situation the user reads which service did not respond and the GPM view shows the same message"() {
        given:
        failure.call(services)

        when:
        def answer = ask(domainId == FOREIGN_EXCHANGE ? QUESTION : preparedQuestion(), domainId)
        signInAsProductionManager()
        def failedEvents = getJson('/api/gpm/events', [failedOnly: true]).content
        def details = getJson("/api/gpm/events/${answer.eventId}")

        then:
        answer.message == message
        answer.dataTable == null
        answer.sql == sql

        and:
        failedEvents*.eventId == [answer.eventId]
        failedEvents[0].failure == message
        details.event.failure == message
        details.stages.findAll { it.status == 'FAILED' }.collectEntries { [it.key, it.error] } == [(stage): message]
        details.path.last().details.answer == message

        where:
        situation                                | domainId         | stage     | sql
        'AI Lab closes the connection'           | FOREIGN_EXCHANGE | 'ai'      | null
        'the data service closes the connection' | FOREIGN_EXCHANGE | 'backend' | ExternalServices.VOLUME_SQL
        'the data service is not running'        | FOREIGN_EXCHANGE | 'backend' | ExternalServices.VOLUME_SQL
        'the IDF service closes the connection'  | FUND_ACCOUNTING  | 'backend' | null

        failure << [{ ExternalServices external -> external.stopAnswering(AI_LAB_PATH) },
                    { ExternalServices external -> external.stopAnswering(DATA_SERVICE_PATH) },
                    { ExternalServices external -> external.gatewayStatusOfTheDataService = 503 },
                    { ExternalServices external -> external.stopAnswering(SPARQL_PATH) }]
        message << ["AI Lab is not responding (${CLOSED_WITHOUT_ANSWER}).".toString(),
                    "KDB service is not responding (${CLOSED_WITHOUT_ANSWER}).".toString(),
                    "KDB service is not responding (HTTP 503: ${ExternalServices.GATEWAY_ANSWER}).".toString(),
                    "IDF service is not responding (${CLOSED_WITHOUT_ANSWER}).".toString()]
    }

    def "a question for the IDF service is answered from its rows when the service responds"() {
        when:
        def answer = ask(preparedQuestion(), FUND_ACCOUNTING)

        then:
        answer.message == null
        answer.dataTable.dataTableDetails.rows == ExternalServices.FUND_PRICES
        services.sparqlCalls.size() == 1
        services.aiLabCalls.empty
    }

    def "every view of the application is served while no service responds"() {
        given:
        ask(QUESTION)
        services.stopAnswering()

        when:
        def user = openApplication()
        def history = getJson('/api/chat-history/all', [page: 0, size: 10])
        signInAsAdministrator()
        def events = getJson('/api/gpm/events')
        def metrics = getJson('/api/admin/metrics')
        def domains = getJson('/api/admin/domains')
        def status = getJson('/api/admin/services')

        then:
        user.domains*.id == [FOREIGN_EXCHANGE as int, FUND_ACCOUNTING as int]
        history.content*.groupName == [QUESTION]
        events.totalElements == 1
        metrics.total.prompts == 1
        domains*.id == [FOREIGN_EXCHANGE as int, FUND_ACCOUNTING as int]
        status.findAll { !it.up }*.name == ['KDB service', 'IDF service', 'AI Lab']
    }
}
