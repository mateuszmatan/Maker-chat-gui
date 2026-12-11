package com.bbh.itss.makerchat.service

import com.bbh.itss.makerchat.entity.user.UserProfile
import com.bbh.itss.makerchat.repository.UserRepository
import com.bbh.securityrequest.validatesession.UserProfileImpl
import spock.lang.Specification

class UserServiceSpec extends Specification {

    def userRepository = Mock(UserRepository)
    def securityService = Mock(SecurityService)
    def userService = new UserService(userRepository, securityService)

    def "findOrCreateChatUser - returns existing user"() {
        given:
        def existingDbUser = new UserProfile(userId: 1L, userName: "user123", permissionList: 'read')

        UserProfileImpl securityContextUser = new UserProfileImpl()
        securityContextUser.setWebId('user123')
        securityService.getCurrentUser() >> securityContextUser

        userRepository.findByUserLanId("user123") >> Optional.of(existingDbUser)

        when:
        def result = userService.findOrCreateUserProfile()

        then:
        result == existingDbUser
        0 * userRepository.save(_)
    }

    def "findOrCreateChatUser - creates new user if not found"() {
        given:
        UserProfileImpl securityContextUser = new UserProfileImpl()
        securityContextUser.setWebId('user123')
        securityService.getCurrentUser() >> securityContextUser

        userRepository.findByUserLanId("user123") >> Optional.empty()
        def savedUser = new UserProfile(userId: 1L, userName: 'user123', createdBy: 'SYSTEM', permissionList: 'read')

        when:
        def result = userService.findOrCreateUserProfile()

        then:
        result == savedUser
        1 * userRepository.save(_ as UserProfile) >> savedUser
    }
}
