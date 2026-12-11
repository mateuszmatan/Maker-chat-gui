package com.bbh.ta.platform.monitoring.splunk;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.context.annotation.Import;

/** Stand-in for the BBH Splunk library, used only by builds outside the BBH network (-PoutsideBbh). */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Import(SplunkLogger.class)
public @interface EnableSplunkMonitoring {
}
