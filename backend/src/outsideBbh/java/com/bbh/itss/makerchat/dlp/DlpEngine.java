package com.bbh.itss.makerchat.dlp;

import com.bbh.itss.makerchat.dlp.detect.SensitiveDataDetector;
import com.bbh.itss.makerchat.dlp.token.TokenStore;
import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Stand-in for the BBH makerchat-dlp library, used only by builds outside the BBH network (-PoutsideBbh). */
@Getter
@RequiredArgsConstructor
public class DlpEngine {
    private final TokenStore tokenStore;
    private final List<SensitiveDataDetector> detectors;
}
