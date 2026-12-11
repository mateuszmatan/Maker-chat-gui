package com.bbh.itss.makerchat.service.cron

import com.bbh.itss.makerchat.dlp.token.TokenizationDictionaryRegistry
import com.bbh.itss.makerchat.service.DlpSpringService
import spock.lang.Specification

class RefreshDLPSecureDataJobSpec extends Specification {

    def secureDataServiceMock = Mock(DlpSpringService)
    def tokenizationDictionaryRegistryMock = Mock(TokenizationDictionaryRegistry)

    def refreshDLPSecureDataJob = new RefreshDLPSecureDataJob(secureDataServiceMock, tokenizationDictionaryRegistryMock)

    def "should refresh sensitive data"() {
        when: "refreshSensitiveData is triggered"

        refreshDLPSecureDataJob.refreshSensitiveData()

        then: "data is refreshed"
        1 * secureDataServiceMock.refreshSensitiveData()
        1 * tokenizationDictionaryRegistryMock.refreshTargetSourceDictionary(_)
    }
}
