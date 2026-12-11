package com.bbh.itss.makerchat.controller;

import com.bbh.itss.makerchat.config.db.DbSchemaDiagnostics;
import com.bbh.itss.makerchat.dto.Domain;
import com.bbh.itss.makerchat.dto.UserData;
import com.bbh.itss.makerchat.service.DomainService;
import com.bbh.itss.makerchat.service.exception.UserNotFoundException;
import com.bbh.securityrequest.validatesession.UserProfile;
import com.bbh.ta.platform.auth2.wrapper.SecurityContextAccessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;


@Slf4j
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final SecurityContextAccessor securityContextAccessor;
    private final DomainService domainService;
    private final DbSchemaDiagnostics dbSchemaDiagnostics;

    @GetMapping("/info")
    public ResponseEntity<?> displayInfo() {
        log.info("[USER-INFO] GET /api/user/info called");
        try {
            String name = securityContextAccessor.getUserProfile()
                    .map(profile -> profile.getName().toUpperCase())
                    .orElseThrow(UserNotFoundException::new);
            log.info("[USER-INFO] user resolved from security context: {}", name);

            Optional<UserProfile> user = securityContextAccessor.getUserProfile();
            if (user.isPresent()) {
                log.info("[USER-INFO] !!!DEBUG!!! " + Arrays.toString(user.get().getProductPermissions()));
            } else {
                log.info("[USER-INFO] USER is empty");
            }

            List<Domain> domains = domainService.getAllUserDomains();
            log.info("[USER-INFO] returning {} domain(s) for user {}", domains.size(), name);

            return ResponseEntity.ok(new UserData(name, domains));
        } catch (UserNotFoundException e) {
            log.warn("[USER-INFO] user not found in security context: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(e.getMessage());
        } catch (Exception e) {
            // the full stacktrace was NOT logged before - only the HTTP body carried the message
            log.error("[USER-INFO] unexpected error in /api/user/info", e);
            DbSchemaDiagnostics.logDbFailure("GET /api/user/info", e);
            if (DbSchemaDiagnostics.isTableMissing(e)) {
                // ORA-00942: check every entity table and log exactly which one is missing
                dbSchemaDiagnostics.runDiagnostics("ORA-00942 in GET /api/user/info");
            }
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("An unexpected error occurred: " + e.getMessage());
        }
    }
}
