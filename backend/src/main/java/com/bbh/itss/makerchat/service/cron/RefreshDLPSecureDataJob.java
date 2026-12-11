package com.bbh.itss.makerchat.service.cron;

import com.bbh.itss.makerchat.dlp.token.TokenizationDictionaryRegistry;
import com.bbh.itss.makerchat.service.DlpSpringService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class RefreshDLPSecureDataJob {

    private final DlpSpringService secureDataService;
    private final TokenizationDictionaryRegistry tokenizationDictionaryRegistry;

    /**
     * Runs every 60 minutes.
     * Cron format: second minute hour day month day-of-week
     * "0 0 * * * *" means: at second 0, minute 0, every hour
     */
    @Scheduled(cron = "0 0 * * * *")
    public void refreshSensitiveData() {
        log.info("Starting refreshSensitiveData jon at: {}", LocalDateTime.now());

        Set<String> actualTargetSourceSet =  secureDataService.refreshSensitiveData();
        tokenizationDictionaryRegistry.refreshTargetSourceDictionary(actualTargetSourceSet);

        log.info("Finished refreshSensitiveData job at: {}", LocalDateTime.now());
    }


}


