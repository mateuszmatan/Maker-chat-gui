package com.bbh.itss.makerchat.dlp;

import com.bbh.itss.makerchat.dlp.detect.SensitiveDataDetector;
import com.bbh.itss.makerchat.dlp.token.TokenStore;
import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class DlpEngine {
    private final TokenStore tokenStore;
    private final List<SensitiveDataDetector> detectors;
}
