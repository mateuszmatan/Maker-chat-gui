package com.bbh.itss.makerchat.regression

import com.bbh.itss.makerchat.entity.Event
import com.bbh.itss.makerchat.entity.chat.ChatGroup
import com.bbh.itss.makerchat.entity.config.Config
import com.bbh.itss.makerchat.support.ApplicationSpecification
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import org.springframework.transaction.annotation.Transactional
import spock.lang.Unroll

import java.time.LocalDate
import java.time.LocalDateTime

@Transactional
class AdministrationRegressionSpec extends ApplicationSpecification {

    static final String PROMPTS = "/api/admin/domains/${FOREIGN_EXCHANGE}/prompts"
    static final String SECOND_PROMPT = 'You generate ANSI SQL for the foreign exchange volume dataset. Always filter by a date range.'
    static final String THIRD_PROMPT = 'You generate ANSI SQL for the foreign exchange volume dataset. Never return more than 500 rows.'
    static final String QUESTION = 'Which currency pairs had the highest volume last month?'

    def setup() {
        storeReferenceData()
        openApplication()
        signInAsAdministrator()
    }

    private List<Map> activeVersions() {
        getJson(PROMPTS).findAll { it.active }
    }

    private Long activeVersionOfTheDomain() {
        getJson('/api/admin/domains').find { it.id == FOREIGN_EXCHANGE }.activeVersion
    }

    def "exactly one prompt version is active in a domain whatever is added or activated"() {
        when:
        def second = postJson(PROMPTS, [prompt: SECOND_PROMPT, activate: false])

        then:
        !second.active
        activeVersions()*.version == [1]
        activeVersionOfTheDomain() == 1

        when:
        putJson("/api/admin/prompts/${second.id}/active")

        then:
        activeVersions()*.version == [2]
        activeVersionOfTheDomain() == 2

        when:
        postJson(PROMPTS, [prompt: THIRD_PROMPT, activate: true])

        then:
        getJson(PROMPTS)*.version == [3, 2, 1]
        activeVersions()*.version == [3]
        activeVersionOfTheDomain() == 3
    }

    def "an earlier version can be made the current one again and the next question is sent with it"() {
        given:
        def first = getJson(PROMPTS).find { it.version == 1 }
        postJson(PROMPTS, [prompt: SECOND_PROMPT, activate: true])

        when:
        putJson("/api/admin/prompts/${first.id}/active")
        signIn(BUSINESS_USER)
        ask(QUESTION)

        then:
        services.aiLabCalls.last().json.params.system_prompt == FIRST_PROMPT
    }

    def "a new version continues the numbering and an edit changes the text of its version only"() {
        when:
        def second = postJson(PROMPTS, [prompt: SECOND_PROMPT, activate: false])
        def edited = putJson("/api/admin/prompts/${second.id}", [prompt: THIRD_PROMPT, activate: false])
        def versions = getJson(PROMPTS)

        then:
        second.version == 2
        second.domainId == FOREIGN_EXCHANGE
        second.createdBy == ADMINISTRATOR
        edited.id == second.id
        edited.version == 2
        edited.updatedBy == ADMINISTRATOR
        edited.updatedTimestamp == versions[0].updatedTimestamp
        versions*.prompt == [THIRD_PROMPT, FIRST_PROMPT]
        versions*.active == [false, true]
        versions*.used == [false, false]
    }

    def "a version that a request has used keeps its text and cannot be deleted, also after another version became active"() {
        given:
        def first = getJson(PROMPTS).find { it.version == 1 }
        def second = postJson(PROMPTS, [prompt: SECOND_PROMPT, activate: true])
        signIn(BUSINESS_USER)
        ask(QUESTION)
        signInAsAdministrator()
        putJson("/api/admin/prompts/${first.id}/active")

        when:
        def edit = send(MockMvcRequestBuilders.put("/api/admin/prompts/${second.id}"), [prompt: THIRD_PROMPT, activate: false])
        def deletion = delete("/api/admin/prompts/${second.id}")
        def versions = getJson(PROMPTS)

        then:
        edit.status == 409
        edit.contentType == 'application/problem+json'
        json(edit).detail == 'Prompt version 2 has been used by requests and cannot be changed. Save the text as a new version instead.'
        deletion.status == 409
        json(deletion).detail == 'Prompt version 2 has been used by requests and cannot be deleted.'
        versions*.version == [2, 1]
        versions*.used == [true, false]
        versions*.prompt == [SECOND_PROMPT, FIRST_PROMPT]
    }

    def "a request that the AI service did not answer counts as use of the version"() {
        given:
        signIn(BUSINESS_USER)
        def answer = ask('Average ticket size during the outage')
        signInAsAdministrator()
        def first = getJson(PROMPTS).find { it.version == 1 }

        when:
        def edit = send(MockMvcRequestBuilders.put("/api/admin/prompts/${first.id}"), [prompt: SECOND_PROMPT, activate: false])

        then:
        answer.message.startsWith('Error occurred while generating the SQL query: The AI service is temporarily unavailable')
        first.used
        edit.status == 409
    }

    def "the changes to a used version are saved as a new version, which can be activated at once"() {
        given:
        signIn(BUSINESS_USER)
        ask(QUESTION)
        signInAsAdministrator()

        when:
        def saved = postJson(PROMPTS, [prompt: SECOND_PROMPT, activate: true])
        def versions = getJson(PROMPTS)

        then:
        saved.version == 2
        saved.active
        !saved.used
        versions*.prompt == [SECOND_PROMPT, FIRST_PROMPT]
        versions*.active == [true, false]
        versions*.used == [false, true]
    }

    def "a new version never takes a number that requests refer to"() {
        given:
        def first = getJson(PROMPTS).find { it.version == 1 }
        def second = postJson(PROMPTS, [prompt: SECOND_PROMPT, activate: true])
        signIn(BUSINESS_USER)
        ask(QUESTION)
        signInAsAdministrator()
        putJson("/api/admin/prompts/${first.id}/active")
        entityManager.remove(entityManager.find(Config, second.id as Long))
        entityManager.flush()

        when:
        def third = postJson(PROMPTS, [prompt: THIRD_PROMPT, activate: false])

        then:
        third.version == 3
        getJson(PROMPTS)*.version == [3, 1]
    }

    def "the active version cannot be deleted and another version can"() {
        given:
        def first = getJson(PROMPTS).find { it.version == 1 }
        def second = postJson(PROMPTS, [prompt: SECOND_PROMPT, activate: false])

        when:
        def refused = delete("/api/admin/prompts/${first.id}")
        def deleted = delete("/api/admin/prompts/${second.id}")

        then:
        refused.status == 409
        json(refused).detail == 'The active prompt cannot be deleted. Activate another version first.'
        deleted.status == 200
        getJson(PROMPTS)*.version == [1]
    }

    def "LAN IDs are stored in upper case, permissions in lower case and a second user with the same LAN ID is refused"() {
        when:
        def added = postJson('/api/admin/users', [lanId: ' t500005 ', name: ' Fund analyst ', permissions: [' Read ', 'GPM', 'gpm'], disabled: false])
        def duplicate = send(MockMvcRequestBuilders.post('/api/admin/users'), [lanId: 'T500005', permissions: [], disabled: false])

        then:
        added.lanId == 'T500005'
        added.name == 'Fund analyst'
        added.permissions == ['read', 'gpm']
        !added.disabled
        duplicate.status == 409
        json(duplicate).detail == 'User T500005 already exists'
    }

    def "a user is disabled and enabled again without losing the permissions"() {
        given:
        def added = postJson('/api/admin/users', [lanId: 'T500006', permissions: ['read', 'gpm'], disabled: false])

        when:
        def disabled = putJson("/api/admin/users/${added.id}", [lanId: 'T500006', name: added.name, permissions: added.permissions, disabled: true])
        def enabled = putJson("/api/admin/users/${added.id}", [lanId: 'T500006', name: added.name, permissions: disabled.permissions, disabled: false])

        then:
        added.name == 'T500006'
        disabled.disabled
        disabled.permissions == ['read', 'gpm']
        !enabled.disabled
        enabled.permissions == ['read', 'gpm']
    }

    def "a stored permission opens the GPM view and the permission of the entitlement service opens the admin panel"() {
        given:
        postJson('/api/admin/users', [lanId: 'T500007', permissions: ['gpm'], disabled: false])

        when:
        signIn('T500007')

        then:
        getJson('/api/access') == [lanId: 'T500007', admin: false, gpm: true, disabled: false]
        send(MockMvcRequestBuilders.get('/api/gpm/events')).status == 200
        send(MockMvcRequestBuilders.get('/api/admin/users')).status == 403

        when:
        signIn('T500007', 'Admin')

        then:
        getJson('/api/access') == [lanId: 'T500007', admin: true, gpm: true, disabled: false]
        send(MockMvcRequestBuilders.get('/api/admin/users')).status == 200
    }

    def "role mappings are added, changed and removed"() {
        given:
        def target = getJson(PROMPTS)[0].id

        when:
        def added = postJson('/api/admin/roles', [role: ' P_FA_STAT_V ', configId: target])
        def changed = putJson("/api/admin/roles/${added.id}", [role: 'P_FA_CASH_V', configId: target])

        then:
        added.role == 'P_FA_STAT_V'
        changed == [id: added.id, role: 'P_FA_CASH_V', configId: target]
        getJson('/api/admin/roles')*.role == [FOREIGN_EXCHANGE_ROLE, 'P_FA_CASH_V']

        when:
        def removed = delete("/api/admin/roles/${added.id}")

        then:
        removed.status == 200
        getJson('/api/admin/roles')*.role == [FOREIGN_EXCHANGE_ROLE]
    }

    def "the event list covers the last 30 days, shows 25 events newest first and never more than 200 on a page"() {
        given:
        def chat = entityManager.merge(new ChatGroup(domainId: FOREIGN_EXCHANGE, groupName: 'volumes', createdTimestamp: LocalDateTime.now()))
        def noon = LocalDate.now().atTime(12, 0)
        (1..205).each { storeEvent(chat, noon.minusMinutes(it), "Question number $it") }
        storeEvent(chat, noon.minusDays(45), 'Question of last quarter')
        entityManager.flush()

        when:
        def firstPage = getJson('/api/gpm/events')
        def largestPage = getJson('/api/gpm/events', [size: 5000])
        def lastQuarter = getJson('/api/gpm/events', [from: LocalDate.now().minusDays(60), to: LocalDate.now().minusDays(31)])

        then:
        firstPage.totalElements == 205
        firstPage.content*.promptStart == (1..25).collect { "Question number $it".toString() }
        largestPage.content.size() == 200
        lastQuarter.content*.promptStart == ['Question of last quarter']
    }

    @Unroll
    def "the event list applies #query from the query string"() {
        given:
        def chat = entityManager.merge(new ChatGroup(domainId: FOREIGN_EXCHANGE, groupName: 'volumes', createdTimestamp: LocalDateTime.now()))
        def analyst = storeUser('T500008')
        def noon = LocalDate.now().atTime(12, 0)
        storeEvent(chat, noon.minusMinutes(3), 'Monthly FX volume trend', '{"columns":["m"],"dataTable":[]}', 900, analyst.userId)
        storeEvent(chat, noon.minusMinutes(2), 'Top five counterparties', 'Error occurred during execution in KDB', 300, analyst.userId)
        storeEvent(chat, noon.minusMinutes(1), 'Number of trades per day', '{"columns":["d"],"dataTable":[]}', 100)
        entityManager.flush()

        expect:
        getJson('/api/gpm/events', query).content*.promptStart == prompts

        where:
        query                                         || prompts
        [lanId: 't500008']                            || ['Top five counterparties', 'Monthly FX volume trend']
        [prompt: 'TRADES']                            || ['Number of trades per day']
        [failedOnly: true]                            || ['Top five counterparties']
        [sort: 'durationMs', descending: false]       || ['Number of trades per day', 'Top five counterparties', 'Monthly FX volume trend']
        [sort: 'promptStart', descending: false]      || ['Monthly FX volume trend', 'Number of trades per day', 'Top five counterparties']
        [page: 1, size: 2]                            || ['Monthly FX volume trend']
        [sort: 'unknown column']                      || ['Number of trades per day', 'Top five counterparties', 'Monthly FX volume trend']
    }

    def "the metrics cover the requested days only"() {
        given:
        def chat = entityManager.merge(new ChatGroup(domainId: FOREIGN_EXCHANGE, groupName: 'volumes', createdTimestamp: LocalDateTime.now()))
        storeEvent(chat, LocalDate.of(2026, 3, 2).atTime(9, 0), 'Number of trades in March', '{"columns":["d"],"dataTable":[]}', 400)
        storeEvent(chat, LocalDate.of(2026, 3, 3).atTime(9, 0), 'Top five counterparties', 'Error occurred during execution in KDB', 800)
        storeEvent(chat, LocalDate.of(2026, 4, 1).atTime(9, 0), 'Number of trades in April', '{"columns":["d"],"dataTable":[]}', 100)
        entityManager.flush()

        when:
        def march = getJson('/api/admin/metrics', [from: '2026-03-01', to: '2026-03-31'])
        def invalid = send(MockMvcRequestBuilders.get('/api/admin/metrics').queryParam('from', 'yesterday'))

        then:
        march.total.prompts == 2
        march.total.failures == 1
        march.total.failurePct == 50.0
        march.total.p95Ms == 800
        march.perDay*.key == ['2026-03-02', '2026-03-03']
        invalid.status == 400
        invalid.contentType == 'application/problem+json'
    }

    private void storeEvent(ChatGroup chat, LocalDateTime requested, String question,
                            String response = '{"columns":["a"],"dataTable":[]}', long millis = 1_000, Long userId = null) {
        entityManager.persist(new Event(chatGroup: chat, userId: userId, sessionId: SESSION, requestId: UUID.randomUUID().toString(),
                requestTimestamp: requested, requestMessage: question, responseMessage: response,
                responseTimestamp: requested.plusNanos(millis * 1_000_000)))
    }
}
