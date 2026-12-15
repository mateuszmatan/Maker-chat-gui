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

    def "loadSensitiveDataOnce - should ask the IDF service once and add the entry that is always sensitive"() {
        when:
        def result = dlpSpringService.loadSensitiveDataOnce()

        then:
        1 * sqlProxyServiceMock.querySecureDataOnce() >> (["confidential source", null] as Set)
        0 * sqlProxyServiceMock.querySecureDataWithRetry()
        result == ["confidential source", "bloomberg evaluations"] as Set
    }

    def "sensitiveDataKnownWithoutIdf - should return the entry that is always sensitive without a call to the IDF service"() {
        when:
        def result = dlpSpringService.sensitiveDataKnownWithoutIdf()

        then:
        0 * sqlProxyServiceMock._
        result == ["bloomberg evaluations"] as Set
    }

}
