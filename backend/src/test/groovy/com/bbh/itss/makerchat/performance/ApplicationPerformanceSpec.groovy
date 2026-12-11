package com.bbh.itss.makerchat.performance

import com.bbh.itss.makerchat.entity.chat.ChatGroup
import com.bbh.itss.makerchat.support.ApplicationSpecification
import com.bbh.itss.makerchat.support.ExternalServices
import com.bbh.securityrequest.validatesession.UserProfile as SecurityProfile
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.annotation.DirtiesContext
import org.springframework.transaction.support.TransactionTemplate
import spock.lang.Shared

import java.sql.Timestamp
import java.time.LocalDateTime
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ApplicationPerformanceSpec extends ApplicationSpecification {

    static final int STORED_EVENTS = 20_000
    static final int STORED_USERS = 50
    static final int EVERY_NTH_EVENT_FAILED = 10
    static final int ROWS_OF_THE_LARGE_ANSWER = 5_000
    static final int CONCURRENT_USERS = 40
    static final int QUESTIONS_PER_USER = 5
    static final String QUESTION = 'Show me the total FX volume by currency pair since January 2026'

    @Autowired
    TransactionTemplate transactions
    @Autowired
    JdbcTemplate jdbc

    @Shared
    boolean auditLogStored

    ThreadLocal<SecurityProfile> signedInOnThisThread = new ThreadLocal<>()

    @Override
    protected SecurityProfile currentUser() {
        signedInOnThisThread.get() ?: signedIn
    }

    def setup() {
        if (!auditLogStored) {
            storeAuditLog()
            auditLogStored = true
        }
        openApplication()
    }

    private void storeAuditLog() {
        List<List<Long>> usersAndChats = transactions.execute {
            storeReferenceData()
            (1..STORED_USERS).collect {
                def user = storeUser("P${String.format('%06d', it)}")
                def chat = entityManager.merge(new ChatGroup(domainId: FOREIGN_EXCHANGE, userId: user.userId,
                        groupName: "Volumes of desk $it", createdTimestamp: LocalDateTime.now()))
                [user.userId, chat.groupId]
            }
        }
        def newest = LocalDateTime.now().minusMinutes(5)
        def rows = (0..<STORED_EVENTS).collect { int index ->
            def (Long userId, Long chatId) = usersAndChats[index % STORED_USERS]
            def requested = newest.minusSeconds(index * 120L)
            boolean failed = index % EVERY_NTH_EVENT_FAILED == 0
            [SESSION, "request-$index".toString(), Timestamp.valueOf(requested), userId,
             "Question number $index about the FX volume of desk ${index % STORED_USERS}".toString(),
             Timestamp.valueOf(requested.plusNanos(40_000_000)), ExternalServices.VOLUME_SQL,
             Timestamp.valueOf(requested.plusNanos(1_240_000_000)), Timestamp.valueOf(requested.plusNanos(1_250_000_000)),
             Timestamp.valueOf(requested.plusNanos(1_650_000_000)),
             failed ? 'Error occurred during execution in KDB: settlement_desks'
                     : '{"columns":["currency_pair","volume_usd"],"dataTable":[{"currency_pair":"EUR/USD","volume_usd":"1284500000"}],"durationMs":380}',
             Timestamp.valueOf(requested.plusNanos(1_700_000_000 + (index % 7) * 100_000_000L)), chatId, 1L] as Object[]
        }
        jdbc.batchUpdate('insert into FCT_EVENT_LOG (SESSION_ID, REQUEST_ID, REQUEST_TIMESTAMP, USER_ID, REQUEST_MESSAGE,' +
                ' REQUEST_TO_LLM_TIMESTAMP, RESPONSE_FROM_LLM, RESPONSE_FROM_LLM_TIMESTAMP, SQL_EXECUTION_TIMESTAMP,' +
                ' SQL_RESPONSE_TIMESTAMP, RESPONSE_MESSAGE, RESPONSE_TIMESTAMP, GROUP_ID, ACTIVE_CONFIG_VERSION)' +
                ' values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)', rows)
    }

    private static long percentile95(List<Long> millis) {
        millis.sort(false)[(int) Math.ceil(millis.size() * 0.95d) - 1]
    }

    private static long millisOf(Closure work) {
        long started = System.nanoTime()
        work()
        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
    }

    private List<Long> timed(int calls, Closure work) {
        3.times { work() }
        (1..calls).collect { millisOf(work) }
    }

    def "a page of the event list is read from an audit log of 20 000 events with a 95th percentile under 1 second"() {
        given:
        signInAsProductionManager()

        when:
        def page = getJson('/api/gpm/events')
        def durations = timed(40) { getJson('/api/gpm/events', [page: 3, size: 50]) }
        println "event list: p95=${percentile95(durations)} ms, max=${durations.max()} ms over ${durations.size()} calls"

        then:
        page.totalElements >= STORED_EVENTS - 1
        page.content.size() == 25
        page.content*.requestTimestamp == page.content*.requestTimestamp.sort(false).reverse()
        percentile95(durations) < 1_000
    }

    def "a filtered and sorted page of the event list stays under 2 seconds at the 95th percentile"() {
        given:
        signInAsProductionManager()
        def filter = [lanId: 'p0000', prompt: 'desk 10', failedOnly: true, sort: 'durationMs', descending: true, size: 100]

        when:
        def page = getJson('/api/gpm/events', filter)
        def durations = timed(20) { getJson('/api/gpm/events', filter) }
        println "filtered event list: ${page.totalElements} matches, p95=${percentile95(durations)} ms, max=${durations.max()} ms"

        then:
        page.totalElements > 0
        page.content.every { it.failed && it.lanId.startsWith('P0000') && it.promptStart.startsWith('Question number') }
        page.content*.durationMs == page.content*.durationMs.sort(false).reverse()
        percentile95(durations) < 2_000
    }

    def "the metrics of 30 days over 20 000 events are computed with a 95th percentile under 5 seconds"() {
        given:
        signInAsAdministrator()

        when:
        def metrics = getJson('/api/admin/metrics')
        def durations = timed(10) { getJson('/api/admin/metrics') }
        println "metrics: ${metrics.total.prompts} events, p95=${percentile95(durations)} ms, max=${durations.max()} ms"

        then:
        metrics.total.prompts >= STORED_EVENTS - 1
        metrics.total.failurePct == 10.0d
        metrics.perUser.size() >= STORED_USERS
        metrics.perDay.size() in 28..32
        metrics.p95AiMs == 1_200
        metrics.p95BackendMs == 400
        percentile95(durations) < 5_000
    }

    def "the prompt versions are listed with their use in an audit log of 20 000 events with a 95th percentile under 1 second"() {
        given:
        signInAsAdministrator()
        def prompts = "/api/admin/domains/${FOREIGN_EXCHANGE}/prompts"

        when:
        def versions = getJson(prompts)
        def durations = timed(40) { getJson(prompts) }
        println "prompt versions: p95=${percentile95(durations)} ms, max=${durations.max()} ms over ${durations.size()} calls"

        then:
        versions*.version == [1]
        versions*.used == [true]
        percentile95(durations) < 1_000
    }

    def "an answer of 5 000 rows is cut to the first rows for the chat and for the event details"() {
        given:
        services.everyTradeRows = ROWS_OF_THE_LARGE_ANSWER

        when:
        Map answer = null
        long asking = millisOf { answer = ask('List every trade since January 2026') }
        signInAsProductionManager()
        def details = getJson("/api/gpm/events/${answer.eventId}")
        def durations = timed(20) { getJson("/api/gpm/events/${answer.eventId}") }
        println "large answer: question answered in ${asking} ms, details p95=${percentile95(durations)} ms, max=${durations.max()} ms"

        then:
        answer.dataTable.totalCount == ROWS_OF_THE_LARGE_ANSWER
        answer.dataTable.actualCount == 50
        answer.dataTable.dataTableDetails.rows.size() == 50
        details.path[11].details.totalRows == ROWS_OF_THE_LARGE_ANSWER
        details.path[11].details.rows.size() == 50
        asking < 10_000
        percentile95(durations) < 2_000
    }

    def "200 consecutive questions pass the whole chat flow with a 95th percentile under 1 second"() {
        when:
        def durations = timed(200) { assert ask(QUESTION).message == null }
        println "chat flow: p95=${percentile95(durations)} ms, max=${durations.max()} ms over ${durations.size()} questions"

        then:
        percentile95(durations) < 1_000
    }

    def "40 users asking at the same time are all answered and every request is recorded with its timings"() {
        given:
        services.aiLabDelayMillis = 50
        services.dataServiceDelayMillis = 20
        def users = (1..CONCURRENT_USERS).collect { number ->
            Stub(SecurityProfile) {
                getWebId() >> "C${String.format('%06d', number)}"
                getName() >> "concurrent user $number"
                getProductPermissions() >> ([] as String[])
            }
        }
        def callers = Executors.newFixedThreadPool(CONCURRENT_USERS)
        def sessions = users.collect { user ->
            {
                ->
                signedInOnThisThread.set(user)
                openApplication()
                (1..QUESTIONS_PER_USER).collect {
                    Map answer = null
                    long millis = millisOf { answer = ask(QUESTION) }
                    [millis: millis, answered: answer.message == null && answer.dataTable.totalCount == 2, eventId: answer.eventId]
                }
            } as Callable<List<Map>>
        }

        when:
        List<Map> answers = []
        long total = millisOf { answers = callers.invokeAll(sessions)*.get().flatten() }
        println "concurrent chat: ${answers.size()} questions of ${CONCURRENT_USERS} users in ${total} ms, " +
                "p95=${percentile95(answers*.millis)} ms, max=${answers*.millis.max()} ms"
        def recorded = jdbc.queryForObject('select count(*) from FCT_EVENT_LOG e join DIM_USER_PROFILE u on u.USER_ID = e.USER_ID' +
                " where u.USER_LAN_ID like 'C%' and e.REQUEST_TO_LLM_TIMESTAMP is not null and e.RESPONSE_FROM_LLM_TIMESTAMP is not null" +
                ' and e.SQL_EXECUTION_TIMESTAMP is not null and e.SQL_RESPONSE_TIMESTAMP is not null' +
                " and e.RESPONSE_TIMESTAMP is not null and e.RESPONSE_MESSAGE like '{%'", Long)

        then:
        answers.size() == CONCURRENT_USERS * QUESTIONS_PER_USER
        answers.every { it.answered }
        answers*.eventId.unique().size() == answers.size()
        recorded == answers.size()
        percentile95(answers*.millis) < 5_000
        total < 30_000

        cleanup:
        callers?.shutdownNow()
    }
}
