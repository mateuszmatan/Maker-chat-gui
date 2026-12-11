package com.bbh.itss.makerchat.service;


import com.bbh.itss.makerchat.service.api.idf.IDFSensitiveDataService;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@Getter
@RequiredArgsConstructor
public class DlpSpringService {

    private final IDFSensitiveDataService sqlProxyService;

    public Set<String> refreshSensitiveData() {
        log.info("Starting job refreshSensitiveData");
        Set<String> result = sqlProxyService.querySecureDataWithRetry()
                .stream().filter(Objects::nonNull).collect(Collectors.toSet());
        result.add("bloomberg evaluations"); // TODO remove this line once we get ALL TS from DB and not for 2 days only

        log.info("Job refreshSensitiveData fired successfully");
        return result;
    }

    public Set<String> runOnStartup() {
        log.info("Startup run triggered at: {}", LocalDateTime.now());
        return refreshSensitiveData();
    }

}