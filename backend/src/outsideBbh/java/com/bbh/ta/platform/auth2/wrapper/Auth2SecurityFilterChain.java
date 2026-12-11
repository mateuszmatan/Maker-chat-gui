package com.bbh.ta.platform.auth2.wrapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.web.filter.OncePerRequestFilter;

public class Auth2SecurityFilterChain {
    private static final String LOCAL_SERVICES = "/outside/**";

    public void preconfigureSecurityFilterChain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                        .ignoringRequestMatchers(LOCAL_SERVICES))
                .addFilterBefore(new SignInLocalUserFilter(), AnonymousAuthenticationFilter.class);
    }

    private static class SignInLocalUserFilter extends OncePerRequestFilter {
        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                    "local-user", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER"))));
            request.getSession();
            sendCsrfCookie(request);
            chain.doFilter(request, response);
        }

        @Override
        protected boolean shouldNotFilterErrorDispatch() {
            return false;
        }

        @Override
        protected boolean shouldNotFilterAsyncDispatch() {
            return false;
        }

        private static void sendCsrfCookie(HttpServletRequest request) {
            Optional.ofNullable((CsrfToken) request.getAttribute(CsrfToken.class.getName())).ifPresent(CsrfToken::getToken);
        }
    }
}
