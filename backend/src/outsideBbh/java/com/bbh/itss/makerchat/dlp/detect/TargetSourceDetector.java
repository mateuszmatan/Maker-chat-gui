package com.bbh.itss.makerchat.dlp.detect;

import com.bbh.itss.makerchat.dlp.api.EntityType;
import com.bbh.itss.makerchat.dlp.token.TokenizationDictionaryRegistry;

/** Stand-in for the BBH makerchat-dlp library, used only by builds outside the BBH network (-PoutsideBbh). */
public record TargetSourceDetector(EntityType type, TokenizationDictionaryRegistry registry) implements SensitiveDataDetector {
}
