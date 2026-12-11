package com.bbh.itss.makerchat.config.db;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "db.audit")
public class DbProperties {
    private String url;
    private String username;
    private String driverClassName;
    private String timeZone;
    private String defaultSchema;
    private String showSql;
}