package com.bbh.itss.makerchat.service;

import com.bbh.itss.makerchat.config.db.DbSchemaDiagnostics;
import com.bbh.itss.makerchat.entity.user.UserProfile;
import com.bbh.itss.makerchat.monitoring.splunk.LogData;
import com.bbh.itss.makerchat.repository.UserRepository;
import com.bbh.ta.platform.monitoring.splunk.SplunkEntry;
import com.bbh.ta.platform.monitoring.splunk.SplunkLogger;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final SecurityService securityService;

    private static final String SYSTEM_USER = "SYSTEM";


    public UserProfile findOrCreateUserProfile() {
        var currentUser = securityService.getCurrentUser();
        String userWebId = currentUser.getWebId();
        log.info("[USER] findOrCreateUserProfile for webId: {}", userWebId);

        Optional<UserProfile> existing;
        try {
            log.info("[USER] SELECT from DIM_USER_PROFILE where USER_LAN_ID = {}", userWebId);
            existing = userRepository.findByUserLanId(userWebId);
        } catch (RuntimeException e) {
            log.error("[USER] reading DIM_USER_PROFILE failed for webId: {}", userWebId, e);
            DbSchemaDiagnostics.logDbFailure("UserService.findByUserLanId (DIM_USER_PROFILE)", e);
            throw e;
        }

        return existing
                .map(u -> {
                    log.info("[USER] existing profile found: userId={}", u.getUserId());
                    return u;
                })
                .orElseGet(() -> {
                    log.info("[USER] no profile for {}, creating a new one in DIM_USER_PROFILE", userWebId);
                    try {
                        UserProfile newUser = new UserProfile();
                        newUser.setUserLanId(userWebId);
                        newUser.setUserName(StringUtils.hasText(currentUser.getName()) ? currentUser.getName() : userWebId);
                        newUser.setCreatedBy(SYSTEM_USER);
                        //newUser.setPermissionList(String.join(",", currentUser.getProductPermissions()));
                        newUser.setPermissionList("read");
                        UserProfile savedUser = userRepository.save(newUser);
                        log.info("Created new user with id: {} for username: {}.", savedUser.getUserId(), userWebId);
                        SplunkLogger.take(SplunkEntry.take(new LogData()
                                .setMessage(String.format("Created new user with id: %s for username: %s.", savedUser.getUserId(),
                                        userWebId))));
                        return savedUser;
                    } catch (Exception e) {
                        if (e.getMessage() != null && e.getMessage().contains("ORA-00001")) {
                            log.info("Attempt for create user second time occurred for user with lanId: {}", userWebId);
                            SplunkLogger.take(SplunkEntry.take(new LogData()
                                    .setMessage(String.format("Attempt for create user second time occurred for user with lanId: %s",
                                            userWebId))));
                            return userRepository.findByUserLanId(userWebId)
                                    .orElseThrow(() -> new RuntimeException("Failed to return already existing user"));
                        } else {
                            log.error("[USER] creating a new profile in DIM_USER_PROFILE failed for webId: {}", userWebId, e);
                            DbSchemaDiagnostics.logDbFailure("UserService.save (DIM_USER_PROFILE)", e);
                            throw e;
                        }
                    }
                });
    }

}
