package com.bbh.itss.makerchat.service;

import com.bbh.securityrequest.validatesession.UserProfile;
import com.bbh.ta.platform.auth2.wrapper.SecurityContextAccessor;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectFactory;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
@RequiredArgsConstructor
@Import(SecurityContextAccessor.class)
public class SecurityService {

    private final SecurityContextAccessor securityContextAccessor;

    private final ObjectFactory<HttpServletRequest> requestFactory;

    public UserProfile getCurrentUser() {
    return securityContextAccessor.getUserProfile()
            .orElseThrow(() ->
                    new ResponseStatusException(
                            NOT_FOUND,
                            "User profile not found in security context"));
    }


    public String getCurrentUserSessionId() {
        HttpServletRequest request = requestFactory.getObject();
        if (request == null || request.getCookies() == null) {
            return null;
        }
        for (Cookie cookie : request.getCookies()) {
            if ("JSESSIONID".equalsIgnoreCase(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
