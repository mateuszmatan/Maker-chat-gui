package com.bbh.itss.makerchat.regression

import com.bbh.itss.makerchat.support.ApplicationSpecification
import com.bbh.itss.makerchat.support.ExternalServices
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import org.springframework.transaction.annotation.Transactional
import spock.lang.Unroll

@Transactional
class ApiContractRegressionSpec extends ApplicationSpecification {

    static final String QUESTION = 'Show me the total FX volume by currency pair since January 2026'
    static final String LOCAL_DATE_TIME = /\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(\.\d{1,9})?/
    static final Set<String> EVENT_ROW = ['eventId', 'lanId', 'requestTimestamp', 'promptStart', 'domainId', 'failed', 'durationMs',
                                          'failure']
    static final Set<String> SERVICE_STATUS = ['key', 'name', 'address', 'up', 'checkedAt', 'lastResponse', 'responseMs', 'detail',
                                               'serviceId']
    static final Set<String> BACKEND_SERVICE = ['id', 'name', 'type', 'domainId', 'domainName', 'endpointUrl', 'healthUrl', 'port',
                                                'endpoint', 'health', 'createdBy', 'createdTimestamp', 'updatedBy', 'updatedTimestamp']
    static final Set<String> BUCKET = ['key', 'prompts', 'failures', 'failurePct', 'p95Ms']

    Map answer

    def setup() {
        storeReferenceData()
        openApplication()
        answer = ask(QUESTION)
    }

    def "the chat answer keeps the fields the result view reads"() {
        expect:
        answer.keySet() == ['dataTable', 'message', 'groupId', 'eventId', 'sql', 'kdbSql'] as Set
        answer.dataTable.keySet() == ['dataTableDetails', 'totalCount', 'actualCount'] as Set
        answer.dataTable.dataTableDetails.keySet() == ['eventId', 'headers', 'rows'] as Set
        answer.dataTable.dataTableDetails.eventId == answer.eventId
    }

    def "the user information keeps the fields the domain picker reads"() {
        expect:
        openApplication() == [name: BUSINESS_USER, domains: [[id: 2, name: 'Foreign Exchange'],
                                                             [id: 3, name: 'Fund Accounting Central Pricing']]]
    }

    def "the chat history keeps the fields the history panel reads"() {
        when:
        def page = getJson('/api/chat-history/all', [page: 0, size: 10])
        def chat = getJson("/api/chat-history/detailed/${answer.groupId}")
        def title = getJson("/api/chat-history/meta-data/${answer.groupId}")

        then:
        page.keySet().containsAll(['content', 'totalElements', 'totalPages', 'number', 'size', 'last'])
        page.content[0].keySet() == ['groupId', 'domainId', 'userId', 'groupName', 'createdTimestamp'] as Set
        chat.keySet() == ['groupId', 'domainId', 'userId', 'groupName', 'createdTimestamp', 'updatedTimestamp', 'chatGroupEvents'] as Set
        chat.chatGroupEvents[0].keySet() == ['eventId', 'sessionId', 'requestId', 'userId', 'requestMessage', 'responseMessage',
                                             'responseDataTable', 'executedSql', 'executedKdbSql', 'requestTimestamp',
                                             'responseTimestamp'] as Set
        title.groupName == QUESTION
        title.chatGroupEvents == []
    }

    def "the admin API keeps the fields the admin panel reads"() {
        given:
        signInAsAdministrator()

        expect:
        getJson('/api/access') == [lanId: ADMINISTRATOR, admin: true, gpm: true]
        getJson('/api/admin/domains')*.keySet().every {
            it == ['id', 'name', 'activeVersion', 'backend', 'enabled', 'promptVersions', 'prompts', 'lastPrompt', 'deletable',
                   'createdBy', 'createdTimestamp', 'updatedBy', 'updatedTimestamp'] as Set
        }
        getJson("/api/admin/domains/${FOREIGN_EXCHANGE}/prompts")[0].keySet() ==
                ['id', 'domainId', 'version', 'prompt', 'active', 'used', 'createdBy', 'createdTimestamp', 'updatedBy', 'updatedTimestamp'] as Set
    }

    def "the service status keeps the fields the status table and the GPM notice read"() {
        when:
        signInAsAdministrator()
        def forAdministrators = getJson('/api/admin/services')
        signInAsProductionManager()
        def forProductionManagers = getJson('/api/gpm/services')

        then:
        (forAdministrators + forProductionManagers)*.keySet().every { it == SERVICE_STATUS }
        forAdministrators*.key == forProductionManagers*.key
        forAdministrators.every { it.up instanceof Boolean && it.checkedAt ==~ LOCAL_DATE_TIME }
    }

    def "the registered services keep the fields the services table and the service form read"() {
        when:
        signInAsAdministrator()
        def registered = getJson('/api/admin/backend-services')

        then:
        registered*.keySet().every { it == BACKEND_SERVICE }
        registered*.type == ['SQL', 'IDF']
        registered.every { it.port instanceof Integer && it.createdTimestamp ==~ LOCAL_DATE_TIME }
    }

    def "the metrics keep the fields the charts and tables read"() {
        given:
        signInAsAdministrator()

        when:
        def metrics = getJson('/api/admin/metrics')

        then:
        metrics.keySet() == ['total', 'perDay', 'perUser', 'perDomain', 'p95AiMs', 'p95BackendMs'] as Set
        ([metrics.total] + metrics.perDay + metrics.perUser + metrics.perDomain)*.keySet().every { it == BUCKET }
        metrics.total.key == 'total'
        metrics.perDay[0].key ==~ /\d{4}-\d{2}-\d{2}/
    }

    def "the GPM API keeps the fields the event table and the path view read"() {
        given:
        signInAsProductionManager()

        when:
        def page = getJson('/api/gpm/events')
        def details = getJson("/api/gpm/events/${answer.eventId}")

        then:
        page.keySet() == ['content', 'totalElements'] as Set
        page.content[0].keySet() == EVENT_ROW
        details.keySet() == ['event', 'stages', 'participants', 'path'] as Set
        details.event.keySet() == EVENT_ROW
        details.stages*.keySet().every { it == ['key', 'name', 'status', 'startedAt', 'durationMs', 'error', 'details'] as Set }
        details.participants*.keySet().every { it == ['key', 'name', 'role'] as Set }
        details.path*.keySet().every {
            it == ['step', 'stage', 'from', 'to', 'label', 'status', 'at', 'durationMs', 'timedFromStep', 'reported', 'note',
                   'error', 'details'] as Set
        }

        and:
        details.path[2].details.metadata.keySet() ==
                ['eventId', 'requestId', 'sessionId', 'lanId', 'domainId', 'chatGroupId', 'promptVersion'] as Set
        details.path[11].details.keySet() ==
                ['sql', 'columns', 'rows', 'totalRows', 'executedKdbSql', 'serviceDurationMs', 'traceId', 'connectionMs'] as Set
        details.path[11].details.serviceDurationMs instanceof Integer
    }

    def "timestamps are written as local date-times in ISO format and statuses as text"() {
        given:
        signInAsProductionManager()

        when:
        def details = getJson("/api/gpm/events/${answer.eventId}")

        then:
        details.event.requestTimestamp ==~ LOCAL_DATE_TIME
        details.stages*.startedAt.every { it ==~ LOCAL_DATE_TIME }
        details.path*.at.findAll().every { it ==~ LOCAL_DATE_TIME }
        (details.stages*.status + details.path*.status).every { it in ['SUCCESS', 'FAILED', 'REJECTED', 'SKIPPED', 'UNKNOWN'] }
    }

    def "the request to AI Lab keeps its shape"() {
        when:
        def call = services.aiLabCalls[0]

        then:
        call.contentType == 'application/json'
        call.authorization == "Bearer ${ExternalServices.AI_LAB_TOKEN}"
        call.json.keySet() == ['workflow_id', 'space_code', 'params'] as Set
        call.json.workflow_id == 'sql'
        call.json.space_code == 'S_BAT'
        call.json.params == [prompt: QUESTION + ' Please answer only in such json format:  {"sql":""}', system_prompt: FIRST_PROMPT]
    }

    def "the SQL is sent to the data service as plain text under the request id of the event"() {
        given:
        signInAsProductionManager()

        when:
        def call = services.dataServiceCalls[0]
        def details = getJson("/api/gpm/events/${answer.eventId}")

        then:
        call.body == ExternalServices.VOLUME_SQL
        call.contentType == 'application/json'
        call.requestId ==~ /[0-9a-f]{32}/
        call.requestId == details.path[2].details.metadata.requestId
        call.requestId == details.path[8].details.traceId
    }

    @Unroll
    def "#failure is answered as a problem document with status #status"() {
        given:
        signInAsAdministrator()

        when:
        def response = send(request, body)
        def problem = json(response)

        then:
        response.status == status
        response.contentType == 'application/problem+json'
        problem.keySet().containsAll(['title', 'status', 'detail', 'instance'])
        problem.status == status
        problem.detail == detail

        where:
        failure                    | request                                                 | body                         || status | detail
        'an unknown event'         | MockMvcRequestBuilders.get('/api/gpm/events/999999')    | null                         || 404    | 'Event 999999 not found'
        'an unknown domain'        | MockMvcRequestBuilders.get('/api/admin/domains/99/prompts') | null                     || 404    | 'Domain 99 not found'
        'an empty prompt'          | MockMvcRequestBuilders.post('/api/admin/domains/2/prompts') | [prompt: ' ', activate: false] || 400 | 'prompt must not be blank'
        'a domain without a name'  | MockMvcRequestBuilders.post('/api/admin/domains')       | [name: '']                   || 400    | 'name must not be blank'
        'a domain with prompts'    | MockMvcRequestBuilders.delete('/api/admin/domains/2')   | null                         || 409    | 'Domain Foreign Exchange has prompts and cannot be deleted. Disable it instead.'
        'an unknown prompt version' | MockMvcRequestBuilders.put('/api/admin/prompts/999999/active') | null                || 404    | 'Prompt version 999999 not found'
    }
}
