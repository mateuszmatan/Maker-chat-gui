package com.bbh.ta.platform.ois;

import com.bbh.ta.platform.ois.configuration.OISPassword;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.env.Environment;

/**
 * Stand-in for the BBH OIS library, used only by builds outside the BBH network (-PoutsideBbh).
 * A password entry "name" is read from the property ois.local.name (empty when it is not set).
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Import(EnableOISScanning.LocalPasswords.class)
public @interface EnableOISScanning {

    class LocalPasswords {
        @Bean
        static ConversionService conversionService(Environment environment) {
            ApplicationConversionService conversionService = new ApplicationConversionService();
            conversionService.addConverter(String.class, OISPassword.class,
                    name -> new OISPassword(environment.getProperty("ois.local." + name, "")));
            return conversionService;
        }
    }
}
