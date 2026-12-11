package com.bbh.itss.makerchat.service.admin

import com.bbh.itss.makerchat.config.BackendProperties
import com.bbh.itss.makerchat.dto.admin.AdminDtos.PromptRequest
import com.bbh.itss.makerchat.entity.config.Config
import com.bbh.itss.makerchat.entity.user.domain.DomainRegistry
import com.bbh.itss.makerchat.repository.ConfigRepository
import com.bbh.itss.makerchat.repository.DomainRegistryRepository
import org.springframework.web.server.ResponseStatusException
import spock.lang.Specification

class PromptAdminServiceSpec extends Specification {

    def configRepository = Mock(ConfigRepository)
    def domainRepository = Mock(DomainRegistryRepository)
    def accessService = Mock(AccessService) { currentLanId() >> "ADMIN1" }
    def backends = new BackendProperties(backends: [kdb: new BackendProperties.Backend(label: "KDB", domains: [2L])])
    def service = new PromptAdminService(configRepository, domainRepository, backends, accessService)

    def domain = new DomainRegistry(domainId: 2L, domainDisplayName: "Foreign Exchange", activeConfigVersion: 1L)
    def v1 = new Config(listId: 10L, domainId: 2L, configVersion: 1L, systemPromptTemplate: "one", rdfFile: "rdf")
    def v2 = new Config(listId: 11L, domainId: 2L, configVersion: 2L, systemPromptTemplate: "two")

    def setup() {
        domainRepository.findByDomainId(2L) >> domain
    }

    def "domains - lists the active version and the data backend of every domain"() {
        given:
        domainRepository.findAll() >> [domain, new DomainRegistry(domainId: 3L, domainDisplayName: "FA")]

        when:
        def result = service.domains()

        then:
        result*.name() == ["Foreign Exchange", "FA"]
        result*.activeVersion() == [1L, null]
        result*.backend() == ["KDB", null]
    }

    def "versions - marks exactly the version the domain points at as active"() {
        given:
        configRepository.findByDomainIdOrderByConfigVersionDesc(2L) >> [v2, v1]

        expect:
        service.versions(2L)*.active() == [false, true]
    }

    def "versions - unknown domain is 404"() {
        when:
        service.versions(99L)

        then:
        thrown(ResponseStatusException)
    }

    def "activePrompt - returns the prompt of the active version only"() {
        given:
        configRepository.findByDomainIdAndConfigVersion(2L, 1L) >> Optional.of(v1)

        expect:
        service.activePrompt(2L) == Optional.of("one")
        service.activePrompt(null).isEmpty()
        service.activePrompt(99L).isEmpty()
    }

    def "add - creates the next version, carries the ontology files over and keeps the active one"() {
        given:
        configRepository.findByDomainIdOrderByConfigVersionDesc(2L) >> [v1]

        when:
        def result = service.add(2L, new PromptRequest("new prompt", false))

        then:
        1 * configRepository.save({ Config c ->
            c.configVersion == 2L && c.systemPromptTemplate == "new prompt" && c.rdfFile == "rdf" && c.createdBy == "ADMIN1"
        }) >> { Config c -> c }
        0 * domainRepository.save(_)
        result.version() == 2L
        !result.active()
        domain.activeConfigVersion == 1L
    }

    def "add - the first prompt of a domain is version 1 and can be activated at once"() {
        given:
        configRepository.findByDomainIdOrderByConfigVersionDesc(2L) >> []
        configRepository.save(_) >> { Config c -> c }

        when:
        def result = service.add(2L, new PromptRequest("first", true))

        then:
        1 * domainRepository.save({ it.activeConfigVersion == 1L && it.updatedBy == "ADMIN1" })
        result.version() == 1L
        result.active()
    }

    def "edit - changes the text of the version in place"() {
        given:
        configRepository.findById(11L) >> Optional.of(v2)

        when:
        def result = service.edit(11L, new PromptRequest("two, edited", false))

        then:
        v2.systemPromptTemplate == "two, edited"
        v2.updatedBy == "ADMIN1"
        result.prompt() == "two, edited"
        !result.active()
    }

    def "activate - switches the domain to the chosen version"() {
        given:
        configRepository.findById(11L) >> Optional.of(v2)

        when:
        def result = service.activate(11L)

        then:
        1 * domainRepository.save({ it.activeConfigVersion == 2L })
        result.active()
    }

    def "delete - removes an inactive version and refuses the active one"() {
        given:
        configRepository.findById(10L) >> Optional.of(v1)
        configRepository.findById(11L) >> Optional.of(v2)

        when:
        service.delete(11L)

        then:
        1 * configRepository.delete(v2)

        when:
        service.delete(10L)

        then:
        def e = thrown(ResponseStatusException)
        e.statusCode.value() == 409
        0 * configRepository.delete(_)
    }

    def "edit - unknown version is 404"() {
        given:
        configRepository.findById(5L) >> Optional.empty()

        when:
        service.edit(5L, new PromptRequest("x", false))

        then:
        thrown(ResponseStatusException)
    }
}
