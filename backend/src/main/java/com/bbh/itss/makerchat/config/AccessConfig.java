package com.bbh.itss.makerchat.config;

import static org.springframework.http.HttpStatus.FORBIDDEN;

import com.bbh.itss.makerchat.dto.admin.AdminDtos.Access;
import com.bbh.itss.makerchat.service.admin.AccessService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class AccessConfig implements WebMvcConfigurer {
    static final String[] ADMIN_PATHS = {"/api/admin/**"};
    static final String[] GPM_PATHS = {"/api/gpm/**"};
    static final String[] CHAT_PATHS = {"/api/chat/**", "/api/chat-history/**", "/api/export/**", "/api/feedback/**"};

    private final AccessService accessService;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(allowing(Access::admin)).addPathPatterns(ADMIN_PATHS);
        registry.addInterceptor(allowing(Access::gpm)).addPathPatterns(GPM_PATHS);
        registry.addInterceptor(allowing(access -> !access.disabled())).addPathPatterns(CHAT_PATHS);
    }

    HandlerInterceptor allowing(Predicate<Access> rule) {
        return new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                Access access = accessService.current();
                if (!rule.test(access)) {
                    throw new ResponseStatusException(FORBIDDEN,
                            "User " + access.lanId() + " has no access to " + request.getRequestURI());
                }
                return true;
            }
        };
    }
}
