package com.bbh.itss.makerchat.config;

import com.bbh.itss.makerchat.dlp.DlpEngine;
import com.bbh.itss.makerchat.dlp.api.EntityType;
import com.bbh.itss.makerchat.dlp.detect.SensitiveDataDetector;
import com.bbh.itss.makerchat.dlp.detect.TargetSourceDetector;
import com.bbh.itss.makerchat.dlp.token.InMemoryTokenStore;
import com.bbh.itss.makerchat.dlp.token.TokenStore;
import com.bbh.itss.makerchat.dlp.token.TokenizationDictionaryRegistry;
import com.bbh.itss.makerchat.service.DlpSpringService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

@Configuration
public class DLPConfig {

    @Bean
    TokenStore tokenStore() {
        return new InMemoryTokenStore();
    }

    @Bean
    public TokenizationDictionaryRegistry tokenizationDictionaryRegistry(DlpSpringService dlpSpringService) {
        return new TokenizationDictionaryRegistry(dlpSpringService.sensitiveDataKnownWithoutIdf());
    }

    @Bean
    public DlpEngine dlpEngine(TokenizationDictionaryRegistry tokenizationDictionaryRegistry) {
        List<SensitiveDataDetector> detectors = new ArrayList<>();
        detectors.add(new TargetSourceDetector(EntityType.TARGET_SOURCE, tokenizationDictionaryRegistry));
        return new DlpEngine(tokenStore(), detectors);
    }
}
