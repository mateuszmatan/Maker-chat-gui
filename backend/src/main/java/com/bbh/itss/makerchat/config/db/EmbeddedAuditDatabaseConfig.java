package com.bbh.itss.makerchat.config.db;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.ZoneId;
import javax.sql.DataSource;
import liquibase.integration.spring.SpringLiquibase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.sql.init.dependency.DatabaseInitializationDependencyConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.DataSourceInitializer;
import org.springframework.jdbc.datasource.init.ScriptUtils;

@Slf4j
@Configuration
@RequiredArgsConstructor
@ConditionalOnExpression(DbProperties.EMBEDDED)
@Import(DatabaseInitializationDependencyConfigurer.class)
public class EmbeddedAuditDatabaseConfig {
    static final String CHANGELOG = "classpath:db/changelog/db.changelog-master.yaml";
    static final String SAMPLE_DATA = "db/sample-data.sql";
    static final String SAMPLE_USER = "LOCAL01";

    private final DbProperties props;

    @Value("${auth2.properties.userProfile.webId:" + SAMPLE_USER + "}")
    private String localUser;

    @Bean
    public DataSource dataSource() {
        log.info("[DB-CONFIG] building the embedded audit database: url={}, timeZone={}. "
                + "The schema is created by the Liquibase changelog and filled from {} at every start.",
                props.getUrl(), props.getTimeZone(), SAMPLE_DATA);
        DriverManagerDataSource dataSource = new DriverManagerDataSource(props.getUrl(), props.getUsername(), "");
        dataSource.setDriverClassName(props.getDriverClassName());
        return dataSource;
    }

    @Bean
    public SpringLiquibase liquibase(DataSource dataSource) {
        SpringLiquibase liquibase = new SpringLiquibase();
        liquibase.setDataSource(dataSource);
        liquibase.setChangeLog(CHANGELOG);
        liquibase.setAnalyticsEnabled(false);
        return liquibase;
    }

    @Bean
    @DependsOn("entityManagerFactory")
    public DataSourceInitializer sampleData(DataSource dataSource) {
        DataSourceInitializer initializer = new DataSourceInitializer();
        initializer.setDataSource(dataSource);
        initializer.setDatabasePopulator(this::fill);
        return initializer;
    }

    private void fill(Connection connection) throws SQLException {
        try (Statement clock = connection.createStatement()) {
            clock.execute("SET TIME ZONE '" + ZoneId.of(props.getTimeZone()).getId() + "'");
        }
        ScriptUtils.executeSqlScript(connection, new EncodedResource(new ClassPathResource(SAMPLE_DATA), UTF_8));
        try (PreparedStatement owner = connection.prepareStatement(
                "UPDATE DIM_USER_PROFILE SET USER_LAN_ID = ? WHERE USER_LAN_ID = ?")) {
            owner.setString(1, localUser);
            owner.setString(2, SAMPLE_USER);
            owner.executeUpdate();
        }
        log.info("[DB-CONFIG] sample data loaded, the conversations of {} belong to {}", SAMPLE_USER, localUser);
    }
}
