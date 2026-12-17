package com.bbh.itss.makerchat.service.admin

import com.bbh.itss.makerchat.dto.admin.AdminDtos.Hop
import com.bbh.itss.makerchat.dto.results.ChatResultCode
import com.bbh.itss.makerchat.entity.Event
import com.bbh.itss.makerchat.entity.chat.ChatGroup
import com.bbh.itss.makerchat.entity.service.BackendServiceType
import com.bbh.itss.makerchat.entity.user.UserProfile
import com.bbh.itss.makerchat.service.admin.EventLogService.Filter
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.persistence.EntityManager
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.ContextConfiguration
import org.springframework.web.server.ResponseStatusException
import spock.lang.Specification

import java.time.LocalDate
import java.time.LocalDateTime

@DataJpaTest
@EnableAutoConfiguration
@EntityScan(basePackages = "com.bbh.itss.makerchat.entity")
@ContextConfiguration(classes = [EventLogService, Beans])
@ActiveProfiles("test")
class EventLogServiceSpec extends Specification {

    @TestConfiguration
    static class Beans {
        @Bean
        ObjectMapper objectMapper() { new ObjectMapper() }

        @Bean
        BackendServiceRegistry backendServiceRegistry() {
            new BackendServiceRegistry(null, null, null) {
                @Override
                String labelFor(Long domainId, BackendServiceType type) {
                    domainId == 2L && type == BackendServiceType.SQL ? "KDB" : null
                }
            }
        }
    }

    @Autowired
    EventLogService service
    @Autowired
    EntityManager em

    static final List<String> THROUGH_AI_LAB_AND_KDB = ["user>browser", "browser>server", "server>server",
                                                        "server>aiProxy", "aiProxy>llm", "llm>aiProxy", "aiProxy>server", "server>server",
                                                        "server>dataService", "dataService>database", "database>dataService", "dataService>server",
                                                        "server>server", "server>browser", "browser>user"]

    LocalDateTime today = LocalDate.now().atTime(10, 0)
    Long okId
    Long failedId
    Long rejectedId
    Long oldId

    def setup() {
        def ann = em.merge(new UserProfile(userLanId: "A111", userName: "Ann", createdTimestamp: today))
        def bob = em.merge(new UserProfile(userLanId: "B222", userName: "Bob", createdTimestamp: today))
        def fx = em.merge(new ChatGroup(domainId: 2L, groupName: "fx", createdTimestamp: today))
        def fa = em.merge(new ChatGroup(domainId: 3L, groupName: "fa", createdTimestamp: today))

        okId = save(new Event(userId: ann.userId, chatGroup: fx, requestTimestamp: today,
                requestMessage: "Show me the total FX volume by month for 2025", activeConfigVersion: 4L,
                requestToLLMTimestamp: today.plusNanos(100_000_000), responseFromLLM: "SELECT a FROM t",
                responseFromLLMTimestamp: today.plusSeconds(2), sqlExecutionTimestamp: today.plusSeconds(2),
                sqlResponseTimestamp: today.plusSeconds(3), responseTimestamp: today.plusSeconds(4),
                responseMessage: '{"columns":["a","b"],"dataTable":[{"a":"1","b":"x"},{"a":"2","b":"y"}],' +
                        '"executedSql":"SELECT a FROM t","executedKdbSql":"select a from t","durationMs":640,"traceId":"req-1"}'))
        failedId = save(new Event(userId: bob.userId, chatGroup: fx, requestTimestamp: today.minusDays(1),
                requestMessage: "Top clients yesterday", responseFromLLM: "SELECT x FROM y",
                responseTimestamp: today.minusDays(1).plusSeconds(10), responseMessage: "kdb error: type"))
        rejectedId = save(new Event(userId: bob.userId, chatGroup: fa, requestTimestamp: today.minusDays(1).plusHours(1),
                requestMessage: "Price of an unknown fund", responseTimestamp: today.minusDays(1).plusHours(1).plusSeconds(1),
                responseMessage: ChatResultCode.UNKNOWN.result))
        oldId = save(new Event(userId: ann.userId, chatGroup: fa, requestTimestamp: today.minusDays(60),
                requestMessage: "Old question", responseFromLLM: "SELECT ?c", finalSparql: "SELECT ?c",
                responseFromLLMTimestamp: today.minusDays(60).plusNanos(50_000_000),
                responseTimestamp: today.minusDays(60).plusSeconds(1), responseMessage: '[{"c":"1"}]'))
        em.flush()
        em.clear()
    }

    private Long save(Event event) {
        event.sessionId = "s"
        event.requestId = UUID.randomUUID().toString()
        em.merge(event).eventId
    }

    def "search - default range is the last 30 days, newest first, with the first 30 characters of the prompt"() {
        when:
        def page = service.search(new Filter(null, null, null, null, false), 0, 25, "requestTimestamp", true)

        then:
        page.totalElements() == 3
        page.content()*.eventId() == [okId, rejectedId, failedId]
        page.content()[0].lanId() == "A111"
        page.content()[0].promptStart() == "Show me the total FX volume by"
        page.content()[0].durationMs() == 4000
        page.content()*.failed() == [false, true, true]
    }

    def "search - filters by LAN id, prompt text, failures and date range, sorts and pages"() {
        expect:
        service.search(new Filter("b22", null, null, null, false), 0, 25, "eventId", false).content()*.eventId() == [failedId, rejectedId]
        service.search(new Filter(null, "CLIENTS", null, null, false), 0, 25, null, true).content()*.eventId() == [failedId]
        service.search(new Filter(null, null, null, null, true), 0, 25, "lanId", true).totalElements() == 2
        service.search(new Filter(null, null, LocalDate.now().minusDays(90), LocalDate.now().minusDays(40), false), 0, 25, "promptStart", true)
                .content()*.promptStart() == ["Old question"]
        service.search(new Filter(null, null, null, null, false), 1, 2, "requestTimestamp", true).content()*.eventId() == [failedId]
        service.search(new Filter(null, null, null, null, false), 0, 25, "domainId", false).content().size() == 3
    }

    def "metrics - prompts and failures per day, user and domain with p95"() {
        when:
        def m = service.metrics(null, null)

        then:
        m.total().prompts() == 3
        m.total().failures() == 2
        m.total().failurePct() == 66.7d
        m.total().p95Ms() == 10000
        m.perDay()*.prompts() == [2, 1]
        m.perUser()*.key() == ["A111", "B222"]
        m.perUser()*.failurePct() == [0.0d, 100.0d]
        m.perDomain()*.key() == ["2", "3"]
        m.p95AiMs() == 1900
        m.p95BackendMs() == 1000
    }

    def "metrics - an empty range gives zeros"() {
        when:
        def m = service.metrics(LocalDate.now().minusYears(5), LocalDate.now().minusYears(4))

        then:
        m.total().prompts() == 0
        m.total().failurePct() == 0.0d
        m.total().p95Ms() == 0
        m.perDay().isEmpty()
    }

    def "details - a successful event has three green stages with metadata, SQL and the data table"() {
        when:
        def d = service.details(okId)

        then:
        !d.event().failed()
        d.stages()*.name() == ["AIden GUI", "AI Lab", "KDB"]
        d.stages()*.status()*.name() == ["SUCCESS", "SUCCESS", "SUCCESS"]
        d.stages()*.durationMs() == [1100, 1900, 1000]
        d.stages()*.durationMs().sum() == d.event().durationMs()
        d.stages()*.startedAt() == [today, today.plusNanos(100_000_000), today.plusSeconds(2)]
        d.stages()[0].details().prompt == "Show me the total FX volume by month for 2025"
        d.stages()[0].details().metadata.lanId == "A111"
        d.stages()[0].details().metadata.promptVersion == 4L
        d.stages()[1].details().sql == "SELECT a FROM t"
        d.stages()[2].details().columns == ["a", "b"]
        d.stages()[2].details().rows == [["1", "x"], ["2", "y"]]
        d.stages()[2].details().totalRows == 2
        d.stages()[2].details().executedKdbSql == "select a from t"
        d.stages()[2].details().serviceDurationMs == 640
        d.stages()[2].details().traceId == "req-1"
    }

    def "details - the path of a successful request runs from the user through AI Lab and the data service and back"() {
        when:
        def d = service.details(okId)

        then:
        d.participants()*.key() == ["user", "browser", "server", "aiProxy", "llm", "dataService", "database"]
        d.participants()*.name() == ["Business user", "AIden GUI", "AIden GUI", "AI Lab Proxy", "LLM", "KDB", "KDB"]
        d.participants()*.role() == [null, "browser", "server", null, null, "data service", "database"]
        d.path()*.step() == (1..15).toList()
        route(d.path()) == THROUGH_AI_LAB_AND_KDB
        d.path()*.stage() == ["gui"] * 3 + ["ai"] * 4 + ["backend"] * 5 + ["gui"] * 3
        d.path()*.status()*.name().unique() == ["SUCCESS"]
        d.path()[3].label() == "Sends the question and system prompt version 4"
        d.path()[11].details().columns == ["a", "b"]
    }

    def "details - the path times every measured span, and the measured spans add up to the total time"() {
        when:
        def d = service.details(okId)

        then:
        d.path()*.durationMs() == [null, null, 100, null, null, null, 1900, 0, null, null, 640, 1000, 1000, null, null]
        d.path()*.timedFromStep() == [null, null, 3, null, null, null, 4, 8, null, null, 10, 9, 13, null, null]
        d.path()*.reported() == [false] * 10 + [true] + [false] * 4
        d.path().findAll { !it.reported() }*.durationMs().findAll { it != null }.sum() == d.event().durationMs()
        d.path()[2].at() == today
        d.path()[6].at() == today.plusSeconds(2)
        d.path()[11].details().connectionMs == 360
        d.path()[0].note().startsWith("Not measured.")
        d.path()[4].note().startsWith("Not visible from the GUI server.")
        d.path()[10].note().startsWith("Reported by the data service.")
        d.path()[12].note() == null
    }

    def "details - a data service failure is shown on the last stage with its error"() {
        when:
        def d = service.details(failedId)

        then:
        d.event().failed()
        d.stages()*.status()*.name() == ["SUCCESS", "SUCCESS", "FAILED"]
        d.stages()[2].error() == "kdb error: type"
        d.stages()[2].details().sql == "SELECT x FROM y"
        d.stages()[2].durationMs() == null
        d.path()*.status()*.name() == ["SUCCESS"] * 9 + ["UNKNOWN", "UNKNOWN", "FAILED"] + ["SUCCESS"] * 3
        d.path()[11].error() == "kdb error: type"
        d.path()[9].note().startsWith("Not visible from the GUI server.")
        d.path()[14].label() == "Shows the message"
        d.path()[14].details().answer == "kdb error: type"
    }

    def "details - a failed stage without a recorded end is timed up to the final response"() {
        given:
        def dataFailureId = saveFxEvent(requestToLLMTimestamp: today.plusSeconds(1),
                responseFromLLM: "SELECT x FROM y", responseFromLLMTimestamp: today.plusSeconds(2),
                sqlExecutionTimestamp: today.plusSeconds(2), responseTimestamp: today.plusSeconds(7),
                responseMessage: "kdb error: type")
        def aiFailureId = saveFxEvent(requestToLLMTimestamp: today.plusSeconds(1),
                responseTimestamp: today.plusSeconds(4), responseMessage: "AI Lab is unavailable")

        expect:
        service.details(dataFailureId).stages()*.durationMs() == [1000, 1000, 5000]
        service.details(aiFailureId).stages()*.status()*.name() == ["SUCCESS", "FAILED", "SKIPPED"]
        service.details(aiFailureId).stages()*.durationMs() == [1000, 3000, null]
        service.details(aiFailureId).path()*.status()*.name() ==
                ["SUCCESS"] * 4 + ["UNKNOWN", "UNKNOWN", "FAILED"] + ["SKIPPED"] * 5 + ["SUCCESS"] * 3
        service.details(aiFailureId).path()[12].note().startsWith("Not measured separately.")
    }

    def "details - an LLM rejection stops the pipeline at AI Lab"() {
        given:
        def id = saveFxEvent(requestToLLMTimestamp: today.plusSeconds(1), responseFromLLM: "REJECT_AT_LLM_NO_DATA_MUTATION",
                responseFromLLMTimestamp: today.plusSeconds(2), responseTimestamp: today.plusSeconds(3), responseMessage: "Not allowed")

        when:
        def d = service.details(id)

        then:
        d.stages()*.status()*.name() == ["SUCCESS", "REJECTED", "SKIPPED"]
        d.stages()*.durationMs() == [2000, 1000, null]
        d.stages()[1].error() == "Not allowed"
        d.stages()[1].details().answer == "REJECT_AT_LLM_NO_DATA_MUTATION"
        d.stages()[1].details().sql == null
        d.stages()[2].details().isEmpty()
        d.path()*.status()*.name() == ["SUCCESS"] * 5 + ["REJECTED", "REJECTED"] + ["SKIPPED"] * 5 + ["SUCCESS"] * 3
        d.path().findAll { it.status().name() == "SKIPPED" }.every { it.at() == null && it.note() == null && it.details().isEmpty() }
    }

    def "details - SQL that fails the check before execution never reaches the data service"() {
        given:
        def id = saveFxEvent(requestToLLMTimestamp: today.plusSeconds(1), responseFromLLM: "SELECT x FROM y",
                responseFromLLMTimestamp: today.plusSeconds(2), responseTimestamp: today.plusSeconds(2).plusNanos(500_000_000),
                responseMessage: "The generated SQL was not sent to KDB. It has no date range.")

        when:
        def d = service.details(id)

        then:
        d.stages()*.status()*.name() == ["SUCCESS", "SUCCESS", "FAILED"]
        d.stages()[2].error() == "The generated SQL was not sent to KDB. It has no date range."
        d.path()*.status()*.name() == ["SUCCESS"] * 7 + ["FAILED"] + ["SKIPPED"] * 4 + ["SUCCESS"] * 3
        d.path()[7].durationMs() == 500
        d.path()[7].timedFromStep() == 8
    }

    def "details - a request that fails before AI Lab is called stops in the GUI server"() {
        given:
        def id = saveFxEvent(responseTimestamp: today.plusNanos(300_000_000), responseMessage: "Something went wrong")
        def unanswered = saveFxEvent(requestToLLMTimestamp: today.plusSeconds(1))

        expect:
        service.details(id).stages()*.status()*.name() == ["FAILED", "SKIPPED", "SKIPPED"]
        service.details(id).stages()[0].error() == "Something went wrong"
        service.details(id).stages()[0].durationMs() == 300
        service.details(id).path()[2].error() == "Something went wrong"
        service.details(unanswered).path()[6].note() == "No answer has been recorded for this request."
        service.details(unanswered).path()[12..14]*.status()*.name() == ["UNKNOWN"] * 3
    }

    def "details - a domain without a data service is answered through IDF or by the GUI server alone"() {
        when:
        def served = service.details(oldId)
        def unknown = service.details(rejectedId)

        then:
        served.stages()*.name() == ["AIden GUI", "IDF"]
        served.stages()*.status()*.name() == ["SUCCESS", "SUCCESS"]
        served.stages()*.durationMs() == [50, 950]
        served.stages()[1].details().columns == ["c"]
        served.stages()[1].details().sql == "SELECT ?c"
        served.participants()*.key() == ["user", "browser", "server", "idf"]
        route(served.path()) == ["user>browser", "browser>server", "server>server", "server>idf", "idf>server",
                                 "server>server", "server>browser", "browser>user"]

        and:
        unknown.stages()*.name() == ["AIden GUI"]
        unknown.stages()*.status()*.name() == ["REJECTED"]
        unknown.stages()[0].error() == ChatResultCode.UNKNOWN.result
        unknown.participants()*.key() == ["user", "browser", "server"]
        unknown.path()*.status()*.name() == ["SUCCESS", "SUCCESS", "REJECTED", "SUCCESS", "SUCCESS", "SUCCESS"]
    }

    def "details - the service that answered the event is named in the stages and the path instead of the services of the domain"() {
        given:
        def standbyId = saveFxEvent(requestToLLMTimestamp: today.plusSeconds(1), responseFromLLM: "SELECT x FROM y",
                responseFromLLMTimestamp: today.plusSeconds(2), sqlExecutionTimestamp: today.plusSeconds(2), responseTimestamp: today.plusSeconds(7),
                responseMessage: "KDB service is not responding (Connection refused). KDB service standby is not responding (Connection refused).",
                backendServiceName: "KDB service standby")
        def idfId = save(new Event(userId: em.merge(new UserProfile(userLanId: "C333", userName: "Cid", createdTimestamp: today)).userId,
                chatGroup: em.merge(new ChatGroup(domainId: 3L, groupName: "prices", createdTimestamp: today)), requestTimestamp: today,
                requestMessage: "Fund prices", responseFromLLM: "SELECT ?c", finalSparql: "SELECT ?c",
                responseFromLLMTimestamp: today.plusNanos(50_000_000), responseTimestamp: today.plusSeconds(1),
                responseMessage: '[{"c":"1"}]', backendServiceName: "IDF service standby"))

        when:
        def standby = service.details(standbyId)
        def idf = service.details(idfId)

        then:
        standby.stages()*.name() == ["AIden GUI", "AI Lab", "KDB service standby"]
        standby.participants().find { it.key() == "dataService" }.name() == "KDB service standby"
        standby.stages()[2].error().startsWith("KDB service is not responding")

        and:
        idf.stages()*.name() == ["AIden GUI", "IDF service standby"]
        idf.participants().find { it.key() == "idf" }.name() == "IDF service standby"
    }

    def "details - a question in a domain without a registered service fails at the lookup of a backend service"() {
        given:
        def id = save(new Event(userId: em.merge(new UserProfile(userLanId: "C444", userName: "Dee", createdTimestamp: today)).userId,
                chatGroup: em.merge(new ChatGroup(domainId: 7L, groupName: "new domain", createdTimestamp: today)), requestTimestamp: today,
                requestMessage: "Any question", responseTimestamp: today.plusNanos(5_000_000),
                responseMessage: ChatResultCode.NO_BACKEND_SERVICE.result))

        when:
        def details = service.details(id)

        then:
        details.stages()*.name() == ["AIden GUI"]
        details.stages()*.status()*.name() == ["FAILED"]
        details.stages()[0].error() == ChatResultCode.NO_BACKEND_SERVICE.result
        details.path()[2].label() == "Registers the event and looks for a backend service of the domain"
        details.path()[2].status().name() == "FAILED"
    }

    def "details - a question in a disabled domain stops when the event is registered, even when the domain has a data service"() {
        given:
        def id = save(new Event(userId: em.merge(new UserProfile(userLanId: "C555", userName: "Eve", createdTimestamp: today)).userId,
                chatGroup: em.merge(new ChatGroup(domainId: 2L, groupName: "disabled domain", createdTimestamp: today)), requestTimestamp: today,
                requestMessage: "Any question", responseTimestamp: today.plusNanos(5_000_000),
                responseMessage: ChatResultCode.DOMAIN_DISABLED.result))

        when:
        def details = service.details(id)

        then:
        details.stages()*.name() == ["AIden GUI"]
        details.stages()*.status()*.name() == ["FAILED"]
        details.stages()[0].error() == "This domain is disabled and takes no questions. Start a new chat in another domain."
        details.path()[2].label() == "Registers the event and finds the domain disabled"
        details.path()[2].status().name() == "FAILED"
    }

    def "details - a response that is not valid JSON is kept as raw text and an unknown event is 404"() {
        given:
        def id = saveFxEvent(responseFromLLM: "SELECT x FROM y", responseTimestamp: today.plusSeconds(1), responseMessage: "{broken")

        expect:
        service.details(id).stages()[2].details().raw == "{broken"

        when:
        service.details(-1L)

        then:
        thrown(ResponseStatusException)
    }

    private Long saveFxEvent(Map timings) {
        def fx = em.createQuery("select g from ChatGroup g where g.groupName = 'fx'", ChatGroup).singleResult
        def bob = em.createQuery("select u from UserProfile u where u.userLanId = 'B222'", UserProfile).singleResult
        def id = save(new Event([userId: bob.userId, chatGroup: fx, requestTimestamp: today, requestMessage: "Volume by desk"] + timings))
        em.flush()
        em.clear()
        id
    }

    private static List<String> route(List<Hop> path) {
        path.collect { "${it.from()}>${it.to()}".toString() }
    }

    def "p95 - nearest rank over the measured values"() {
        expect:
        EventLogService.p95((1L..100L).toList(), { it }) == 95
        EventLogService.p95([5L, null], { it }) == 5
        EventLogService.p95([], { it }) == 0
    }
}
