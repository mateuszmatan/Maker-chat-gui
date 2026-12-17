package com.bbh.itss.makerchat.service

import com.bbh.itss.makerchat.dto.ChatRequest
import com.bbh.itss.makerchat.dto.results.ChatResultCode
import com.bbh.itss.makerchat.entity.Event
import com.bbh.itss.makerchat.entity.chat.ChatGroup
import com.bbh.itss.makerchat.entity.service.BackendService
import com.bbh.itss.makerchat.entity.service.BackendServiceType
import com.bbh.itss.makerchat.entity.user.UserProfile
import com.bbh.itss.makerchat.entity.user.domain.DomainRegistry
import com.bbh.itss.makerchat.repository.DomainRegistryRepository
import com.bbh.itss.makerchat.service.admin.BackendServiceRegistry
import com.bbh.itss.makerchat.service.api.ai_lab.AIService
import com.bbh.itss.makerchat.service.api.idf.IDFSparqlService
import com.bbh.itss.makerchat.service.api.kdb.KDBSqlService
import com.bbh.itss.makerchat.service.api.kdb.dto.KdbResponse
import com.bbh.itss.makerchat.service.exception.AiLabException
import com.bbh.itss.makerchat.service.exception.KdbQueryException
import com.bbh.itss.makerchat.service.exception.ServiceUnavailableException
import com.bbh.itss.makerchat.utils.PromptMock
import com.bbh.ta.platform.monitoring.splunk.SplunkLogger
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.web.reactive.function.client.WebClientRequestException
import spock.lang.Specification
import spock.lang.Unroll

import java.time.LocalDateTime

class ChatRequestServiceSpec extends Specification {

    static final Long FX = 2L
    static final Long FUND_ACCOUNTING = 3L
    static final String DATA_SERVICE = "http://data-service:8082/api/kdb/query"
    static final String STANDBY_DATA_SERVICE = "http://standby-data-service:8082/api/kdb/query"
    static final String SQL = "SELECT currency_pair FROM fx_trades WHERE trade_date >= DATE '2026-01-01'"
    static final String KDB_SQL = "select currency_pair from fx_trades where trade_date>=2026.01.01"
    static final String SPARQL = "SELECT ?fund ?nav WHERE { ?fund ?p ?nav }"
    static final String AI_LAB_NOT_RESPONDING = "AI Lab is not responding (HTTP 503)."
    static final String GENERAL_ERROR_FOR_EVENT_41 =
            "Sorry, it looks like something went wrong during answer generation. (reference: Event ID 41)"

    def audit = Mock(ChatAuditService)
    def userDomainContexts = new UserDomainContextService()
    def users = Mock(UserService)
    def exampleQueries = Mock(PromptMock)
    def idf = Mock(IDFSparqlService)
    def kdb = Mock(KDBSqlService)
    def domains = Mock(DomainRegistryRepository)
    def ai = Mock(AIService)
    def kdbService = registered(1L, "KDB service", BackendServiceType.SQL, FX, DATA_SERVICE)
    def standbyKdbService = registered(2L, "KDB service standby", BackendServiceType.SQL, FX, STANDBY_DATA_SERVICE)
    def idfService = registered(3L, "IDF service", BackendServiceType.IDF, FUND_ACCOUNTING, "http://idf:8089/api/query")
    def standbyIdfService = registered(4L, "IDF service standby", BackendServiceType.IDF, FUND_ACCOUNTING, "http://idf-standby:8089/api/query")
    def sqlServicesOfFx = [kdbService]
    def idfServicesOfFundAccounting = [idfService]
    def idfServicesOfFx = []
    def registry = Stub(BackendServiceRegistry) {
        forDomain(FX, BackendServiceType.SQL) >> { sqlServicesOfFx }
        forDomain(FX, BackendServiceType.IDF) >> { idfServicesOfFx }
        forDomain(FUND_ACCOUNTING, BackendServiceType.IDF) >> { idfServicesOfFundAccounting }
        forDomain(_, _) >> []
    }

    def service = new ChatRequestService(audit, userDomainContexts, users, exampleQueries, idf, kdb, domains, ai, registry,
            Mock(SplunkLogger))
    def event = new Event(eventId: 41L, requestId: "req-41", chatGroup: new ChatGroup(groupId: 9L))

    def setup() {
        service.dataTableMessagesMaxCount = 2
        users.findOrCreateUserProfile() >> new UserProfile(userLanId: "A100001")
        userDomainContexts.setContext("A100001", 77L, "2,3")
        domains.findByDomainId(FX) >> new DomainRegistry(domainId: FX, activeConfigVersion: 4L)
    }

    private static BackendService registered(Long id, String name, BackendServiceType type, Long domainId, String endpoint) {
        new BackendService(serviceId: id, name: name, type: type, domainId: domainId, endpointUrl: endpoint, healthUrl: "/actuator/health",
                port: 8082 + (type == BackendServiceType.IDF ? 7 : 0))
    }

    private ChatRequest question(String text, Long domainId = FX) {
        def request = new ChatRequest(text, null, domainId)
        audit.recordChatAuditInitEntry(request) >> event
        request
    }

    def "a question without text is refused before anything is audited"() {
        when:
        service.processChatRequest(request)

        then:
        def refusal = thrown(IllegalArgumentException)
        refusal.message == "ChatRequest and question must not be null or empty."
        0 * audit._

        where:
        request << [null, new ChatRequest(null, null, FX), new ChatRequest("   ", null, FX)]
    }

    def "a question in a data service domain is answered with the rows, the SQL and the statement run by KDB"() {
        given:
        def request = question("Which pairs traded in 2026?")
        def answer = new KdbResponse(columns: ["currency_pair"], dataTable: [[currency_pair: "EURUSD"], [currency_pair: "USDJPY"], [currency_pair: "GBPUSD"]],
                executedSql: SQL, executedKdbSql: KDB_SQL)

        when:
        def response = service.processChatRequest(request)

        then:
        1 * ai.translatePromptToQuery("Which pairs traded in 2026?", FX, 4L) >> SQL
        1 * kdb.querySql(DATA_SERVICE, SQL, "req-41") >> answer
        1 * audit.recordChatAuditResponseFromLLM(41L, SQL)
        1 * audit.recordChatAuditResult(41L, answer)
        1 * audit.recordChatAuditStages({ Event audited ->
            audited.activeConfigVersion == 4L && audited.userDomainMapId == 77L && audited.sqlExecuted == SQL &&
                    audited.requestToLLMTimestamp && audited.sqlExecutionTimestamp && audited.sqlResponseTimestamp &&
                    audited.backendServiceName == "KDB service"
        })

        and:
        response.message() == null
        response.groupId() == 9L
        response.eventId() == 41L
        response.sql() == SQL
        response.kdbSql() == KDB_SQL
        response.dataTable().totalCount() == 3
        response.dataTable().actualCount() == 2
        response.dataTable().dataTableDetails().headers == ["currency_pair"]
        response.dataTable().dataTableDetails().rows == [[currency_pair: "EURUSD"], [currency_pair: "USDJPY"]]
    }

    def "the prompt version is recorded with the event before the question is sent with the prompt of that version"() {
        given:
        def request = question("Which pairs traded in 2026?")

        when:
        service.processChatRequest(request)

        then:
        1 * audit.recordChatAuditStages({ Event recorded ->
            recorded.activeConfigVersion == 4L && recorded.userDomainMapId == 77L && !recorded.requestToLLMTimestamp
        })

        then:
        1 * ai.translatePromptToQuery("Which pairs traded in 2026?", FX, 4L) >> SQL

        then:
        1 * audit.recordChatAuditStages(event)
    }

    def "an answer without columns and rows is returned as an empty table"() {
        given:
        def request = question("Which pairs traded in 2026?")
        ai.translatePromptToQuery(_, _, _) >> SQL
        kdb.querySql(_, _, _) >> new KdbResponse()

        when:
        def response = service.processChatRequest(request)

        then:
        response.dataTable().totalCount() == 0
        response.dataTable().dataTableDetails().headers == []
        response.dataTable().dataTableDetails().rows == []
    }

    def "an AI Lab that does not respond is named in the answer and nothing is sent to the data service"() {
        given:
        def request = question("Which pairs traded in 2026?")
        ai.translatePromptToQuery(_, _, _) >> { throw AiLabException.fromHttpStatus(503, "maintenance") }

        when:
        def response = service.processChatRequest(request)

        then:
        0 * kdb._
        1 * audit.recordChatAuditResult(41L, AI_LAB_NOT_RESPONDING)
        2 * audit.recordChatAuditStages(event)

        and:
        response.message() == AI_LAB_NOT_RESPONDING
        response.sql() == null
        response.dataTable() == null
    }

    @Unroll
    def "an answer of the language model that is #description is explained to the user"() {
        given:
        def request = question("Delete the trades of yesterday")
        ai.translatePromptToQuery(_, _, _) >> modelAnswer

        when:
        def response = service.processChatRequest(request)

        then:
        response.message() == shown
        response.sql() == null
        0 * kdb._
        1 * audit.recordChatAuditResponseFromLLM(41L, modelAnswer)
        1 * audit.recordChatAuditResult(41L, shown)

        where:
        description                | modelAnswer                        | shown
        "a refusal to change data" | "REJECT_AT_LLM_NO_DATA_MUTATION"   | ChatResultCode.REJECT_AT_LLM_NO_DATA_MUTATION.result
        "out of scope"             | "REJECT_AT_LLM_OUT_OF_SCOPE"       | ChatResultCode.REJECT_AT_LLM_OUT_OF_SCOPE.result
        "missing a date range"     | "REJECT_AT_LLM_INVALID_DATE_RANGE" | ChatResultCode.REJECT_AT_LLM_INVALID_DATE_RANGE.result
        "neither SQL nor a code"   | "I can not help with that"         | "Error occurred while generating the SQL query: the AI service did not return a SQL query (response: I can not help with that)."
        "empty"                    | null                               | "Error occurred while generating the SQL query: the AI service did not return a SQL query (empty response)."
    }

    def "SQL that fails the check before execution is shown to the user but not sent to the data service"() {
        given:
        def unsupported = "SELECT currency_pair FROM fx_trades FETCH FIRST 5 ROWS ONLY"
        def request = question("Top five pairs in 2026")
        ai.translatePromptToQuery(_, _, _) >> unsupported

        when:
        def response = service.processChatRequest(request)

        then:
        response.message() == "The generated SQL was not sent to KDB. The generated SQL uses FETCH FIRST; LIMIT is required for KDB."
        response.sql() == unsupported
        response.kdbSql() == null
        0 * kdb._
    }

    def "an AI Lab that answers with an error is reported as a failure of the SQL generation"() {
        given:
        def request = question("Which pairs traded in 2026?")
        ai.translatePromptToQuery(_, _, _) >> { throw AiLabException.fromHttpStatus(401, "token expired") }

        when:
        def response = service.processChatRequest(request)

        then:
        0 * kdb._
        response.message() == "Error occurred while generating the SQL query: The AI service rejected our credentials (HTTP 401). Please contact support."
    }

    @Unroll
    def "a data service failure caused by #description keeps the generated SQL in the answer"() {
        given:
        def request = question("Which pairs traded in 2026?")
        ai.translatePromptToQuery(_, _, _) >> SQL
        kdb.querySql(DATA_SERVICE, SQL, "req-41") >> { throw failure }

        when:
        def response = service.processChatRequest(request)

        then:
        1 * audit.recordChatAuditResult(41L, shown)

        and:
        response.message() == shown
        response.sql() == SQL
        response.kdbSql() == statementRunByKdb
        response.dataTable() == null

        where:
        description              | failure                                                   | shown                                                             | statementRunByKdb
        "a rejected statement"   | new KdbQueryException(SQL, KDB_SQL, "type mismatch", 500) | "Error occurred during execution in KDB: type mismatch"           | KDB_SQL
        "an unavailable service" | new ServiceUnavailableException("HTTP 503: maintenance")  | "KDB service is not responding (HTTP 503: maintenance)."          | null
        "a service without an answer in time" | new ServiceUnavailableException("no answer within 120 seconds") | "KDB service is not responding (no answer within 120 seconds)." | null
        "an unreachable service" | new WebClientRequestException(new ConnectException("Connection refused"), HttpMethod.POST, URI.create(DATA_SERVICE), HttpHeaders.EMPTY) | "KDB service is not responding (Connection refused)." | null
        "an unexpected error"    | new IllegalStateException("decoder failed")               | "Error occurred during execution in KDB: decoder failed"          | null
    }

    def "a data service that answers nothing is reported as a failure"() {
        given:
        def request = question("Which pairs traded in 2026?")
        ai.translatePromptToQuery(_, _, _) >> SQL
        kdb.querySql(_, _, _) >> null

        expect:
        service.processChatRequest(request).message() == "Error occurred during execution in KDB: KDB service returned an empty response"
    }

    def "a failing audit does not turn a successful answer into an error"() {
        given:
        def request = question("Which pairs traded in 2026?")
        ai.translatePromptToQuery(_, _, _) >> SQL
        kdb.querySql(_, _, _) >> new KdbResponse(columns: ["currency_pair"], dataTable: [[currency_pair: "EURUSD"]], executedSql: SQL)
        audit.recordChatAuditResponseFromLLM(_, _) >> { throw new IllegalStateException("audit database is down") }
        audit.recordChatAuditResult(_, _) >> { throw new IllegalStateException("audit database is down") }
        audit.recordChatAuditStages(_) >> { throw new IllegalStateException("audit database is down") }

        when:
        def response = service.processChatRequest(request)

        then:
        response.message() == null
        response.dataTable().totalCount() == 1
    }

    def "a user whose domains were not loaded in this instance gets the general error with the event reference"() {
        given:
        userDomainContexts.removeByLanId("A100001")
        def request = question("Which pairs traded in 2026?")

        when:
        def response = service.processChatRequest(request)

        then:
        0 * ai._
        1 * audit.recordChatAuditResult(41L, GENERAL_ERROR_FOR_EVENT_41)

        and:
        response.message() == GENERAL_ERROR_FOR_EVENT_41
        response.eventId() == 41L
    }

    def "a known fund accounting question is answered from the IDF service"() {
        given:
        def request = question("What is the NAV of fund A?", FUND_ACCOUNTING)
        exampleQueries.getPromptsPerCurrentEnv() >> ["What is the NAV of fund A?": SPARQL]
        def rows = [[fund: "A", nav: "100.25"], [fund: "A2", nav: "99.10"], [fund: "A3", nav: "98.00"]]

        when:
        def response = service.processChatRequest(request)

        then:
        1 * idf.querySparql(idfService, SPARQL) >> rows
        1 * audit.recordChatAuditResponseFromLLM(41L, SPARQL)
        1 * audit.recordChatAuditFinalSparql(41L, SPARQL)
        1 * audit.recordChatAuditResult(41L, rows)
        response.message() == null
        response.dataTable().totalCount() == 3
        response.dataTable().actualCount() == 2
        response.sql() == null
        0 * ai._
    }

    def "a fund accounting query that would change data is refused"() {
        given:
        def request = question("Remove fund A", FUND_ACCOUNTING)
        exampleQueries.getPromptsPerCurrentEnv() >> ["Remove fund A": "DELETE WHERE { ?fund ?p ?nav }"]

        when:
        def response = service.processChatRequest(request)

        then:
        response.message() == ChatResultCode.INVALID_QUERY.result
        0 * idf._
        1 * audit.recordChatAuditResult(41L, ChatResultCode.INVALID_QUERY.result)
    }

    def "an IDF service that does not respond is named in the answer"() {
        given:
        def request = question("What is the NAV of fund A?", FUND_ACCOUNTING)
        exampleQueries.getPromptsPerCurrentEnv() >> ["What is the NAV of fund A?": SPARQL]
        idf.querySparql(idfService, SPARQL) >> { throw new ServiceUnavailableException("HTTP 503: IDF is restarting") }

        when:
        def response = service.processChatRequest(request)

        then:
        response.message() == "IDF service is not responding (HTTP 503: IDF is restarting)."
        1 * audit.recordChatAuditResult(41L, "IDF service is not responding (HTTP 503: IDF is restarting).")
    }

    @Unroll
    def "#description is answered with the no information message"() {
        given:
        def request = question("What is the weather in Boston?", domainId)
        exampleQueries.getPromptsPerCurrentEnv() >> [:]

        when:
        def response = service.processChatRequest(request)

        then:
        response.message() == ChatResultCode.UNKNOWN.result
        response.dataTable() == null
        1 * audit.recordChatAuditResult(41L, ChatResultCode.UNKNOWN.result)
        0 * ai._
        0 * idf._

        where:
        description                            | domainId
        "an unknown fund accounting question"  | FUND_ACCOUNTING
    }

    def "a question in a disabled domain is refused before a service is asked and the refusal is stored with the event"() {
        given:
        def request = question("Which pairs traded in 2026?")

        when:
        def response = service.processChatRequest(request)

        then:
        1 * domains.findByDomainId(FX) >> new DomainRegistry(domainId: FX, activeConfigVersion: 4L, disabledTimestamp: LocalDateTime.now())
        response.message() == "This domain is disabled and takes no questions. Start a new chat in another domain."
        response.dataTable() == null
        response.eventId() == 41L
        1 * audit.recordChatAuditResult(41L, ChatResultCode.DOMAIN_DISABLED.result)
        0 * ai._
        0 * kdb._
        0 * idf._
    }

    def "a question in a domain without a registered service tells the user that an administrator can add one"() {
        given:
        def request = question("Which pairs traded in 2026?", 99L)

        when:
        def response = service.processChatRequest(request)

        then:
        response.message() == ChatResultCode.NO_BACKEND_SERVICE.result
        response.message() == "No backend service is registered for this domain. An administrator can add one in the Admin panel under Services."
        response.dataTable() == null
        1 * audit.recordChatAuditResult(41L, ChatResultCode.NO_BACKEND_SERVICE.result)
        0 * ai._
        0 * kdb._
        0 * idf._
    }

    @Unroll
    def "when the first data service of the domain #failure the next one answers and is recorded with the event"() {
        given:
        sqlServicesOfFx = [kdbService, standbyKdbService]
        def request = question("Which pairs traded in 2026?")
        ai.translatePromptToQuery(_, _, _) >> SQL
        def answer = new KdbResponse(columns: ["currency_pair"], dataTable: [[currency_pair: "EURUSD"]], executedSql: SQL)

        when:
        def response = service.processChatRequest(request)

        then:
        1 * kdb.querySql(DATA_SERVICE, SQL, "req-41") >> { throw problem }

        then:
        1 * kdb.querySql(STANDBY_DATA_SERVICE, SQL, "req-41") >> answer
        1 * audit.recordChatAuditStages({ Event audited -> audited.backendServiceName == "KDB service standby" })

        and:
        response.message() == null
        response.dataTable().totalCount() == 1

        where:
        failure                         | problem
        "is unavailable"                | new ServiceUnavailableException("HTTP 503: maintenance")
        "does not answer in time"       | new ServiceUnavailableException("no answer within 120 seconds")
        "cannot be reached"             | new WebClientRequestException(new ConnectException("Connection refused"), HttpMethod.POST, URI.create(DATA_SERVICE), HttpHeaders.EMPTY)
    }

    def "when no data service of the domain responds the answer names each of them with its reason"() {
        given:
        sqlServicesOfFx = [kdbService, standbyKdbService]
        def request = question("Which pairs traded in 2026?")
        ai.translatePromptToQuery(_, _, _) >> SQL
        kdb.querySql(DATA_SERVICE, SQL, "req-41") >> { throw new ServiceUnavailableException("no answer within 120 seconds") }
        kdb.querySql(STANDBY_DATA_SERVICE, SQL, "req-41") >> {
            throw new WebClientRequestException(new ConnectException("Connection refused"), HttpMethod.POST, URI.create(STANDBY_DATA_SERVICE), HttpHeaders.EMPTY)
        }
        def shown = "KDB service is not responding (no answer within 120 seconds). KDB service standby is not responding (Connection refused)."

        when:
        def response = service.processChatRequest(request)

        then:
        response.message() == shown
        response.sql() == SQL
        1 * audit.recordChatAuditResult(41L, shown)
        1 * audit.recordChatAuditStages({ Event audited -> audited.backendServiceName == "KDB service standby" })
    }

    def "a statement that the first data service rejects is not sent to the next one"() {
        given:
        sqlServicesOfFx = [kdbService, standbyKdbService]
        def request = question("Which pairs traded in 2026?")
        ai.translatePromptToQuery(_, _, _) >> SQL

        when:
        def response = service.processChatRequest(request)

        then:
        1 * kdb.querySql(DATA_SERVICE, SQL, "req-41") >> { throw new KdbQueryException(SQL, KDB_SQL, "type mismatch", 500) }
        0 * kdb.querySql(STANDBY_DATA_SERVICE, _, _)
        response.message() == "Error occurred during execution in KDB: type mismatch"
    }

    def "when the first IDF service of the domain does not respond the next one answers"() {
        given:
        idfServicesOfFundAccounting = [idfService, standbyIdfService]
        def request = question("What is the NAV of fund A?", FUND_ACCOUNTING)
        exampleQueries.getPromptsPerCurrentEnv() >> ["What is the NAV of fund A?": SPARQL]
        def rows = [[fund: "A", nav: "100.25"]]

        when:
        def response = service.processChatRequest(request)

        then:
        1 * idf.querySparql(idfService, SPARQL) >> { throw new ServiceUnavailableException("HTTP 502") }
        1 * idf.querySparql(standbyIdfService, SPARQL) >> rows
        1 * audit.recordChatAuditStages({ Event audited -> audited.backendServiceName == "IDF service standby" })
        response.message() == null
        response.dataTable().totalCount() == 1
    }

    def "a domain with a data service asks it and not the IDF service of the same domain"() {
        given:
        idfServicesOfFx = [idfService]
        def request = question("Which pairs traded in 2026?")
        ai.translatePromptToQuery(_, _, _) >> SQL

        when:
        service.processChatRequest(request)

        then:
        1 * kdb.querySql(DATA_SERVICE, SQL, "req-41") >> new KdbResponse()
        0 * idf._
    }
}
