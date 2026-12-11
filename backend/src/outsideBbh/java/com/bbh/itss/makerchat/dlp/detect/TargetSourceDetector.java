package com.bbh.itss.makerchat.dlp.detect;

import com.bbh.itss.makerchat.dlp.api.EntityType;
import com.bbh.itss.makerchat.dlp.token.TokenizationDictionaryRegistry;

public record TargetSourceDetector(EntityType type, TokenizationDictionaryRegistry registry) implements SensitiveDataDetector {
}
