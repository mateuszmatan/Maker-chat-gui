package com.bbh.itss.makerchat.config;

import static org.springframework.http.HttpStatus.FORBIDDEN;

import com.bbh.itss.makerchat.dto.admin.AdminDtos.Access;
import com.bbh.itss.makerchat.service.admin.AccessService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** /api/admin needs the admin permission, /api/gpm the gpm (or admin) one, and a disabled user cannot chat. */
@Configuration
@RequiredArgsConstructor
public class AccessConfig implements WebMvcConfigurer, HandlerInterceptor {

    private final AccessService accessService;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/admin/**", "/api/gpm/**", "/api/chat/**");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Access access = accessService.current();
        String path = request.getServletPath();
        boolean allowed = path.startsWith("/api/admin") ? access.admin()
                : path.startsWith("/api/gpm") ? access.gpm() : !access.disabled();
        if (!allowed) {
            throw new ResponseStatusException(FORBIDDEN, "User " + access.lanId() + " has no access to " + path);
        }
        return true;
    }
}
