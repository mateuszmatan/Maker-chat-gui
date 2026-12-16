package com.bbh.itss.makerchat.regression

import com.bbh.itss.makerchat.support.ApplicationSpecification
import com.bbh.itss.makerchat.support.ExternalServices
import com.bbh.itss.makerchat.utils.PromptMock
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import org.springframework.transaction.annotation.Transactional
import spock.lang.Unroll

import static com.bbh.itss.makerchat.support.ExternalServices.CLOSED_WITHOUT_ANSWER
import static com.bbh.itss.makerchat.support.ExternalServices.DATA_SERVICE_PATH
import static com.bbh.itss.makerchat.support.ExternalServices.HEALTH_PATH
import static com.bbh.itss.makerchat.support.ExternalServices.IDF_SERVICE
import static com.bbh.itss.makerchat.support.ExternalServices.KDB_SERVICE
import static com.bbh.itss.makerchat.support.ExternalServices.SPARQL_PATH
import static com.bbh.itss.makerchat.support.ExternalServices.STANDBY_DATA_SERVICE_PATH
import static com.bbh.itss.makerchat.support.ExternalServices.STANDBY_KDB_SERVICE

@Transactional
class BackendServiceRegistryRegressionSpec extends ApplicationSpecification {

    static final String SERVICES = '/api/admin/backend-services'
    static final String QUESTION = 'Show me the total FX volume by currency pair since January 2026'

    @Autowired
    PromptMock preparedQueries

    def setup() {
        storeReferenceData()
        openApplication()
        signInAsAdministrator()
    }

    private Map askAsBusinessUser(String question, Long domainId = FOREIGN_EXCHANGE) {
        signIn(BUSINESS_USER)
        def answer = ask(question, domainId)
        signInAsAdministrator()
        answer
    }

    private Map add(Map service) {
        def added = send(MockMvcRequestBuilders.post(SERVICES), service)
        assert added.status == 201: added.contentAsString
        json(added) as Map
    }

    private Map standby(Map changes = [:]) {
        [name: STANDBY_KDB_SERVICE, type: 'SQL', domainId: FOREIGN_EXCHANGE,
         endpointUrl: "http://${services.host}${STANDBY_DATA_SERVICE_PATH}".toString(),
         healthUrl: HEALTH_PATH, port: services.port] + changes
    }

    private Map registered(String name) {
        getJson(SERVICES).find { it.name == name } as Map
    }

    private Map statusOf(String name) {
        getJson('/api/admin/services').find { it.name == name } as Map
    }

    def "the services registered for the application are listed with their domain and the addresses that are called"() {
        when:
        def listed = getJson(SERVICES)

        then:
        listed*.name == [KDB_SERVICE, IDF_SERVICE]
        listed*.type == ['SQL', 'IDF']
        listed*.domainId == [FOREIGN_EXCHANGE, FUND_ACCOUNTING]
        listed*.domainName == ['Foreign Exchange', 'Fund Accounting Central Pricing']
        listed*.endpoint == ["${services.baseUrl}${DATA_SERVICE_PATH}", "${services.baseUrl}${SPARQL_PATH}"]*.toString()
        listed*.health == ["${services.baseUrl}${HEALTH_PATH}"]*.toString() * 2
        listed*.port == [services.port] * 2
    }

    def "an added service is listed, checked and asked when the first service of its domain does not respond"() {
        when:
        def added = send(MockMvcRequestBuilders.post(SERVICES), standby())
        services.stopAnswering(DATA_SERVICE_PATH)
        def answer = askAsBusinessUser(QUESTION)
        signInAsProductionManager()
        def details = getJson("/api/gpm/events/${answer.eventId}")

        then:
        added.status == 201
        json(added).createdBy == ADMINISTRATOR
        json(added).endpoint == "${services.baseUrl}${STANDBY_DATA_SERVICE_PATH}".toString()

        and:
        answer.message == null
        answer.dataTable.dataTableDetails.rows == ExternalServices.VOLUME_ROWS
        services.standbyDataServiceCalls.size() == 1
        services.standbyDataServiceCalls[0].requestId != null

        and:
        details.stages*.name == ['AIden GUI', 'AI Lab', STANDBY_KDB_SERVICE]
        details.participants.find { it.key == 'dataService' }.name == STANDBY_KDB_SERVICE

        and:
        getJson('/api/gpm/services').find { it.name == STANDBY_KDB_SERVICE }.up
    }

    def "when no service of the domain responds the user and the GPM view read the reason of each one"() {
        given:
        add(standby())
        services.stopAnswering(DATA_SERVICE_PATH, STANDBY_DATA_SERVICE_PATH)
        def message = "${KDB_SERVICE} is not responding (${CLOSED_WITHOUT_ANSWER}). ${STANDBY_KDB_SERVICE} is not responding (${CLOSED_WITHOUT_ANSWER}).".toString()

        when:
        def answer = askAsBusinessUser(QUESTION)
        signInAsProductionManager()
        def failed = getJson('/api/gpm/events', [failedOnly: true]).content

        then:
        answer.message == message
        failed*.failure == [message]
    }

    def "a changed service is called at its new address and checked on its new port"() {
        given:
        def id = registered(KDB_SERVICE).id

        when:
        def changed = putJson("${SERVICES}/${id}", [name: KDB_SERVICE, type: 'SQL', domainId: FOREIGN_EXCHANGE,
                                                    endpointUrl: "http://${services.host}${STANDBY_DATA_SERVICE_PATH}".toString(),
                                                    healthUrl: HEALTH_PATH, port: services.port])
        def answer = askAsBusinessUser(QUESTION)

        then:
        changed.updatedBy == ADMINISTRATOR
        answer.dataTable != null
        services.dataServiceCalls.empty
        services.standbyDataServiceCalls.size() == 1
        statusOf(KDB_SERVICE).up
    }

    def "a removed service is no longer asked or checked and a domain without services tells the user that one can be added"() {
        given:
        def id = registered(IDF_SERVICE).id

        when:
        def removed = send(MockMvcRequestBuilders.delete("${SERVICES}/${id}"))
        def answer = askAsBusinessUser(preparedQueries.promptsPerCurrentEnv.keySet().first(), FUND_ACCOUNTING)

        then:
        removed.status == 200
        registered(IDF_SERVICE) == null
        statusOf(IDF_SERVICE) == null
        answer.message == 'No backend service is registered for this domain. An administrator can add one in the Admin panel under Services.'
        services.sparqlCalls.empty
        getJson('/api/admin/domains').find { it.id == FUND_ACCOUNTING }.backend == null
    }

    def "an event keeps the name of the service that answered it after the service is removed"() {
        given:
        def answer = askAsBusinessUser(QUESTION)

        when:
        send(MockMvcRequestBuilders.delete("${SERVICES}/${registered(KDB_SERVICE).id}"))
        def details = getJson("/api/gpm/events/${answer.eventId}")

        then:
        details.stages*.name == ['AIden GUI', 'AI Lab', KDB_SERVICE]
    }

    def "the prompts page names every service of a domain"() {
        given:
        add(standby())

        expect:
        getJson('/api/admin/domains').find { it.id == FOREIGN_EXCHANGE }.backend == "${KDB_SERVICE}, ${STANDBY_KDB_SERVICE}".toString()
    }

    @Unroll
    def "#described is refused with #status and the reason"() {
        when:
        def refused = send(MockMvcRequestBuilders.post(SERVICES), standby(changes))

        then:
        refused.status == status
        json(refused).detail == detail
        getJson(SERVICES)*.name == [KDB_SERVICE, IDF_SERVICE]

        where:
        described                         | changes                                         | status | detail
        'a name that is already taken'    | [name: 'kdb SERVICE']                           | 409    | 'A service named kdb SERVICE is already registered.'
        'a service without a name'        | [name: ' ']                                     | 400    | 'name must not be blank'
        'a service without a type'        | [type: null]                                    | 400    | 'type must not be null'
        'a port outside 1 to 65535'       | [port: 70000]                                   | 400    | 'port must be less than or equal to 65535'
        'a domain that is not registered' | [domainId: 99]                                  | 400    | 'Domain 99 is not registered.'
        'an endpoint without http'        | [endpointUrl: 'localhost/api/kdb/query']        | 400    | 'The REST endpoint address must start with http:// or https://.'
        'an endpoint on another port'     | [endpointUrl: 'http://localhost:1/api', port: 2] | 400   | 'The REST endpoint address names port 1, but the port is 2. Remove the port from the address or enter the same port.'
    }

    def "an unknown type is refused before anything is stored"() {
        when:
        def refused = send(MockMvcRequestBuilders.post(SERVICES), standby(type: 'ORACLE'))

        then:
        refused.status == 400
        getJson(SERVICES).size() == 2
    }

    def "changing or removing an unknown service is answered with 404"() {
        expect:
        send(MockMvcRequestBuilders.put("${SERVICES}/999"), standby()).status == 404
        send(MockMvcRequestBuilders.delete("${SERVICES}/999")).status == 404
    }

    def "a production manager and a business user cannot read or change the services"() {
        when:
        signInAsProductionManager()
        def readByProductionManager = send(MockMvcRequestBuilders.get(SERVICES))
        def addedByProductionManager = send(MockMvcRequestBuilders.post(SERVICES), standby())
        signIn(BUSINESS_USER)
        def readByBusinessUser = send(MockMvcRequestBuilders.get(SERVICES))
        signInAsAdministrator()

        then:
        readByProductionManager.status == 403
        addedByProductionManager.status == 403
        readByBusinessUser.status == 403
        getJson(SERVICES).size() == 2
    }
}
