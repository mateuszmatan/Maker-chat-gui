package com.bbh.itss.makerchat.service.admin

import com.bbh.itss.makerchat.dto.admin.AdminDtos.BackendServiceRequest
import com.bbh.itss.makerchat.entity.service.BackendService
import com.bbh.itss.makerchat.entity.service.BackendServiceType
import com.bbh.itss.makerchat.entity.user.domain.DomainRegistry
import com.bbh.itss.makerchat.repository.BackendServiceRepository
import com.bbh.itss.makerchat.repository.DomainRegistryRepository
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import spock.lang.Specification
import spock.lang.Unroll

class BackendServiceRegistrySpec extends Specification {

    static final long FX = 2L
    static final long PRICING = 3L

    def repository = Mock(BackendServiceRepository)
    def domains = Mock(DomainRegistryRepository)
    def access = Mock(AccessService) { currentLanId() >> "ADMIN1" }
    def registry = new BackendServiceRegistry(repository, domains, access)

    def kdb = new BackendService(serviceId: 1L, name: "KDB service", type: BackendServiceType.SQL, domainId: FX,
            endpointUrl: "http://kdb-service/api/kdb/query", healthUrl: "/actuator/health", port: 8082, createdBy: "SYSTEM")
    def standby = new BackendService(serviceId: 2L, name: "KDB service standby", type: BackendServiceType.SQL, domainId: FX,
            endpointUrl: "http://kdb-standby/api/kdb/query", healthUrl: "/actuator/health", port: 8082, createdBy: "SYSTEM")

    def setup() {
        domains.existsById(FX) >> true
        domains.existsById(PRICING) >> true
        domains.findAll() >> [new DomainRegistry(domainId: FX, domainDisplayName: "Foreign Exchange"),
                              new DomainRegistry(domainId: PRICING, domainDisplayName: "Fund Accounting Central Pricing")]
        repository.save(_) >> { BackendService service -> service.serviceId = service.serviceId ?: 9L; service }
    }

    private static BackendServiceRequest request(Map changes = [:]) {
        def values = [name: "Oracle data service", type: BackendServiceType.SQL, domainId: FX, endpointUrl: "http://oracle-service/api/oracle/query",
                      healthUrl: "/actuator/health", port: 8084] + changes
        new BackendServiceRequest(values.name as String, values.type as BackendServiceType, values.domainId as Long, values.endpointUrl as String,
                values.healthUrl as String, values.port as Integer)
    }

    private static HttpStatus statusOf(ResponseStatusException failure) {
        HttpStatus.valueOf(failure.statusCode.value())
    }

    def "a service is listed with its domain and the addresses that are called"() {
        given:
        repository.findAllByOrderByDomainIdAscServiceIdAsc() >> [kdb, standby]

        when:
        def listed = registry.list()

        then:
        listed*.name() == ["KDB service", "KDB service standby"]
        listed*.domainName() == ["Foreign Exchange", "Foreign Exchange"]
        listed*.endpoint() == ["http://kdb-service:8082/api/kdb/query", "http://kdb-standby:8082/api/kdb/query"]
        listed*.health() == ["http://kdb-service:8082/actuator/health", "http://kdb-standby:8082/actuator/health"]
    }

    def "an added service is saved with trimmed values, the administrator and the time"() {
        when:
        def added = registry.add(request(name: "  Oracle data service ", endpointUrl: " http://oracle-service/api/oracle/query "))

        then:
        1 * repository.existsByNameIgnoreCase("Oracle data service") >> false
        added.name() == "Oracle data service"
        added.type() == BackendServiceType.SQL
        added.domainName() == "Foreign Exchange"
        added.endpointUrl() == "http://oracle-service/api/oracle/query"
        added.endpoint() == "http://oracle-service:8084/api/oracle/query"
        added.createdBy() == "ADMIN1"
        added.createdTimestamp() != null
        added.updatedBy() == null
    }

    def "a changed service keeps who added it and records who changed it"() {
        given:
        repository.findById(1L) >> Optional.of(kdb)

        when:
        def changed = registry.edit(1L, request(name: "KDB service", endpointUrl: "http://kdb-service:8085/api/kdb/query", port: 8085))

        then:
        1 * repository.existsByNameIgnoreCaseAndServiceIdNot("KDB service", 1L) >> false
        changed.endpoint() == "http://kdb-service:8085/api/kdb/query"
        changed.createdBy() == "SYSTEM"
        changed.updatedBy() == "ADMIN1"
        changed.updatedTimestamp() != null
    }

    def "a removed service is deleted"() {
        given:
        repository.findById(2L) >> Optional.of(standby)

        when:
        registry.delete(2L)

        then:
        1 * repository.delete(standby)
    }

    @Unroll
    def "#action an unknown service is answered with 404"() {
        given:
        repository.findById(77L) >> Optional.empty()

        when:
        call.call(registry)

        then:
        def failure = thrown(ResponseStatusException)
        statusOf(failure) == HttpStatus.NOT_FOUND
        failure.reason == "Service 77 not found"
        0 * repository.delete(_)

        where:
        action       | call
        "changing"   | { BackendServiceRegistry r -> r.edit(77L, request()) }
        "removing"   | { BackendServiceRegistry r -> r.delete(77L) }
    }

    def "a name that another service already has is refused with 409, whatever the letter case"() {
        given:
        repository.existsByNameIgnoreCase("kdb service") >> true

        when:
        registry.add(request(name: "kdb service"))

        then:
        def failure = thrown(ResponseStatusException)
        statusOf(failure) == HttpStatus.CONFLICT
        failure.reason == "A service named kdb service is already registered."
        0 * repository.save(_)
    }

    @Unroll
    def "#described is refused with 400"() {
        given:
        repository.existsByNameIgnoreCase(_) >> false

        when:
        registry.add(request(changes))

        then:
        def failure = thrown(ResponseStatusException)
        statusOf(failure) == HttpStatus.BAD_REQUEST
        failure.reason == reason
        0 * repository.save(_)

        where:
        described                                | changes                                                         | reason
        "a domain that is not registered"        | [domainId: 99L]                                                 | "Domain 99 is not registered."
        "a REST endpoint that is not an address" | [endpointUrl: "oracle service"]                                 | "The REST endpoint address is not a valid address."
        "a REST endpoint without http"           | [endpointUrl: "oracle-service/api"]                             | "The REST endpoint address must start with http:// or https://."
        "a REST endpoint with a password"        | [endpointUrl: "http://reader:hidden@oracle-service/api"]        | "The REST endpoint address must not contain a user name or password."
        "a REST endpoint on another port"        | [endpointUrl: "http://oracle-service:9000/api", port: 8084]     | "The REST endpoint address names port 9000, but the port is 8084. Remove the port from the address or enter the same port."
        "a health endpoint that is not a path or an address" | [healthUrl: "actuator/health"]                      | "The health endpoint address must start with http:// or https://, or it must be a path such as /actuator/health."
    }

    def "a health endpoint may be a full address on its own port"() {
        given:
        repository.existsByNameIgnoreCase(_) >> false

        expect:
        registry.add(request(healthUrl: "http://oracle-service:9090/manage/health")).health() == "http://oracle-service:9090/manage/health"
    }

    def "the services of a domain are read by type in the order in which they were added and named together for the domain"() {
        given:
        repository.findByDomainIdAndTypeOrderByServiceIdAsc(FX, BackendServiceType.SQL) >> [kdb, standby]
        repository.findByDomainIdAndTypeOrderByServiceIdAsc(FX, BackendServiceType.IDF) >> []
        repository.findByDomainIdOrderByServiceIdAsc(FX) >> [kdb, standby]
        repository.findByDomainIdOrderByServiceIdAsc(PRICING) >> []
        repository.findByTypeOrderByServiceIdAsc(BackendServiceType.SQL) >> [kdb, standby]

        expect:
        registry.forDomain(FX, BackendServiceType.SQL) == [kdb, standby]
        registry.forDomain(null, BackendServiceType.SQL) == []
        registry.ofType(BackendServiceType.SQL) == [kdb, standby]
        registry.labelFor(FX) == "KDB service, KDB service standby"
        registry.labelFor(PRICING) == null
        registry.labelFor(null) == null
        registry.labelFor(FX, BackendServiceType.SQL) == "KDB service, KDB service standby"
        registry.labelFor(FX, BackendServiceType.IDF) == null
    }
}
