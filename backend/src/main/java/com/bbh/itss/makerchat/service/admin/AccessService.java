package com.bbh.itss.makerchat.service.admin;

import com.bbh.itss.makerchat.dto.admin.AdminDtos.Access;
import com.bbh.itss.makerchat.entity.user.UserProfile;
import com.bbh.itss.makerchat.repository.UserRepository;
import com.bbh.itss.makerchat.service.SecurityService;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Resolves what the logged-in user may do: product permissions from Auth2 plus DIM_USER_PROFILE.PERMISSION_LIST. */
@Service
@RequiredArgsConstructor
public class AccessService {

    public static final String DISABLED = "disabled";

    private final SecurityService securityService;
    private final UserRepository userRepository;

    @Value("${access.admin-permission:admin}")
    private String adminPermission = "admin";

    @Value("${access.gpm-permission:gpm}")
    private String gpmPermission = "gpm";

    public Access current() {
        var profile = securityService.getCurrentUser();
        List<String> stored = userRepository.findByUserLanId(profile.getWebId())
                .map(UserProfile::getPermissionList).map(AccessService::parse).orElse(List.of());
        List<String> all = Stream.concat(stored.stream(), parse(profile.getProductPermissions()).stream()).toList();
        boolean disabled = stored.contains(DISABLED);
        boolean admin = !disabled && all.contains(adminPermission.toLowerCase(Locale.ROOT));
        boolean gpm = !disabled && (admin || all.contains(gpmPermission.toLowerCase(Locale.ROOT)));
        return new Access(profile.getWebId(), admin, gpm, disabled);
    }

    public String currentLanId() {
        return securityService.getCurrentUser().getWebId();
    }

    /** Splits "read, ADMIN" (or an array of such values) into [read, admin]. */
    public static List<String> parse(String... permissions) {
        return permissions == null ? List.of() : Arrays.stream(permissions).filter(Objects::nonNull)
                .flatMap(p -> Arrays.stream(p.split(","))).map(p -> p.trim().toLowerCase(Locale.ROOT))
                .filter(p -> !p.isEmpty()).distinct().toList();
    }
}
