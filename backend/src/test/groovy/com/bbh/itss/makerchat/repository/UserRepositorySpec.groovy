package com.bbh.itss.makerchat.repository

import com.bbh.itss.makerchat.entity.user.UserProfile
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.ContextConfiguration
import spock.lang.Specification

@DataJpaTest
@EnableAutoConfiguration
@EntityScan(basePackages = "com.bbh.itss.makerchat.entity")
@ContextConfiguration(classes = [UserRepository.class])
@ActiveProfiles("test")
class UserRepositorySpec extends Specification {

    @Autowired
    UserRepository userRepository

    def setup() {
        def user = new UserProfile()
        user.setPermissionList("read")
        user.setUserName("Marcinek")
        user.setCreatedBy("SYSTEM")
        user.setUserLanId("C123456")

        userRepository.save(user)
    }

    def "findByUserName - should correctly retrieve chatUser"() {
        when: "retrieving chatUser by userName should return a valid chatUser entity"
        def result = userRepository.findByUserName("Marcinek")

        then: "user should be present and match setup user object"
        result.isPresent()
        def unwrappedResult = result.get()
        unwrappedResult.permissionList == "read"
        unwrappedResult.userName == "Marcinek"
        unwrappedResult.createdBy == "SYSTEM"
        unwrappedResult.userLanId == "C123456"
    }

    def "findByUserName - should return Optional empty for non existing userName"() {
        when: "retrieving a chatUser by a non existing userName"
        def result = userRepository.findByUserName("Grzesiek")

        then: "chatUser should not be present"
        !result.isPresent()
    }
}
