package com.bbh.itss.makerchat.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Data services, one per database (kdb, oracle, ...). Every service takes the generated SQL on
 * POST {url} and answers with the KdbResponse JSON, so adding a database is configuration only.
 */
@Data
@Component
@ConfigurationProperties(prefix = "api")
public class BackendProperties {

    private Map<String, Backend> backends = new LinkedHashMap<>();

    @Data
    public static class Backend {
        private String label;
        private String url;
        private List<Long> domains = new ArrayList<>();
    }

    public Optional<Backend> forDomain(Long domainId) {
        return backends.values().stream().filter(b -> b.getDomains().contains(domainId)).findFirst();
    }

    public String labelFor(Long domainId) {
        return forDomain(domainId).map(Backend::getLabel).orElse(null);
    }
}
