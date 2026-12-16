package com.bbh.itss.makerchat.regression

import com.bbh.itss.makerchat.support.ApplicationSpecification
import com.bbh.itss.makerchat.support.ExternalServices
import org.springframework.test.context.ContextConfiguration
import org.springframework.transaction.annotation.Transactional
import spock.util.concurrent.PollingConditions

@Transactional
@ContextConfiguration(initializers = ExternalServices.SilentStarter, inheritInitializers = false)
class StartWithoutServicesRegressionSpec extends ApplicationSpecification {

    def soon = new PollingConditions(timeout: 10)

    def "the application starts while no service responds, serves its views and names every service that is missing"() {
        given:
        storeReferenceData()

        when:
        def user = openApplication()
        def history = getJson('/api/chat-history/all', [page: 0, size: 10])
        signInAsAdministrator()
        List<Map> status = null
        soon.eventually {
            status = getJson('/api/admin/services') as List<Map>
            assert status.last().detail == "Not loaded yet. IDF service is not responding (${ExternalServices.CLOSED_WITHOUT_ANSWER})."
        }

        then:
        user.domains*.id == [FOREIGN_EXCHANGE as int, FUND_ACCOUNTING as int]
        history.content == []
        status.findAll { !it.up }*.name == ['KDB service', 'IDF service', 'AI Lab', 'DLP dictionary']
        status.findAll { !it.up }.every { it.lastResponse == null && it.responseMs == null }
        status.find { it.name == 'Audit database' }.up
    }
}
