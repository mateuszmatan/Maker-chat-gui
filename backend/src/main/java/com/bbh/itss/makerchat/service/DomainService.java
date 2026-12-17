package com.bbh.itss.makerchat.service;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.bbh.itss.makerchat.config.db.DbSchemaDiagnostics;
import com.bbh.itss.makerchat.dto.Domain;
import com.bbh.itss.makerchat.entity.user.UserProfile;
import com.bbh.itss.makerchat.entity.user.UserRoleConfig;
import com.bbh.itss.makerchat.entity.user.domain.UserDomain;
import com.bbh.itss.makerchat.repository.DomainRegistryRepository;
import com.bbh.itss.makerchat.repository.RoleConfigRepository;
import com.bbh.itss.makerchat.repository.UserDomainRepository;

@Slf4j
@Service
@RequiredArgsConstructor
public class DomainService {

    private static final Set<String> FX_ONLY_USERS = Set.of(
            "A044364",
            "A064121",
            "A052397"
    );

    private static final Long FX_DOMAIN_ID = 2L;

    private final UserService userService;
    private final UserDomainContextService userDomainContextService;
    private final UserDomainRepository userDomainRepository;
    private final RoleConfigRepository roleConfigRepository;
    private final DomainRegistryRepository domainRegistryRepository;

    @Transactional
    public List<Domain> getAllUserDomains() {
        log.info("[DOMAIN] step 1/4: findOrCreateUserProfile (table DIM_USER_PROFILE)");
        UserProfile user = userService.findOrCreateUserProfile();
        Long userId = user.getUserId();
        String userLanId = user.getUserLanId();
        log.info("User domain retrieval started. User ID: {}, lanID: {}", userId, userLanId);

        List<String> mockedUserRoles = getAdminLiteRolesByUserLanId(userLanId);
        log.info("[DOMAIN] roles used for the config lookup: {}", mockedUserRoles);

        List<Long> configIds = getConfigIds(mockedUserRoles);
        log.info("[DOMAIN] config ids found: {}", configIds);

        UserDomain savedUserDomain = saveUserDomain(userId, configIds);
        log.info("[DOMAIN] saved user domain: mapId={}, domainIds={}",
                savedUserDomain.getMapId(), savedUserDomain.getDomainId());

        userDomainContextService.setContext(userLanId, savedUserDomain.getMapId(), savedUserDomain.getDomainId());
        boolean fxOnly = isFxOnlyUser(userLanId);
        if (fxOnly) {
            log.info("User {} is restricted to the FX domain only", userLanId);
        }
        List<Domain> domains = domainRegistryRepository.findByDisabledTimestampIsNullOrderByDomainIdAsc().stream()
                .filter(domain -> !fxOnly || FX_DOMAIN_ID.equals(domain.getDomainId()))
                .map(domain -> new Domain(domain.getDomainId(), domain.getDomainDisplayName()))
                .toList();

        log.info("User domain retrieval completed successfully. User ID: {}, lanID: {}", userId, userLanId);
        return domains;
    }

    private boolean isFxOnlyUser(String userLanId) {
        return userLanId != null && FX_ONLY_USERS.contains(userLanId.trim().toUpperCase());
    }

    private UserDomain saveUserDomain(Long userId, List<Long> domainIds) {
        log.info("[DOMAIN] step 3/4: INSERT into DIM_USER_DOMAIN_HIST for userId={}, domainIds={}", userId, domainIds);
        UserDomain userDomain = new UserDomain();
        userDomain.setUserId(userId);
        userDomain.setDomainId(domainIds.stream()
                .map(String::valueOf)
                .collect(Collectors.joining(",")));
        try {
            return userDomainRepository.save(userDomain);
        } catch (RuntimeException e) {
            log.error("[DOMAIN] saving into DIM_USER_DOMAIN_HIST failed (userId={}, domainIds={})", userId, domainIds, e);
            DbSchemaDiagnostics.logDbFailure("DomainService.saveUserDomain (DIM_USER_DOMAIN_HIST)", e);
            throw e;
        }
    }

    private List<Long> getConfigIds(List<String> mockedUserRoles) {
        log.info("[DOMAIN] step 2/4: SELECT from DIM_ROLE_PERMISSION_CONFIG_LOOKUP for roles {}", mockedUserRoles);
        try {
            return roleConfigRepository
                    .findByUserRoleFromAdminLiteIn(mockedUserRoles)
                    .stream().map(UserRoleConfig::getConfigId).toList();
        } catch (RuntimeException e) {
            log.error("[DOMAIN] reading DIM_ROLE_PERMISSION_CONFIG_LOOKUP failed for roles {}", mockedUserRoles, e);
            DbSchemaDiagnostics.logDbFailure("DomainService.getConfigIds (DIM_ROLE_PERMISSION_CONFIG_LOOKUP)", e);
            throw e;
        }
    }

    private List<String> getAdminLiteRolesByUserLanId(String userLanId) {
        getOurAdminLiteProducts().stream()
                .peek(product -> log.info("Request to Admin Lite for product: '{}' and lanId: '{}'", product, userLanId));

        return List.of("P_FA_STAT_V", "P_FA_CASH_V", "AIDEN_FX");

    }

    private List<String> getOurAdminLiteProducts() {
        return List.of("FX", "FundAccounting");
    }
}
