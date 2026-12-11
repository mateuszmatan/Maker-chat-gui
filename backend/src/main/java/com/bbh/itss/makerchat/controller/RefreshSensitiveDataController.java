package com.bbh.itss.makerchat.controller;

import com.bbh.itss.makerchat.service.DlpSpringService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/api/refreshSensitiveData")
@RequiredArgsConstructor
public class RefreshSensitiveDataController {

    private final DlpSpringService dlpSpringService;

    @GetMapping
    public ResponseEntity<Object> refreshSensitiveData() {
        try {
            dlpSpringService.refreshSensitiveData();
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            log.error("Error during refreshSensitiveData", e);
            return ResponseEntity.status(500).build();
        }
    }
}
