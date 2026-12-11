package com.bbh.itss.makerchat;

import com.bbh.ta.platform.monitoring.splunk.EnableSplunkMonitoring;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.time.Clock;
import java.util.Set;

import static java.time.Clock.systemDefaultZone;

@Slf4j
@SpringBootApplication
@EnableSplunkMonitoring
public class MakerChatApplication {

    public static void main(String[] args) {
        syncEnvProperties("javax.net.ssl");
        SpringApplication.run(MakerChatApplication.class, args);
    }

    @Bean
    public Clock clock() {
        log.info("Assigning system default timezone for tomcat server.");
        return systemDefaultZone();
    }

    private static void syncEnvProperties(String... prefixes) {
        var lookIn = Set.of(prefixes);
        System.getenv().forEach((key, value) -> {
            if (System.getProperty(key) == null && lookIn.stream().anyMatch(key::startsWith)) {
                System.setProperty(key, value);
            }
        });
    }

}