package com.bbh.itss.makerchat.config;

import com.bbh.ta.platform.auth2.wrapper.Auth2SecurityFilterChain;
import com.bbh.ta.platform.auth2.wrapper.EnableAuth2Security;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

@Slf4j
@Configuration
@EnableWebSecurity
@EnableAuth2Security
@RequiredArgsConstructor
public class WebSecurityConfiguration {

    private final Auth2SecurityFilterChain auth2Security;

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {

        log.info("Adding security configuration with additional securityrequest.properties file loading");
        auth2Security.preconfigureSecurityFilterChain(http);

        http
            .csrf(csrf -> csrf.csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse()))
            .authorizeHttpRequests(auth -> auth.anyRequest().fullyAuthenticated());

        return http.build();
    }
}
