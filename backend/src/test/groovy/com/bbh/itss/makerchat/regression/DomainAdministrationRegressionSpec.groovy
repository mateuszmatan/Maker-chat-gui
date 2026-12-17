package com.bbh.itss.makerchat.regression

import com.bbh.itss.makerchat.support.ApplicationSpecification
import com.bbh.itss.makerchat.support.ExternalServices
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import org.springframework.transaction.annotation.Transactional
import spock.lang.Unroll

import static com.bbh.itss.makerchat.support.ExternalServices.DATA_SERVICE_PATH
import static com.bbh.itss.makerchat.support.ExternalServices.HEALTH_PATH
import static com.bbh.itss.makerchat.support.ExternalServices.IDF_SERVICE
import static com.bbh.itss.makerchat.support.ExternalServices.KDB_SERVICE

@Transactional
class DomainAdministrationRegressionSpec extends ApplicationSpecification {

    static final String DOMAINS = '/api/admin/domains'
    static final String QUESTION = 'Show me the total FX volume by currency pair since January 2026'
    static final String DISABLED = 'This domain is disabled and takes no questions. Start a new chat in another domain.'

    def setup() {
        storeReferenceData()
        openApplication()
        signInAsAdministrator()
    }

    private Map askAsBusinessUser(Long domainId) {
        signIn(BUSINESS_USER)
        def answer = ask(QUESTION, domainId)
        signInAsAdministrator()
        answer
    }

    private List<String> domainsOfferedInTheChat() {
        signIn(BUSINESS_USER)
        def offered = openApplication().domains*.name
        signInAsAdministrator()
        offered
    }

    private Map add(String name, Boolean enabled = null) {
        def added = send(MockMvcRequestBuilders.post(DOMAINS), [name: name, enabled: enabled])
        assert added.status == 201: added.contentAsString
        json(added) as Map
    }

    private Map listed(String name) {
        getJson(DOMAINS).find { it.name == name } as Map
    }

    def "the domains are listed with their state, prompt versions, services and the time of the last prompt"() {
        given:
        def answer = askAsBusinessUser(FOREIGN_EXCHANGE)

        when:
        def domains = getJson(DOMAINS)

        then:
        answer.dataTable != null
        domains*.name == ['Foreign Exchange', 'Fund Accounting Central Pricing']
        domains*.enabled == [true, true]
        domains*.activeVersion == [1, null]
        domains*.promptVersions == [1, 0]
        domains*.prompts == [1, 0]
        domains*.backend == [KDB_SERVICE, IDF_SERVICE]
        domains*.deletable == [false, true]
        domains[0].lastPrompt != null
        domains[1].lastPrompt == null
    }

    def "an added domain is offered in the chat at once and answers questions as soon as a service is registered for it"() {
        when:
        def added = add('  Securities Lending ')
        def offered = domainsOfferedInTheChat()
        def withoutService = askAsBusinessUser(added.id as Long)
        def service = send(MockMvcRequestBuilders.post('/api/admin/backend-services'),
                [name: 'Lending data service', type: 'SQL', domainId: added.id,
                 endpointUrl: "http://${services.host}${DATA_SERVICE_PATH}".toString(), healthUrl: HEALTH_PATH, port: services.port])
        def withService = askAsBusinessUser(added.id as Long)

        then:
        added.name == 'Securities Lending'
        added.enabled
        added.deletable
        added.createdBy == ADMINISTRATOR
        added.id > FUND_ACCOUNTING

        and:
        offered == ['Foreign Exchange', 'Fund Accounting Central Pricing', 'Securities Lending']
        withoutService.message == 'No backend service is registered for this domain. An administrator can add one in the Admin panel under Services.'

        and:
        service.status == 201
        withService.dataTable.dataTableDetails.rows == ExternalServices.VOLUME_ROWS
        listed('Securities Lending').backend == 'Lending data service'
        listed('Securities Lending').prompts == 2
        !listed('Securities Lending').deletable
    }

    def "a domain added as disabled is prepared in the Admin panel before the chat offers it"() {
        when:
        def added = add('Transfer Agency', false)

        then:
        !added.enabled
        domainsOfferedInTheChat() == ['Foreign Exchange', 'Fund Accounting Central Pricing']
        getJson(DOMAINS)*.name == ['Foreign Exchange', 'Fund Accounting Central Pricing', 'Transfer Agency']
    }

    def "a disabled domain is not offered, refuses a question with a message the GPM view shows, and is offered again once enabled"() {
        when:
        def disabled = putJson("${DOMAINS}/${FOREIGN_EXCHANGE}", [name: 'Foreign Exchange', enabled: false])
        def offeredWhileDisabled = domainsOfferedInTheChat()
        def refused = askAsBusinessUser(FOREIGN_EXCHANGE)
        signInAsProductionManager()
        def failures = getJson('/api/gpm/events', [failedOnly: true]).content
        def details = getJson("/api/gpm/events/${refused.eventId}")
        signInAsAdministrator()
        def enabled = putJson("${DOMAINS}/${FOREIGN_EXCHANGE}", [name: 'Foreign Exchange', enabled: true])
        def answered = askAsBusinessUser(FOREIGN_EXCHANGE)

        then:
        !disabled.enabled
        disabled.updatedBy == ADMINISTRATOR
        disabled.promptVersions == 1
        offeredWhileDisabled == ['Fund Accounting Central Pricing']

        and:
        refused.message == DISABLED
        refused.dataTable == null
        services.aiLabCalls.size() == 1
        services.dataServiceCalls.size() == 1
        failures*.failure == [DISABLED]
        details.stages*.name == ['AIden GUI']
        details.path[2].label == 'Registers the event and finds the domain disabled'

        and:
        enabled.enabled
        domainsOfferedInTheChat() == ['Foreign Exchange', 'Fund Accounting Central Pricing']
        answered.dataTable != null
    }

    def "a renamed domain keeps its state and shows its new name in the chat and in the list of services"() {
        when:
        def renamed = putJson("${DOMAINS}/${FOREIGN_EXCHANGE}", [name: 'FX Volumes'])

        then:
        renamed.name == 'FX Volumes'
        renamed.enabled
        renamed.backend == KDB_SERVICE
        domainsOfferedInTheChat() == ['FX Volumes', 'Fund Accounting Central Pricing']
        getJson('/api/admin/backend-services').find { it.name == KDB_SERVICE }.domainName == 'FX Volumes'
    }

    def "a domain without prompts is deleted together with the services registered for it"() {
        when:
        def deleted = send(MockMvcRequestBuilders.delete("${DOMAINS}/${FUND_ACCOUNTING}"))

        then:
        deleted.status == 200
        getJson(DOMAINS)*.name == ['Foreign Exchange']
        getJson('/api/admin/backend-services')*.name == [KDB_SERVICE]
        getJson('/api/admin/services').every { it.name != IDF_SERVICE }
        domainsOfferedInTheChat() == ['Foreign Exchange']
    }

    @Unroll
    def "a domain with #stored cannot be deleted, only disabled"() {
        given:
        prepare.call(this)

        when:
        def refused = send(MockMvcRequestBuilders.delete("${DOMAINS}/${domainId}"))
        def disabled = putJson("${DOMAINS}/${domainId}", [name: name, enabled: false])

        then:
        refused.status == 409
        json(refused).detail == "Domain ${name} has prompts and cannot be deleted. Disable it instead.".toString()
        getJson(DOMAINS)*.name == ['Foreign Exchange', 'Fund Accounting Central Pricing']
        !listed(name).deletable
        !disabled.enabled

        where:
        stored               | domainId         | name                              | prepare
        'a prompt version'   | FOREIGN_EXCHANGE | 'Foreign Exchange'                | { DomainAdministrationRegressionSpec spec -> }
        'a prompt of a user' | FUND_ACCOUNTING  | 'Fund Accounting Central Pricing' | { DomainAdministrationRegressionSpec spec -> spec.askAsBusinessUser(FUND_ACCOUNTING) }
    }

    @Unroll
    def "#described is refused with #status and the reason"() {
        when:
        def refused = send(request.call(), body)

        then:
        refused.status == status
        json(refused).detail == detail
        getJson(DOMAINS)*.name == ['Foreign Exchange', 'Fund Accounting Central Pricing']

        where:
        described                               | request                                                          | body                                    | status | detail
        'a second domain with a taken name'     | { MockMvcRequestBuilders.post(DOMAINS) }                         | [name: 'foreign EXCHANGE']              | 409    | 'A domain named foreign EXCHANGE already exists.'
        'a domain without a name'               | { MockMvcRequestBuilders.post(DOMAINS) }                         | [name: ' ']                             | 400    | 'name must not be blank'
        'a name longer than 255 characters'     | { MockMvcRequestBuilders.post(DOMAINS) }                         | [name: 'D' * 256]                       | 400    | 'name size must be between 0 and 255'
        'renaming to the name of another one'   | { MockMvcRequestBuilders.put("${DOMAINS}/${FUND_ACCOUNTING}") }  | [name: 'Foreign Exchange']              | 409    | 'A domain named Foreign Exchange already exists.'
        'changing an unknown domain'            | { MockMvcRequestBuilders.put("${DOMAINS}/999") }                 | [name: 'Any']                           | 404    | 'Domain 999 not found'
    }

    def "deleting an unknown domain is answered with 404"() {
        expect:
        send(MockMvcRequestBuilders.delete("${DOMAINS}/999")).status == 404
    }

    def "a production manager and a business user cannot change the domains"() {
        when:
        signInAsProductionManager()
        def addedByProductionManager = send(MockMvcRequestBuilders.post(DOMAINS), [name: 'Transfer Agency'])
        signIn(BUSINESS_USER)
        def disabledByBusinessUser = send(MockMvcRequestBuilders.put("${DOMAINS}/${FOREIGN_EXCHANGE}"), [name: 'Foreign Exchange', enabled: false])
        def deletedByBusinessUser = send(MockMvcRequestBuilders.delete("${DOMAINS}/${FUND_ACCOUNTING}"))
        signInAsAdministrator()

        then:
        addedByProductionManager.status == 403
        disabledByBusinessUser.status == 403
        deletedByBusinessUser.status == 403
        getJson(DOMAINS)*.enabled == [true, true]
    }
}
