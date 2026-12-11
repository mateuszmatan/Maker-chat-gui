package com.bbh.itss.makerchat.repository

import com.bbh.itss.makerchat.entity.config.Config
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
@ContextConfiguration(classes = [ConfigRepository.class])
@ActiveProfiles("test")
class ConfigRepositorySpec extends Specification {

    @Autowired
    ConfigRepository configRepository

    def setup() {
        def config = new Config()
        config.setCreatedBy("testUser")
        config.setMappingFile("testMappingFile")

        configRepository.save(config)
    }

    def "findByDomainIdAndConfigVersion - should return Optional empty for non existing pair"() {
        when: "retrieving config by non existing domain id and config version pair"
        def result = configRepository.findByDomainIdAndConfigVersion(999L, -5L)

        then: "config should not be present"
        !result.isPresent()
    }
}
