package com.bbh.itss.makerchat.service

import com.bbh.itss.makerchat.dto.Domain
import com.bbh.itss.makerchat.dto.UserDomainContext
import com.bbh.itss.makerchat.entity.user.UserProfile
import com.bbh.itss.makerchat.entity.user.UserRoleConfig
import com.bbh.itss.makerchat.entity.user.domain.DomainRegistry
import com.bbh.itss.makerchat.entity.user.domain.UserDomain
import com.bbh.itss.makerchat.repository.DomainRegistryRepository
import com.bbh.itss.makerchat.repository.RoleConfigRepository
import com.bbh.itss.makerchat.repository.UserDomainRepository
import spock.lang.Specification

class DomainServiceSpec extends Specification {

    static final Domain FOREIGN_EXCHANGE = new Domain(2L, "Foreign Exchange")
    static final Domain FUND_ACCOUNTING = new Domain(3L, "Fund Accounting Central Pricing")

    def users = Mock(UserService)
    def contexts = new UserDomainContextService()
    def userDomains = Mock(UserDomainRepository)
    def roleConfigs = Mock(RoleConfigRepository)
    def registry = Mock(DomainRegistryRepository)
    def service = new DomainService(users, contexts, userDomains, roleConfigs, registry)
    def enabledDomains = [new DomainRegistry(domainId: 2L, domainDisplayName: "Foreign Exchange"),
                          new DomainRegistry(domainId: 3L, domainDisplayName: "Fund Accounting Central Pricing")]

    def setup() {
        registry.findByDisabledTimestampIsNullOrderByDomainIdAsc() >> { enabledDomains }
    }

    private void signedIn(String lanId) {
        users.findOrCreateUserProfile() >> new UserProfile(userId: 5L, userLanId: lanId)
    }

    def "a user gets the enabled domains of the registry and the domains found for the roles are remembered for the chat"() {
        given:
        signedIn("A100001")
        roleConfigs.findByUserRoleFromAdminLiteIn(_) >> [new UserRoleConfig(configId: 2L), new UserRoleConfig(configId: 3L)]
        UserDomain stored = null

        when:
        def domains = service.getAllUserDomains()

        then:
        1 * userDomains.save(_ as UserDomain) >> { UserDomain userDomain ->
            stored = userDomain
            userDomain.setMapId(77L)
            userDomain
        }
        domains == [FOREIGN_EXCHANGE, FUND_ACCOUNTING]
        stored.userId == 5L
        stored.domainId == "2,3"
        contexts.getContextByLanId("A100001") == new UserDomainContext(77L, "2,3")
    }

    def "a user restricted to foreign exchange gets that domain only, however the LAN ID is written"() {
        given:
        String restricted = DomainService.FX_ONLY_USERS.first()
        signedIn(" ${restricted.toLowerCase()} ")
        roleConfigs.findByUserRoleFromAdminLiteIn(_) >> []
        userDomains.save(_ as UserDomain) >> { UserDomain userDomain ->
            userDomain.setMapId(78L)
            userDomain
        }

        expect:
        service.getAllUserDomains() == [FOREIGN_EXCHANGE]
    }

    def "a domain added in the Admin panel is offered under its name and a disabled domain is not offered"() {
        given:
        signedIn("A100001")
        roleConfigs.findByUserRoleFromAdminLiteIn(_) >> []
        userDomains.save(_ as UserDomain) >> { UserDomain userDomain -> userDomain.setMapId(79L); userDomain }
        enabledDomains = [new DomainRegistry(domainId: 3L, domainDisplayName: "Central Pricing"),
                          new DomainRegistry(domainId: 5L, domainDisplayName: "Securities Lending")]

        expect:
        service.getAllUserDomains() == [new Domain(3L, "Central Pricing"), new Domain(5L, "Securities Lending")]
    }

    def "a user restricted to foreign exchange gets no domain while foreign exchange is disabled"() {
        given:
        signedIn(DomainService.FX_ONLY_USERS.first())
        roleConfigs.findByUserRoleFromAdminLiteIn(_) >> []
        userDomains.save(_ as UserDomain) >> { UserDomain userDomain -> userDomain.setMapId(80L); userDomain }
        enabledDomains = [new DomainRegistry(domainId: 3L, domainDisplayName: "Fund Accounting Central Pricing")]

        expect:
        service.getAllUserDomains() == []
    }

    def "a failure to read the role configuration is passed on and nothing is stored"() {
        given:
        signedIn("A100001")
        roleConfigs.findByUserRoleFromAdminLiteIn(_) >> { throw new IllegalStateException("lookup table is not reachable") }

        when:
        service.getAllUserDomains()

        then:
        def failure = thrown(IllegalStateException)
        failure.message == "lookup table is not reachable"
        0 * userDomains.save(_)
    }

    def "a failure to store the domains of the user is passed on and no context is remembered"() {
        given:
        signedIn("A100001")
        roleConfigs.findByUserRoleFromAdminLiteIn(_) >> [new UserRoleConfig(configId: 2L)]
        userDomains.save(_) >> { throw new IllegalStateException("history table is read-only") }

        when:
        service.getAllUserDomains()

        then:
        thrown(IllegalStateException)
        contexts.getContextByLanId("A100001") == null
    }
}
