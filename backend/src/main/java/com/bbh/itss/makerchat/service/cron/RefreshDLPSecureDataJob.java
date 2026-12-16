package com.bbh.itss.makerchat.service.cron;

import static com.bbh.itss.makerchat.utils.ErrorMessages.connectionFailure;

import com.bbh.itss.makerchat.dlp.token.TokenizationDictionaryRegistry;
import com.bbh.itss.makerchat.service.DlpSpringService;
import com.bbh.itss.makerchat.service.exception.ServiceUnavailableException;
import jakarta.annotation.PreDestroy;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class RefreshDLPSecureDataJob {

    static final long SECONDS_BETWEEN_START_UP_ATTEMPTS = 60;

    private final DlpSpringService secureDataService;
    private final TokenizationDictionaryRegistry tokenizationDictionaryRegistry;

    private final ScheduledExecutorService startUpLoad = Executors.newSingleThreadScheduledExecutor(work -> {
        Thread thread = new Thread(work, "dlp-dictionary-load");
        thread.setDaemon(true);
        return thread;
    });

    @Getter
    private volatile LocalDateTime lastRefreshed;

    @Getter
    private volatile Integer entries;

    @Getter
    private volatile String lastFailure;

    @Scheduled(cron = "0 0 * * * *")
    public void refreshSensitiveData() {
        log.info("Starting refreshSensitiveData jon at: {}", LocalDateTime.now());

        Set<String> actualTargetSourceSet =  secureDataService.refreshSensitiveData();
        apply(actualTargetSourceSet);

        log.info("Finished refreshSensitiveData job at: {}", LocalDateTime.now());
    }

    @EventListener(ApplicationReadyEvent.class)
    public void loadInBackgroundUntilIdfAnswers() {
        startUpLoad.scheduleWithFixedDelay(this::loadOnce, 0, SECONDS_BETWEEN_START_UP_ATTEMPTS, TimeUnit.SECONDS);
    }

    void loadOnce() {
        try {
            apply(secureDataService.loadSensitiveDataOnce());
            log.info("DLP dictionary loaded from an IDF service with {} entries", entries);
            startUpLoad.shutdown();
        } catch (RuntimeException e) {
            String failure = e instanceof ServiceUnavailableException ? e.getMessage() : connectionFailure(e);
            if (lastFailure == null) {
                log.warn("DLP dictionary is not loaded: {} "
                        + "The application keeps running and repeats the request every {} seconds.",
                        failure, SECONDS_BETWEEN_START_UP_ATTEMPTS);
            } else {
                log.debug("DLP dictionary is still not loaded ({})", failure);
            }
            lastFailure = failure;
        }
    }

    @PreDestroy
    void stopStartUpLoad() {
        startUpLoad.shutdownNow();
    }

    private void apply(Set<String> targetSources) {
        tokenizationDictionaryRegistry.refreshTargetSourceDictionary(targetSources);
        entries = targetSources.size();
        lastRefreshed = LocalDateTime.now();
        lastFailure = null;
    }

}
