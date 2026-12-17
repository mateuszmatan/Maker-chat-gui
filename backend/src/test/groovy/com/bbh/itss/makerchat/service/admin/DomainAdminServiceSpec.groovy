package com.bbh.itss.makerchat.service.admin

import com.bbh.itss.makerchat.dto.admin.AdminDtos.DomainRequest
import com.bbh.itss.makerchat.entity.service.BackendService
import com.bbh.itss.makerchat.entity.user.domain.DomainRegistry
import com.bbh.itss.makerchat.repository.BackendServiceRepository
import com.bbh.itss.makerchat.repository.ConfigRepository
import com.bbh.itss.makerchat.repository.DomainRegistryRepository
import com.bbh.itss.makerchat.repository.EventRepository
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import spock.lang.Specification
import spock.lang.Unroll

import java.time.LocalDateTime

class DomainAdminServiceSpec extends Specification {

    static final long FX = 2L
    static final long PRICING = 3L
    static final long LENDING = 4L
    static final LocalDateTime LAST_FX_PROMPT = LocalDateTime.of(2026, 12, 16, 9, 30)

    def domains = Mock(DomainRegistryRepository)
    def prompts = Mock(ConfigRepository)
    def events = Mock(EventRepository)
    def services = Mock(BackendServiceRepository)
    def access = Mock(AccessService) { currentLanId() >> "ADMIN1" }
    def service = new DomainAdminService(domains, prompts, events, services, access)

    def fx = new DomainRegistry(domainId: FX, domainDisplayName: "Foreign Exchange", activeConfigVersion: 2L, createdBy: "SYSTEM")
    def pricing = new DomainRegistry(domainId: PRICING, domainDisplayName: "Fund Accounting Central Pricing", createdBy: "SYSTEM")
    def lending = new DomainRegistry(domainId: LENDING, domainDisplayName: "Securities Lending", createdBy: "SYSTEM",
            disabledTimestamp: LocalDateTime.of(2026, 12, 1, 8, 0))
    def kdb = new BackendService(serviceId: 1L, name: "KDB service", domainId: FX)
    def standby = new BackendService(serviceId: 2L, name: "KDB service standby", domainId: FX)
    def idf = new BackendService(serviceId: 3L, name: "IDF service", domainId: PRICING)

    def setup() {
        domains.findAllByOrderByDomainIdAsc() >> [fx, pricing, lending]
        domains.findByDomainId(FX) >> fx
        domains.findByDomainId(PRICING) >> pricing
        domains.findByDomainId(LENDING) >> lending
        domains.save(_) >> { DomainRegistry domain -> domain.domainId = domain.domainId ?: 9L; domain }
        events.findDomainActivity() >> [Stub(EventRepository.DomainActivity) {
            getDomainId() >> FX
            getPrompts() >> 31L
            getLastPrompt() >> LAST_FX_PROMPT
        }]
        prompts.countVersionsPerDomain() >> [versions(FX, 2L), versions(PRICING, 1L)]
        services.findAllByOrderByDomainIdAscServiceIdAsc() >> [kdb, standby, idf]
    }

    private ConfigRepository.DomainVersions versions(long domainId, long count) {
        Stub(ConfigRepository.DomainVersions) {
            getDomainId() >> domainId
            getVersions() >> count
        }
    }

    private static HttpStatus statusOf(ResponseStatusException failure) {
        HttpStatus.valueOf(failure.statusCode.value())
    }

    def "every domain is listed with its state, its prompt versions, its services and the time of its last prompt"() {
        when:
        def listed = service.list()

        then:
        listed*.id() == [FX, PRICING, LENDING]
        listed*.name() == ["Foreign Exchange", "Fund Accounting Central Pricing", "Securities Lending"]
        listed*.enabled() == [true, true, false]
        listed*.activeVersion() == [2L, null, null]
        listed*.promptVersions() == [2L, 1L, 0L]
        listed*.prompts() == [31L, 0L, 0L]
        listed*.lastPrompt() == [LAST_FX_PROMPT, null, null]
        listed*.backend() == ["KDB service, KDB service standby", "IDF service", null]
    }

    def "a domain is free to be deleted only while it has neither prompt versions nor prompts from users"() {
        expect:
        service.list()*.deletable() == [false, false, true]
    }

    def "an added domain is enabled, keeps the trimmed name and records the administrator and the time"() {
        when:
        def added = service.add(new DomainRequest("  Transfer Agency ", null))

        then:
        1 * domains.existsByDomainDisplayNameIgnoreCase("Transfer Agency") >> false
        1 * domains.save({ DomainRegistry saved -> saved.domainDisplayName == "Transfer Agency" && saved.enabled }) >> { DomainRegistry saved ->
            saved.domainId = 9L
            saved
        }
        added.id() == 9L
        added.name() == "Transfer Agency"
        added.enabled()
        added.deletable()
        added.prompts() == 0
        added.lastPrompt() == null
        added.createdBy() == "ADMIN1"
        added.createdTimestamp() != null
    }

    def "a domain can be added disabled so that it is prepared before the chat offers it"() {
        when:
        def added = service.add(new DomainRequest("Transfer Agency", false))

        then:
        1 * domains.save({ DomainRegistry saved -> saved.disabledTimestamp != null }) >> { DomainRegistry saved -> saved }
        !added.enabled()
    }

    def "a second domain with the same name is refused, however the name is written"() {
        given:
        domains.existsByDomainDisplayNameIgnoreCase("foreign exchange") >> true

        when:
        service.add(new DomainRequest(" foreign exchange ", true))

        then:
        def refusal = thrown(ResponseStatusException)
        statusOf(refusal) == HttpStatus.CONFLICT
        refusal.reason == "A domain named foreign exchange already exists."
        0 * domains.save(_)
    }

    def "a renamed domain keeps its state and its figures and records who changed it"() {
        when:
        def renamed = service.edit(FX, new DomainRequest("FX Volumes", null))

        then:
        1 * domains.existsByDomainDisplayNameIgnoreCaseAndDomainIdNot("FX Volumes", FX) >> false
        fx.domainDisplayName == "FX Volumes"
        fx.enabled
        fx.updatedBy == "ADMIN1"
        fx.updatedTimestamp != null
        renamed.name() == "FX Volumes"
        renamed.prompts() == 31L
        renamed.backend() == "KDB service, KDB service standby"
        renamed.createdBy() == "SYSTEM"
    }

    def "a domain with prompts can be disabled and keeps everything stored for it"() {
        when:
        def disabled = service.edit(FX, new DomainRequest("Foreign Exchange", false))

        then:
        fx.disabledTimestamp != null
        !disabled.enabled()
        disabled.promptVersions() == 2L
        disabled.lastPrompt() == LAST_FX_PROMPT
        0 * services.deleteAll(_)
    }

    def "a disabled domain is enabled again"() {
        when:
        def enabled = service.edit(LENDING, new DomainRequest("Securities Lending", true))

        then:
        lending.disabledTimestamp == null
        enabled.enabled()
    }

    def "a domain cannot take the name of another domain"() {
        given:
        domains.existsByDomainDisplayNameIgnoreCaseAndDomainIdNot("Foreign Exchange", LENDING) >> true

        when:
        service.edit(LENDING, new DomainRequest("Foreign Exchange", true))

        then:
        def refusal = thrown(ResponseStatusException)
        statusOf(refusal) == HttpStatus.CONFLICT
        lending.domainDisplayName == "Securities Lending"
        !lending.enabled
        0 * domains.save(_)
    }

    def "a domain without prompts is deleted together with the services registered for it"() {
        given:
        def lendingService = new BackendService(serviceId: 7L, name: "Lending data service", domainId: LENDING)
        services.findByDomainIdOrderByServiceIdAsc(LENDING) >> [lendingService]

        when:
        service.delete(LENDING)

        then:
        1 * services.deleteAll([lendingService])
        1 * domains.delete(lending)
    }

    @Unroll
    def "a domain with #stored cannot be deleted and is offered to be disabled instead"() {
        given:
        prompts.existsByDomainId(PRICING) >> hasVersions
        events.existsByChatGroupDomainId(PRICING) >> hasPrompts

        when:
        service.delete(PRICING)

        then:
        def refusal = thrown(ResponseStatusException)
        statusOf(refusal) == HttpStatus.CONFLICT
        refusal.reason == "Domain Fund Accounting Central Pricing has prompts and cannot be deleted. Disable it instead."
        0 * domains.delete(_)
        0 * services.deleteAll(_)

        where:
        stored                 | hasVersions | hasPrompts
        "prompt versions"      | true        | false
        "prompts from users"   | false       | true
        "both kinds of prompt" | true        | true
    }

    @Unroll
    def "#action an unknown domain is answered with 404"() {
        when:
        call.call(service)

        then:
        def refusal = thrown(ResponseStatusException)
        statusOf(refusal) == HttpStatus.NOT_FOUND
        refusal.reason == "Domain 77 not found"

        where:
        action     | call
        "changing" | { DomainAdminService domains -> domains.edit(77L, new DomainRequest("Any", true)) }
        "deleting" | { DomainAdminService domains -> domains.delete(77L) }
    }
}
