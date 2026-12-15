package com.bbh.itss.makerchat.service;


import com.bbh.itss.makerchat.service.api.idf.IDFSensitiveDataService;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@Getter
@RequiredArgsConstructor
public class DlpSpringService {

    static final String ALWAYS_SENSITIVE = "bloomberg evaluations";

    private final IDFSensitiveDataService sqlProxyService;

    public Set<String> refreshSensitiveData() {
        log.info("Starting job refreshSensitiveData");
        Set<String> result = withAlwaysSensitive(sqlProxyService.querySecureDataWithRetry());
        log.info("Job refreshSensitiveData fired successfully");
        return result;
    }

    public Set<String> loadSensitiveDataOnce() {
        return withAlwaysSensitive(sqlProxyService.querySecureDataOnce());
    }

    public Set<String> sensitiveDataKnownWithoutIdf() {
        return withAlwaysSensitive(Set.of());
    }

    private static Set<String> withAlwaysSensitive(Set<String> fromIdf) {
        Set<String> result = fromIdf.stream().filter(Objects::nonNull).collect(Collectors.toCollection(HashSet::new));
        result.add(ALWAYS_SENSITIVE);
        return result;
    }

}
