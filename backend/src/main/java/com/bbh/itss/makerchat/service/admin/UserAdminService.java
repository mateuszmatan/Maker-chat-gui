package com.bbh.itss.makerchat.service.admin;

import static com.bbh.itss.makerchat.service.admin.AccessService.DISABLED;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import com.bbh.itss.makerchat.dto.admin.AdminDtos.RoleInfo;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.RoleRequest;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.UserInfo;
import com.bbh.itss.makerchat.dto.admin.AdminDtos.UserRequest;
import com.bbh.itss.makerchat.entity.user.UserProfile;
import com.bbh.itss.makerchat.entity.user.UserRoleConfig;
import com.bbh.itss.makerchat.repository.RoleConfigRepository;
import com.bbh.itss.makerchat.repository.UserRepository;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

/**
 * Users with their permissions (DIM_USER_PROFILE) and the AdminLite role to configuration mapping
 * (DIM_ROLE_PERMISSION_CONFIG_LOOKUP). A disabled user keeps the row and gets the "disabled" permission.
 */
@Service
@RequiredArgsConstructor
public class UserAdminService {

    private final UserRepository userRepository;
    private final RoleConfigRepository roleRepository;
    private final AccessService accessService;

    public List<UserInfo> users() {
        return userRepository.findAll().stream().map(UserAdminService::toDto).toList();
    }

    /** Creates the user when id is null, otherwise updates it. */
    @Transactional
    public UserInfo saveUser(Long id, UserRequest request) {
        String lanId = request.lanId().trim().toUpperCase(Locale.ROOT);
        String editor = accessService.currentLanId();
        if (userRepository.findByUserLanId(lanId).filter(u -> !u.getUserId().equals(id)).isPresent()) {
            throw new ResponseStatusException(CONFLICT, "User " + lanId + " already exists");
        }
        UserProfile user = id == null ? new UserProfile() : userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "User " + id + " not found"));
        if (id == null) {
            user.setCreatedBy(editor);
        } else {
            user.setUpdatedBy(editor);
        }
        user.setUserLanId(lanId);
        user.setUserName(StringUtils.hasText(request.name()) ? request.name().trim() : lanId);
        List<String> permissions = AccessService.parse(request.permissions() == null ? null
                : request.permissions().toArray(String[]::new));
        user.setPermissionList(String.join(",", Stream.concat(permissions.stream().filter(p -> !DISABLED.equals(p)),
                request.disabled() ? Stream.of(DISABLED) : Stream.<String>empty()).toList()));
        return toDto(userRepository.save(user));
    }

    public List<RoleInfo> roles() {
        return roleRepository.findAll().stream().map(UserAdminService::toDto).toList();
    }

    @Transactional
    public RoleInfo saveRole(Long id, RoleRequest request) {
        String editor = accessService.currentLanId();
        UserRoleConfig role = id == null ? new UserRoleConfig() : roleRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Role mapping " + id + " not found"));
        if (id == null) {
            role.setCreatedBy(editor);
        } else {
            role.setUpdatedBy(editor);
        }
        role.setUserRoleFromAdminLite(request.role().trim());
        role.setConfigId(request.configId());
        return toDto(roleRepository.save(role));
    }

    @Transactional
    public void deleteRole(Long id) {
        roleRepository.deleteById(id);
    }

    private static UserInfo toDto(UserProfile u) {
        List<String> permissions = AccessService.parse(u.getPermissionList());
        return new UserInfo(u.getUserId(), u.getUserLanId(), u.getUserName(),
                permissions.stream().filter(p -> !DISABLED.equals(p)).toList(), permissions.contains(DISABLED));
    }

    private static RoleInfo toDto(UserRoleConfig r) {
        return new RoleInfo(r.getLookupId(), r.getUserRoleFromAdminLite(), r.getConfigId());
    }
}
