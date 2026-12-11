package com.bbh.itss.makerchat.service.admin

import com.bbh.itss.makerchat.dto.admin.AdminDtos.RoleRequest
import com.bbh.itss.makerchat.dto.admin.AdminDtos.UserRequest
import com.bbh.itss.makerchat.entity.user.UserProfile
import com.bbh.itss.makerchat.entity.user.UserRoleConfig
import com.bbh.itss.makerchat.repository.RoleConfigRepository
import com.bbh.itss.makerchat.repository.UserRepository
import org.springframework.web.server.ResponseStatusException
import spock.lang.Specification

class UserAdminServiceSpec extends Specification {

    def userRepository = Mock(UserRepository)
    def roleRepository = Mock(RoleConfigRepository)
    def accessService = Mock(AccessService) { currentLanId() >> "ADMIN1" }
    def service = new UserAdminService(userRepository, roleRepository, accessService)

    def "users - shows permissions and the disabled flag separately"() {
        given:
        userRepository.findAll() >> [new UserProfile(userId: 1L, userLanId: "A1", userName: "Ann", permissionList: "read,disabled"),
                                     new UserProfile(userId: 2L, userLanId: "B2", userName: "Bob", permissionList: null)]

        when:
        def users = service.users()

        then:
        users*.permissions() == [["read"], []]
        users*.disabled() == [true, false]
    }

    def "saveUser - adds a user with a normalized LAN id and permission list"() {
        given:
        userRepository.findByUserLanId("A1") >> Optional.empty()

        when:
        def user = service.saveUser(null, new UserRequest(" a1 ", null, ["Read", "ADMIN", "disabled"], false))

        then:
        1 * userRepository.save({ UserProfile u ->
            u.userLanId == "A1" && u.userName == "A1" && u.permissionList == "read,admin" && u.createdBy == "ADMIN1"
        }) >> { UserProfile u -> u }
        user.permissions() == ["read", "admin"]
        !user.disabled()
    }

    def "saveUser - edits permissions and disables an existing user"() {
        given:
        def existing = new UserProfile(userId: 1L, userLanId: "A1", userName: "Ann", permissionList: "read")
        userRepository.findByUserLanId("A1") >> Optional.of(existing)
        userRepository.findById(1L) >> Optional.of(existing)
        userRepository.save(_) >> { UserProfile u -> u }

        when:
        def user = service.saveUser(1L, new UserRequest("A1", "Ann B", ["gpm"], true))

        then:
        existing.permissionList == "gpm,disabled"
        existing.updatedBy == "ADMIN1"
        user.name() == "Ann B"
        user.disabled()
    }

    def "saveUser - a LAN id used by another user is a conflict, an unknown id is 404"() {
        given:
        userRepository.findByUserLanId("A1") >> Optional.of(new UserProfile(userId: 1L, userLanId: "A1"))
        userRepository.findByUserLanId("C3") >> Optional.empty()
        userRepository.findById(7L) >> Optional.empty()

        when:
        service.saveUser(null, new UserRequest("A1", null, [], false))

        then:
        thrown(ResponseStatusException)

        when:
        service.saveUser(7L, new UserRequest("C3", null, null, false))

        then:
        thrown(ResponseStatusException)
    }

    def "roles - list, add, edit and delete mappings"() {
        given:
        def existing = new UserRoleConfig(lookupId: 4L, userRoleFromAdminLite: "AIDEN_FX", configId: 2L)
        roleRepository.findAll() >> [existing]
        roleRepository.findById(4L) >> Optional.of(existing)
        roleRepository.findById(9L) >> Optional.empty()
        roleRepository.save(_) >> { UserRoleConfig r -> r }

        expect:
        service.roles()*.role() == ["AIDEN_FX"]
        service.saveRole(null, new RoleRequest(" P_FA_V ", 3L)).role() == "P_FA_V"
        service.saveRole(4L, new RoleRequest("AIDEN_FX", 5L)).configId() == 5L
        existing.updatedBy == "ADMIN1"

        when:
        service.saveRole(9L, new RoleRequest("X", 1L))

        then:
        thrown(ResponseStatusException)

        when:
        service.deleteRole(4L)

        then:
        1 * roleRepository.deleteById(4L)
    }
}
