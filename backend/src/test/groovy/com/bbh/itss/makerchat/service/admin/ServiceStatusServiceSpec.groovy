package com.bbh.itss.makerchat.service.admin

import com.bbh.itss.makerchat.config.BackendProperties
import com.bbh.itss.makerchat.config.BackendProperties.Backend
import com.bbh.itss.makerchat.dto.admin.AdminDtos.ServiceStatus
import com.bbh.itss.makerchat.service.cron.RefreshDLPSecureDataJob
import org.springframework.beans.factory.ObjectProvider
import org.springframework.http.HttpStatus
import org.springframework.web.reactive.function.client.ClientRequest
import org.springframework.web.reactive.function.client.ClientResponse
import org.springframework.web.reactive.function.client.WebClient
import reactor.core.publisher.Mono
import spock.lang.Specification
import spock.lang.Unroll

import javax.sql.DataSource
import java.sql.Connection
import java.sql.DatabaseMetaData
import java.sql.SQLException
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.CopyOnWriteArrayList

class ServiceStatusServiceSpec extends Specification {

    static final String KDB_HEALTH = "http://kdb-service:8082/actuator/health"
    static final String IDF_HEALTH = "http://idf-service:8083/actuator/health"
    static final String AI_LAB = "https://ai-lab/workflows/run"

    Map<String, Mono<ClientResponse>> answers = [(KDB_HEALTH): answer(HttpStatus.OK), (IDF_HEALTH): answer(HttpStatus.OK),
                                                 (AI_LAB)    : answer(HttpStatus.METHOD_NOT_ALLOWED)]
    List<ClientRequest> sentToServices = new CopyOnWriteArrayList<>()
    List<ClientRequest> sentToAiLab = new CopyOnWriteArrayList<>()

    def backends = new BackendProperties(backends: [
            kdb   : new Backend(label: "KDB", url: "http://kdb-service:8082/api/kdb/query", domains: [2L]),
            oracle: new Backend(label: "Oracle", url: "http://oracle-service:8084/api/oracle/query", domains: [])])
    def connection = Mock(Connection)
    def metaData = Mock(DatabaseMetaData)
    def dataSource = Mock(DataSource)
    def dictionary = Mock(RefreshDLPSecureDataJob)
    def dictionaryJob = Mock(ObjectProvider)

    def setup() {
        dataSource.getConnection() >> connection
        connection.isValid(_) >> true
        connection.getMetaData() >> metaData
        metaData.getDatabaseProductName() >> "Oracle"
        metaData.getDatabaseMajorVersion() >> 19
        metaData.getDatabaseMinorVersion() >> 0
        dictionaryJob.getIfAvailable() >> dictionary
        dictionary.getLastRefreshed() >> LocalDateTime.of(2026, 12, 15, 9, 0)
        dictionary.getEntries() >> 3
    }

    private static Mono<ClientResponse> answer(HttpStatus status) {
        Mono.just(ClientResponse.create(status).build())
    }

    private WebClient clientRecordingIn(List<ClientRequest> sent) {
        WebClient.builder().exchangeFunction({ ClientRequest request ->
            sent << request
            answers[request.url().toString()] ?: Mono.error(new ConnectException("Connection refused"))
        }).build()
    }

    private ServiceStatusService service(Duration reuse = Duration.ZERO, Duration timeout = Duration.ofSeconds(1)) {
        def service = new ServiceStatusService(clientRecordingIn(sentToServices), clientRecordingIn(sentToAiLab), backends, dataSource,
                dictionaryJob)
        service.idfBaseUrl = "http://idf-service:8083"
        service.aiLabUrl = AI_LAB
        service.answerTimeout = timeout
        service.reuseOfACheck = reuse
        service
    }

    private static ServiceStatus named(List<ServiceStatus> status, String name) {
        status.find { it.name() == name }
    }

    def "every data service with domains, the IDF service, AI Lab, the audit database and the DLP dictionary are checked"() {
        when:
        def status = service().current()

        then:
        status*.key() == ["backend:kdb", "idf", "ai-lab", "database", "dlp-dictionary"]
        status*.name() == ["KDB service", "IDF service", "AI Lab", "Audit database", "DLP dictionary"]
        status*.address() == [KDB_HEALTH, IDF_HEALTH, AI_LAB, null, null]
        status*.up() == [true] * 5
        status*.detail() == ["HTTP 200", "HTTP 200", "HTTP 405", "Oracle 19.0", "3 entries"]
        status.take(4).every { it.lastResponse() == it.checkedAt() && it.responseMs() >= 0 }
        status.last().lastResponse() == LocalDateTime.of(2026, 12, 15, 9, 0)
        status.last().responseMs() == null

        and:
        sentToServices*.url()*.toString() as Set == [KDB_HEALTH, IDF_HEALTH] as Set
        sentToAiLab*.url()*.toString() == [AI_LAB]
        (sentToServices + sentToAiLab)*.method()*.name().unique() == ["GET"]
        1 * connection.close()
    }

    @Unroll
    def "an answer with HTTP #status.value() means that the service is #description"() {
        given:
        answers[KDB_HEALTH] = answer(status)

        when:
        def kdb = named(service().current(), "KDB service")

        then:
        kdb.up() == up
        kdb.detail() == "HTTP ${status.value()}"
        (kdb.lastResponse() != null) == up
        (kdb.responseMs() != null) == up

        where:
        status                           | up    | description
        HttpStatus.OK                    | true  | "responding"
        HttpStatus.UNAUTHORIZED          | true  | "responding"
        HttpStatus.NOT_FOUND             | true  | "responding"
        HttpStatus.INTERNAL_SERVER_ERROR | false | "not responding"
        HttpStatus.BAD_GATEWAY           | false | "not responding"
        HttpStatus.SERVICE_UNAVAILABLE   | false | "not responding"
    }

    def "a service that cannot be reached and a service that answers too late are reported with the reason"() {
        given:
        answers.remove(KDB_HEALTH)
        answers[IDF_HEALTH] = Mono.never()

        when:
        def status = service().current()

        then:
        !named(status, "KDB service").up()
        named(status, "KDB service").detail() == "Connection refused"
        !named(status, "IDF service").up()
        named(status, "IDF service").detail() == "No answer within 1 seconds"
        named(status, "AI Lab").up()
        named(status, "Audit database").up()
    }

    def "the time of the last answer is kept while a service does not respond and renewed when it responds again"() {
        given:
        def service = service()

        when:
        def responding = named(service.current(), "KDB service")
        answers.remove(KDB_HEALTH)
        def silent = named(service.current(), "KDB service")
        def stillSilent = named(service.current(), "KDB service")
        answers[KDB_HEALTH] = answer(HttpStatus.OK)
        def respondingAgain = named(service.current(), "KDB service")

        then:
        responding.up() && !silent.up() && !stillSilent.up() && respondingAgain.up()
        silent.lastResponse() == responding.lastResponse()
        stillSilent.lastResponse() == responding.lastResponse()
        stillSilent.checkedAt() >= silent.checkedAt()
        respondingAgain.lastResponse() >= stillSilent.checkedAt()
    }

    def "a service that has not answered since the start has no time of a last answer"() {
        given:
        answers.clear()

        when:
        def status = service().current()

        then:
        status.take(3)*.up() == [false] * 3
        status.take(3)*.lastResponse() == [null] * 3
    }

    def "a check is reused for the configured time, so opening the views does not multiply the requests"() {
        given:
        def service = service(Duration.ofMinutes(1))

        when:
        def first = service.current()
        def second = service.current()

        then:
        second.is(first)
        sentToServices.size() == 2
        sentToAiLab.size() == 1
    }

    def "without reuse every request checks the services again"() {
        given:
        def service = service(Duration.ZERO)

        when:
        service.current()
        service.current()

        then:
        sentToServices.size() == 4
        sentToAiLab.size() == 2
    }

    def "a data service without an address and an IDF service without an address are reported instead of asked"() {
        given:
        backends.backends.kdb.url = " "
        def service = service()
        service.idfBaseUrl = null

        when:
        def status = service.current()

        then:
        status.take(2)*.up() == [false, false]
        status.take(2)*.detail() == ["The address is not configured"] * 2
        sentToServices.empty
    }

    def "an address that cannot be read is reported with the reason"() {
        given:
        backends.backends.kdb.url = "http://kdb service/api/kdb/query"

        when:
        def kdb = named(service().current(), "KDB service")

        then:
        !kdb.up()
        kdb.detail()
    }

    @Unroll
    def "the audit database is reported as not responding when #description"() {
        given:
        def brokenSource = Mock(DataSource)
        def service = new ServiceStatusService(clientRecordingIn(sentToServices), clientRecordingIn(sentToAiLab), backends, brokenSource,
                dictionaryJob)
        service.idfBaseUrl = "http://idf-service:8083"
        service.aiLabUrl = AI_LAB
        service.reuseOfACheck = Duration.ZERO
        brokenSource.getConnection() >> { connect.call(connection) }

        when:
        def database = named(service.current(), "Audit database")

        then:
        !database.up()
        database.detail() == detail
        database.lastResponse() == null

        where:
        description                    | connect                                                                     | detail
        "no connection can be opened"  | { Connection opened -> throw new SQLException("Listener refused the connection") } | "Listener refused the connection"
        "the connection is not usable" | { Connection opened -> Stub(Connection) { isValid(_) >> false } }           | "The connection is not valid"
    }

    def "the DLP dictionary is reported as missing with the reason until it is loaded from the IDF service"() {
        given:
        def notLoaded = Mock(RefreshDLPSecureDataJob)
        notLoaded.getLastFailure() >>> [null, "Connection refused"]
        def provider = Mock(ObjectProvider) { getIfAvailable() >> notLoaded }
        def service = new ServiceStatusService(clientRecordingIn(sentToServices), clientRecordingIn(sentToAiLab), backends, dataSource, provider)
        service.idfBaseUrl = "http://idf-service:8083"
        service.aiLabUrl = AI_LAB
        service.reuseOfACheck = Duration.ZERO

        when:
        def beforeTheFirstAttempt = named(service.current(), "DLP dictionary")
        def afterAFailedAttempt = named(service.current(), "DLP dictionary")

        then:
        !beforeTheFirstAttempt.up()
        beforeTheFirstAttempt.detail() == "Not loaded from the IDF service yet"
        beforeTheFirstAttempt.lastResponse() == null
        afterAFailedAttempt.detail() == "Not loaded from the IDF service yet (Connection refused)"
    }

    def "an application without the DLP dictionary job has no row for the dictionary"() {
        given:
        def provider = Mock(ObjectProvider) { getIfAvailable() >> null }
        def service = new ServiceStatusService(clientRecordingIn(sentToServices), clientRecordingIn(sentToAiLab), backends, dataSource, provider)
        service.idfBaseUrl = "http://idf-service:8083"
        service.aiLabUrl = AI_LAB

        expect:
        service.current()*.name() == ["KDB service", "IDF service", "AI Lab", "Audit database"]
    }

    @Unroll
    def "the health address of #serviceAddress is #healthAddress"() {
        expect:
        ServiceStatusService.healthAddress(serviceAddress) == healthAddress

        where:
        serviceAddress                                 | healthAddress
        "http://kdb-service:8082/api/kdb/query"        | "http://kdb-service:8082/actuator/health"
        "http://idf-service:8083"                      | "http://idf-service:8083/actuator/health"
        "https://reader:hidden@gateway/idf/api?x=1#top" | "https://gateway/actuator/health"
        "http://kdb service/api"                       | "http://kdb service/api"
        " "                                            | null
        null                                           | null
    }
}
