package com.bbh.itss.makerchat.service.api.ai_lab

import com.bbh.itss.makerchat.entity.config.Config
import com.bbh.itss.makerchat.entity.user.domain.DomainRegistry
import com.bbh.itss.makerchat.repository.ConfigRepository
import com.bbh.itss.makerchat.repository.DomainRegistryRepository
import com.bbh.itss.makerchat.service.exception.NoConfigFoundException
import spock.lang.Specification
import spock.lang.TempDir
import spock.util.environment.RestoreSystemProperties

import java.nio.file.Files
import java.nio.file.Path

class AIDomainFileServiceSpec extends Specification {

    static final Long FUND_ACCOUNTING = 3L

    @TempDir
    Path workingDirectory

    def configs = Mock(ConfigRepository)
    def domains = Mock(DomainRegistryRepository)
    def service = new AIDomainFileService(configs, domains)

    def setup() {
        service.fundAccountingDomainId = FUND_ACCOUNTING
        service.aiOntologyFilename = "ontology-terms.json"
        service.fallbackDir = workingDirectory.resolve("fallback").toString()
        domains.findByDomainId(FUND_ACCOUNTING) >> new DomainRegistry(domainId: FUND_ACCOUNTING, activeConfigVersion: 7L)
    }

    def "the term file of the active configuration version is returned"() {
        given:
        configs.findByDomainIdAndConfigVersion(FUND_ACCOUNTING, 7L) >> Optional.of(new Config(jsonTermFile: '{"terms":[]}'))

        expect:
        service.getActiveConfigVersionFromDomainId(FUND_ACCOUNTING) == 7L
        service.getAiGuideFilename() == '{"terms":[]}'
    }

    def "a domain without a configuration for its active version is reported"() {
        given:
        configs.findByDomainIdAndConfigVersion(FUND_ACCOUNTING, 7L) >> Optional.empty()

        when:
        service.getAiGuideFilename()

        then:
        thrown(NoConfigFoundException)
    }

    @RestoreSystemProperties
    def "the term file is written to the working directory"() {
        given:
        System.setProperty("user.dir", workingDirectory.toString())
        configs.findByDomainIdAndConfigVersion(FUND_ACCOUNTING, 7L) >> Optional.of(new Config(jsonTermFile: '{"terms":["NAV"]}'))

        when:
        service.preloadAiGuideFile()

        then:
        Files.readString(workingDirectory.resolve("ontology-terms.json")) == '{"terms":["NAV"]}'
    }

    @RestoreSystemProperties
    def "nothing is written when the configuration has no term file or cannot be read"() {
        given:
        System.setProperty("user.dir", workingDirectory.toString())
        configs.findByDomainIdAndConfigVersion(FUND_ACCOUNTING, 7L) >>> [Optional.of(new Config()), Optional.empty()]

        when:
        service.preloadAiGuideFile()
        service.preloadAiGuideFile()

        then:
        noExceptionThrown()
        Files.list(workingDirectory).withCloseable { it.count() } == 0
    }
}
