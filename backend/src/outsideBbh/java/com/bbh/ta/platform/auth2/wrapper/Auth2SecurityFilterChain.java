package com.bbh.ta.platform.auth2.wrapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Stand-in for the BBH Auth2 wrapper, used only by builds outside the BBH network (-PoutsideBbh).
 * It signs every request in as the local user, so the application can be used without the BBH login.
 */
public class Auth2SecurityFilterChain {

    public void preconfigureSecurityFilterChain(HttpSecurity http) {
        http.addFilterBefore(new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        "local-user", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER"))));
                chain.doFilter(request, response);
            }
        }, AnonymousAuthenticationFilter.class);
    }
}
