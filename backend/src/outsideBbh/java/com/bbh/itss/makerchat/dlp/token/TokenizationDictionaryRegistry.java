package com.bbh.itss.makerchat.dlp.token;

import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** Stand-in for the BBH makerchat-dlp library, used only by builds outside the BBH network (-PoutsideBbh). */
@Getter
@AllArgsConstructor
public class TokenizationDictionaryRegistry {

    private Set<String> targetSources;

    public void refreshTargetSourceDictionary(Set<String> actual) {
        this.targetSources = actual;
    }
}
