package com.bbh.itss.makerchat.config

import jakarta.servlet.ServletContext
import org.springframework.context.ApplicationContext
import org.springframework.web.servlet.config.annotation.CorsRegistration
import org.springframework.web.servlet.config.annotation.CorsRegistry
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry
import spock.lang.Specification

class WebConfigSpec extends Specification {

    void "cors mapping should be configured as expected"() {
        given:
        def webConfig = new WebConfig()
        def registry = new CorsRegistry()

        when:
        webConfig.addCorsMappings(registry)

        then:
        CorsRegistration registration = registry.registrations[0]

        and:
        registration.pathPattern == "/**"
        registration.config.allowedHeaders == ["*"]
        registration.config.allowedMethods.containsAll(["GET", "POST", "PUT", "DELETE"])

    }


    void "resource handlers should be configured as expected"() {
        given:
        def webConfig = new WebConfig()
        def context = Mock(ApplicationContext)
        def servletContext = Mock(ServletContext)
        def registry = new ResourceHandlerRegistry(context, servletContext)

        when:
        webConfig.addResourceHandlers(registry)

        then:
        registry.hasMappingForPattern("/**")
        registry.registrations[0].locationValues[0] == "classpath:/static/"

    }
}
