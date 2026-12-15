package com.bbh.itss.makerchat.config

import com.bbh.itss.makerchat.service.DlpSpringService
import com.bbh.itss.makerchat.service.api.idf.IDFSensitiveDataService
import spock.lang.Specification

class DLPConfigSpec extends Specification {

    def idfService = Mock(IDFSensitiveDataService)
    def config = new DLPConfig()

    def "the dictionary and the engine are created at start without a call to the IDF service"() {
        when:
        def registry = config.tokenizationDictionaryRegistry(new DlpSpringService(idfService))
        def engine = config.dlpEngine(registry)

        then:
        registry != null
        engine != null
        0 * idfService._
    }
}
