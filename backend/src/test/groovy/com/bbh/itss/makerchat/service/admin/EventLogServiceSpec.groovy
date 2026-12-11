package com.bbh.itss.makerchat.service.admin

import com.bbh.itss.makerchat.config.BackendProperties
import com.bbh.itss.makerchat.entity.Event
import com.bbh.itss.makerchat.entity.chat.ChatGroup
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
        BackendProperties backendProperties() {
            new BackendProperties(backends: [kdb: new BackendProperties.Backend(label: "KDB", domains: [2L])])
        }
    }

    @Autowired
    EventLogService service
    @Autowired
    EntityManager em

    LocalDateTime today = LocalDate.now().atTime(10, 0)
    Long okId
    Long failedId
    Long rejectedId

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
                requestMessage: "Delete all trades", responseFromLLM: "REJECT_AT_LLM_NO_DATA_MUTATION",
                responseTimestamp: today.minusDays(1).plusHours(1).plusSeconds(1), responseMessage: "Not allowed"))
        save(new Event(userId: ann.userId, chatGroup: fa, requestTimestamp: today.minusDays(60),
                requestMessage: "Old question", responseMessage: '[{"c":"1"}]', responseFromLLM: "SELECT c"))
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
        m.recentFailures()*.eventId() == [rejectedId, failedId]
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
        d.stages()*.status() == ["SUCCESS", "SUCCESS", "SUCCESS"]
        d.stages()*.durationMs() == [100, 1900, 1000]
        d.stages()[0].details().prompt == "Show me the total FX volume by month for 2025"
        d.stages()[0].details().metadata.lanId == "A111"
        d.stages()[0].details().metadata.promptVersion == 4L
        d.stages()[1].details().sql == "SELECT a FROM t"
        d.stages()[2].details().columns == ["a", "b"]
        d.stages()[2].details().rows == [["1", "x"], ["2", "y"]]
        d.stages()[2].details().totalRows == 2
        d.stages()[2].details().executedKdbSql == "select a from t"
        d.stages()[2].details().serviceDurationMs == "640"
        d.stages()[2].details().traceId == "req-1"
    }

    def "details - a data service failure is shown on the last stage with its error"() {
        when:
        def d = service.details(failedId)

        then:
        d.event().failed()
        d.stages()*.status() == ["SUCCESS", "SUCCESS", "FAILED"]
        d.stages()[2].error() == "kdb error: type"
        d.stages()[2].details().sql == "SELECT x FROM y"
        d.stages()[2].durationMs() == null
    }

    def "details - a failed stage without a recorded end is timed up to the final response"() {
        given:
        def fx = em.createQuery("select g from ChatGroup g where g.groupName = 'fx'", ChatGroup).singleResult
        def bob = em.createQuery("select u from UserProfile u where u.userLanId = 'B222'", UserProfile).singleResult
        def dataFailureId = save(new Event(userId: bob.userId, chatGroup: fx, requestTimestamp: today,
                requestMessage: "Volume by desk", requestToLLMTimestamp: today.plusSeconds(1),
                responseFromLLM: "SELECT x FROM y", responseFromLLMTimestamp: today.plusSeconds(2),
                sqlExecutionTimestamp: today.plusSeconds(2), responseTimestamp: today.plusSeconds(7),
                responseMessage: "kdb error: type"))
        def aiFailureId = save(new Event(userId: bob.userId, chatGroup: fx, requestTimestamp: today,
                requestMessage: "Volume by month", requestToLLMTimestamp: today.plusSeconds(1),
                responseTimestamp: today.plusSeconds(4), responseMessage: "AI Lab is unavailable"))
        em.flush()
        em.clear()

        expect:
        service.details(dataFailureId).stages()*.durationMs() == [1000, 1000, 5000]
        service.details(aiFailureId).stages()*.status() == ["SUCCESS", "FAILED", "SKIPPED"]
        service.details(aiFailureId).stages()*.durationMs() == [1000, 3000, null]
    }

    def "details - an LLM rejection stops the pipeline at AI Lab"() {
        when:
        def d = service.details(rejectedId)

        then:
        d.stages()*.status() == ["SUCCESS", "REJECTED", "SKIPPED"]
        d.stages()[1].error() == "Not allowed"
        d.stages()[2].name() == "Data service"
        d.stages()[2].details().isEmpty()
    }

    def "details - a plain list of rows is shown as a table and an unknown event is 404"() {
        given:
        def oldId = service.search(new Filter(null, "old", LocalDate.now().minusDays(90), null, false), 0, 1, null, true).content()[0].eventId()

        expect:
        service.details(oldId).stages()[2].details().columns == ["c"]

        when:
        service.details(-1L)

        then:
        thrown(ResponseStatusException)
    }

    def "p95 - nearest rank over the measured values"() {
        expect:
        EventLogService.p95((1L..100L).toList(), { it }) == 95
        EventLogService.p95([5L, null], { it }) == 5
        EventLogService.p95([], { it }) == 0
    }
}
