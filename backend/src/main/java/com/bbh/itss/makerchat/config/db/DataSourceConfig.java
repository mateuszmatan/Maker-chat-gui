package com.bbh.itss.makerchat.config.db;

import com.bbh.ta.platform.ois.EnableOISScanning;
import com.bbh.ta.platform.ois.configuration.OISPassword;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;

@Slf4j
@Configuration
@EnableOISScanning
@RequiredArgsConstructor
@DependsOn("conversionService") // ensures that OIS conversionService is initialized first
public class DataSourceConfig {

    private final DbProperties props;

    @Value("auditPassword")
    OISPassword auditPassword;

    @Bean
    public DataSource dataSource() {
        // DEBUG: shows which database / user / schema the application really connects to (password is never logged)
        log.info("[DB-CONFIG] building DataSource: url={}, username={}, driver={}, defaultSchema={}, timeZone={}, showSql={}",
                props.getUrl(), props.getUsername(), props.getDriverClassName(),
                props.getDefaultSchema(), props.getTimeZone(), props.getShowSql());
        if (props.getDefaultSchema() == null || props.getDefaultSchema().isBlank()) {
            log.warn("[DB-CONFIG] db.audit.defaultSchema is empty: tables are resolved in the schema of the DB user '{}'",
                    props.getUsername());
        }

        DriverManagerDataSource ds = new DriverManagerDataSource();

        ds.setDriverClassName(props.getDriverClassName());
        ds.setUrl(props.getUrl());
        ds.setUsername(props.getUsername());
        ds.setPassword(auditPassword.getPassword());
        ds.setSchema(props.getDefaultSchema());

        return ds;
    }

    @PostConstruct
    public void validate() {
        if (auditPassword == null || auditPassword.getPassword() == null) {
            throw new RuntimeException("OIS auditPassword password is not initialized");
        } else {
            log.info("OIS auditPassword is correctly initialized");
        }
    }
}
