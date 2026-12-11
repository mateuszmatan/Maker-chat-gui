package com.bbh.itss.makerchat.dlp.token;

import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class TokenizationDictionaryRegistry {
    private Set<String> targetSources;

    public void refreshTargetSourceDictionary(Set<String> actual) {
        this.targetSources = actual;
    }
}
