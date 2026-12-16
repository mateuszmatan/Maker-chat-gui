package com.bbh.itss.makerchat.config.db;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

import javax.sql.DataSource;
import java.util.Properties;

@Slf4j
@Configuration
@RequiredArgsConstructor
@EnableTransactionManagement
@EnableJpaRepositories(basePackages = "com.bbh.itss.makerchat.repository")
public class JpaConfig {

    private final DbProperties props;

    @Bean
    public LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource dataSource) {
        LocalContainerEntityManagerFactoryBean em = new LocalContainerEntityManagerFactoryBean();

        em.setDataSource(dataSource);
        em.setPackagesToScan("com.bbh.itss.makerchat.entity");

        HibernateJpaVendorAdapter vendorAdapter = new HibernateJpaVendorAdapter();
        em.setJpaVendorAdapter(vendorAdapter);

        Properties jpaProps = jpaProperties();
        em.setJpaProperties(jpaProps);
        log.info("[JPA-CONFIG] entityManagerFactory created, packagesToScan=com.bbh.itss.makerchat.entity, jpaProperties={}", jpaProps);

        return em;
    }

    @Bean
    public JpaTransactionManager transactionManager(
            LocalContainerEntityManagerFactoryBean emf) {

        JpaTransactionManager txManager = new JpaTransactionManager();
        txManager.setEntityManagerFactory(emf.getObject());

        return txManager;
    }

    private Properties jpaProperties() {
        Properties jpaProps = new Properties();

        jpaProps.put("hibernate.show_sql", props.getShowSql());
        jpaProps.put("hibernate.jdbc.time_zone", props.getTimeZone());

        jpaProps.put("hibernate.format_sql", "true");
        jpaProps.put("hibernate.use_sql_comments", "true");
        if (props.isEmbedded()) {
            jpaProps.put("hibernate.hbm2ddl.auto", "validate");
        }

        return jpaProps;
    }
}
