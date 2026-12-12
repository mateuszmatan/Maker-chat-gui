package com.bbh.itss.makerchat.service.admin;

import com.bbh.itss.makerchat.dto.admin.AdminDtos.Access;
import com.bbh.itss.makerchat.service.SecurityService;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AccessService {
    private final SecurityService securityService;

    @Value("${access.admin-permission:admin}")
    private String adminPermission = "admin";

    @Value("${access.gpm-permission:gpm}")
    private String gpmPermission = "gpm";

    public Access current() {
        var profile = securityService.getCurrentUser();
        List<String> permissions = parse(profile.getProductPermissions());
        boolean admin = permissions.contains(adminPermission.toLowerCase(Locale.ROOT));
        boolean gpm = admin || permissions.contains(gpmPermission.toLowerCase(Locale.ROOT));
        return new Access(profile.getWebId(), admin, gpm);
    }

    public String currentLanId() {
        return securityService.getCurrentUser().getWebId();
    }

    public static List<String> parse(String... permissions) {
        return permissions == null ? List.of() : Arrays.stream(permissions).filter(Objects::nonNull)
                .flatMap(p -> Arrays.stream(p.split(","))).map(p -> p.trim().toLowerCase(Locale.ROOT))
                .filter(p -> !p.isEmpty()).distinct().toList();
    }
}
