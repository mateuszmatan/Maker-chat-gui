package com.bbh.itss.makerchat.config.db;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "db.audit")
public class DbProperties {
    public static final String EMBEDDED_URL_PREFIX = "jdbc:h2:mem:";
    public static final String EMBEDDED = "'${db.audit.url:}'.startsWith('" + EMBEDDED_URL_PREFIX + "')";
    public static final String NOT_EMBEDDED = "!(" + EMBEDDED + ")";

    private String url;
    private String username;
    private String driverClassName;
    private String timeZone;
    private String defaultSchema;
    private String showSql;

    public boolean isEmbedded() {
        return url != null && url.startsWith(EMBEDDED_URL_PREFIX);
    }
}
