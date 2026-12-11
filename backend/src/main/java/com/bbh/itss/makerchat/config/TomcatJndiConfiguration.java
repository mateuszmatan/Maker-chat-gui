package com.bbh.itss.makerchat.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.catalina.Context;
import org.apache.catalina.connector.Connector;
import org.apache.catalina.startup.Tomcat;
import org.apache.tomcat.util.descriptor.web.ContextEnvironment;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.embedded.tomcat.TomcatWebServer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
@RequiredArgsConstructor
class TomcatJndiConfiguration {

    @Value("${auth2.authService.url}")
    private String authServiceUrl;

    @Value("${auth2.maxParameterCount}")
    private int maxParameterCount;

    @Bean
    TomcatServletWebServerFactory tomcatFactory() {
        TomcatServletWebServerFactory tomcatServletWebServerFactory =  new TomcatServletWebServerFactory() {

            @Override
            protected TomcatWebServer getTomcatWebServer(Tomcat tomcat) {
                tomcat.enableNaming();
                return super.getTomcatWebServer(tomcat);
            }

            @Override
            protected void postProcessContext(Context context) {
                log.info("AuthService url = {}", authServiceUrl);
                ContextEnvironment environment = new ContextEnvironment();
                environment.setName("authservices/url");
                environment.setType(String.class.getName());
                environment.setValue(authServiceUrl);
                context.getNamingResources().addEnvironment(environment);
            }
        };
        tomcatServletWebServerFactory.addConnectorCustomizers(this::customizeConnector);

        return tomcatServletWebServerFactory;
    }

    private void customizeConnector(Connector connector) {
        connector.setMaxParameterCount(maxParameterCount);
    }
}