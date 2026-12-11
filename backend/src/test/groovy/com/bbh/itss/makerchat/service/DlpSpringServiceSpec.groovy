package com.bbh.itss.makerchat.service

import com.bbh.itss.makerchat.service.api.idf.IDFSensitiveDataService
import spock.lang.Specification

class DlpSpringServiceSpec extends Specification {

    def sqlProxyServiceMock = Mock(IDFSensitiveDataService)

    DlpSpringService dlpSpringService = new DlpSpringService(sqlProxyServiceMock)

    def "refreshSensitiveData - should return a correct collection of secured data"() {
        when:
        def result = dlpSpringService.refreshSensitiveData()

        then:
        1 * sqlProxyServiceMock.querySecureDataWithRetry() >> new HashSet<>()
        result.contains("bloomberg evaluations")
    }

    def "refreshSensitiveData - should return a correct collection of secured data"() {
        when:
        def result = dlpSpringService.runOnStartup()

        then:
        1 * sqlProxyServiceMock.querySecureDataWithRetry() >> new HashSet<>()
        result.contains("bloomberg evaluations")
    }

}
