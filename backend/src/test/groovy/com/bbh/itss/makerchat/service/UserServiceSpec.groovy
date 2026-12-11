package com.bbh.itss.makerchat.service

import com.bbh.itss.makerchat.entity.user.UserProfile
import com.bbh.itss.makerchat.repository.UserRepository
import com.bbh.securityrequest.validatesession.UserProfileImpl
import spock.lang.Specification
import spock.lang.Unroll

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

    @Unroll
    def "findOrCreateChatUser - a new profile of a sign-on named '#signOnName' is named '#storedName'"() {
        given:
        securityService.getCurrentUser() >> Mock(com.bbh.securityrequest.validatesession.UserProfile) {
            getWebId() >> 'T100001'
            getName() >> signOnName
        }
        userRepository.findByUserLanId('T100001') >> Optional.empty()

        when:
        userService.findOrCreateUserProfile()

        then:
        1 * userRepository.save({ UserProfile created ->
            created.userLanId == 'T100001' && created.userName == storedName && created.permissionList == 'read'
        }) >> new UserProfile(userId: 7L)

        where:
        signOnName     || storedName
        'Fund analyst' || 'Fund analyst'
        null           || 'T100001'
        '  '           || 'T100001'
    }
}
