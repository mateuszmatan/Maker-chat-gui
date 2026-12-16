package com.bbh.itss.makerchat.service.admin

import com.bbh.itss.makerchat.dto.admin.AdminDtos.PromptRequest
import com.bbh.itss.makerchat.entity.config.Config
import com.bbh.itss.makerchat.entity.user.domain.DomainRegistry
import com.bbh.itss.makerchat.repository.ConfigRepository
import com.bbh.itss.makerchat.repository.DomainRegistryRepository
import com.bbh.itss.makerchat.repository.EventRepository
import org.springframework.web.server.ResponseStatusException
import spock.lang.Specification

class PromptAdminServiceSpec extends Specification {

    def configRepository = Mock(ConfigRepository)
    def domainRepository = Mock(DomainRegistryRepository)
    def eventRepository = Mock(EventRepository)
    def accessService = Mock(AccessService) { currentLanId() >> "ADMIN1" }
    def registry = Stub(BackendServiceRegistry) {
        labelFor(2L) >> "KDB service, KDB service standby"
        labelFor(_) >> null
    }
    def service = new PromptAdminService(configRepository, domainRepository, eventRepository, registry, accessService)

    def domain = new DomainRegistry(domainId: 2L, domainDisplayName: "Foreign Exchange", activeConfigVersion: 1L)
    def v1 = new Config(listId: 10L, domainId: 2L, configVersion: 1L, systemPromptTemplate: "one", rdfFile: "rdf")
    def v2 = new Config(listId: 11L, domainId: 2L, configVersion: 2L, systemPromptTemplate: "two")
    Set<Long> versionsEventsReferTo = []

    def setup() {
        domainRepository.findByDomainId(2L) >> domain
        eventRepository.findUsedConfigVersions(2L) >> { versionsEventsReferTo }
        eventRepository.existsByChatGroupDomainIdAndActiveConfigVersion(2L, _) >> { Long domainId, Long version ->
            versionsEventsReferTo.contains(version)
        }
    }

    def "domains - lists the active version and the registered services of every domain"() {
        given:
        domainRepository.findAll() >> [domain, new DomainRegistry(domainId: 3L, domainDisplayName: "FA")]

        when:
        def result = service.domains()

        then:
        result*.name() == ["Foreign Exchange", "FA"]
        result*.activeVersion() == [1L, null]
        result*.backend() == ["KDB service, KDB service standby", null]
    }

    def "versions - marks exactly the version the domain points at as active"() {
        given:
        configRepository.findByDomainIdOrderByConfigVersionDesc(2L) >> [v2, v1]

        expect:
        service.versions(2L)*.active() == [false, true]
    }

    def "versions - marks the versions that events refer to as used"() {
        given:
        configRepository.findByDomainIdOrderByConfigVersionDesc(2L) >> [v2, v1]
        versionsEventsReferTo = [1L]

        expect:
        service.versions(2L)*.used() == [false, true]
    }

    def "versions - unknown domain is 404"() {
        when:
        service.versions(99L)

        then:
        thrown(ResponseStatusException)
    }

    def "promptText - returns the text of the requested version and nothing for a missing version or an empty text"() {
        given:
        configRepository.findByDomainIdAndConfigVersion(2L, 1L) >> Optional.of(v1)
        configRepository.findByDomainIdAndConfigVersion(2L, 2L) >> Optional.of(new Config(systemPromptTemplate: "  "))
        configRepository.findByDomainIdAndConfigVersion(2L, 9L) >> Optional.empty()

        expect:
        service.promptText(2L, 1L) == Optional.of("one")
        service.promptText(2L, 2L).isEmpty()
        service.promptText(2L, 9L).isEmpty()
        service.promptText(2L, null).isEmpty()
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
        !result.used()
        domain.activeConfigVersion == 1L
    }

    def "add - never assigns a version number that events refer to"() {
        given:
        configRepository.findByDomainIdOrderByConfigVersionDesc(2L) >> [v1]
        configRepository.save(_) >> { Config c -> c }
        versionsEventsReferTo = [1L, 3L]

        expect:
        service.add(2L, new PromptRequest("new prompt", false)).version() == 4L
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

    def "edit - changes the text of a version that no event refers to"() {
        given:
        configRepository.findById(11L) >> Optional.of(v2)

        when:
        def result = service.edit(11L, new PromptRequest("two, edited", false))

        then:
        1 * configRepository.saveAndFlush(v2)
        v2.systemPromptTemplate == "two, edited"
        v2.updatedBy == "ADMIN1"
        result.prompt() == "two, edited"
        !result.active()
        !result.used()
    }

    def "edit - a version that events refer to keeps its text"() {
        given:
        configRepository.findById(11L) >> Optional.of(v2)
        versionsEventsReferTo = [2L]

        when:
        service.edit(11L, new PromptRequest("two, edited", true))

        then:
        def refusal = thrown(ResponseStatusException)
        refusal.statusCode.value() == 409
        refusal.reason == "Prompt version 2 has been used by requests and cannot be changed. Save the text as a new version instead."
        v2.systemPromptTemplate == "two"
        v2.updatedBy == null
        0 * configRepository.saveAndFlush(_)
        0 * domainRepository.save(_)
    }

    def "activate - switches the domain to the chosen version, whether events refer to it or not"() {
        given:
        configRepository.findById(11L) >> Optional.of(v2)
        versionsEventsReferTo = eventsReferTo

        when:
        def result = service.activate(11L)

        then:
        1 * domainRepository.save({ it.activeConfigVersion == 2L })
        result.active()
        result.used() == used

        where:
        eventsReferTo || used
        []            || false
        [2L]          || true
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

    def "delete - keeps a version that events refer to, active or not"() {
        given:
        configRepository.findById(10L) >> Optional.of(v1)
        configRepository.findById(11L) >> Optional.of(v2)
        versionsEventsReferTo = [1L, 2L]

        when:
        service.delete(id)

        then:
        def refusal = thrown(ResponseStatusException)
        refusal.statusCode.value() == 409
        refusal.reason == "Prompt version ${version} has been used by requests and cannot be deleted."
        0 * configRepository.delete(_)

        where:
        id  || version
        10L || 1
        11L || 2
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
