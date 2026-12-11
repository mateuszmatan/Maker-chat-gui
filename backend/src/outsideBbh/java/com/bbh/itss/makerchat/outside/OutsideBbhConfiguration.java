package com.bbh.itss.makerchat.outside;

import com.bbh.itss.makerchat.dlp.token.TokenizationDictionaryRegistry;
import java.util.Set;
import java.util.function.Supplier;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
@Profile("outside")
public class OutsideBbhConfiguration {

    @Bean
    static BeanDefinitionRegistryPostProcessor replaceBeansThatNeedTheBbhNetwork() {
        return registry -> {
            replace(registry, "aiLabWebClient", WebClient.class, WebClient::create);
            replace(registry, "tokenizationDictionaryRegistry", TokenizationDictionaryRegistry.class,
                    () -> new TokenizationDictionaryRegistry(Set.of()));
        };
    }

    @Bean
    static BeanPostProcessor createAuditSchemaFromEntities() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessBeforeInitialization(Object bean, String beanName) {
                if (bean instanceof LocalContainerEntityManagerFactoryBean entityManagerFactory) {
                    entityManagerFactory.getJpaPropertyMap().put("hibernate.hbm2ddl.auto", "create");
                }
                return bean;
            }
        };
    }

    @Bean
    RestTemplate oAuth2RestTemplate() {
        return new RestTemplate();
    }

    private static <T> void replace(BeanDefinitionRegistry registry, String beanName, Class<T> type, Supplier<T> supplier) {
        registry.removeBeanDefinition(beanName);
        registry.registerBeanDefinition(beanName, BeanDefinitionBuilder.genericBeanDefinition(type, supplier).getBeanDefinition());
    }
}
