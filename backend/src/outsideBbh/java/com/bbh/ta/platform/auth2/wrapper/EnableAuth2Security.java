package com.bbh.ta.platform.auth2.wrapper;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.context.annotation.Import;

/** Stand-in for the BBH Auth2 wrapper, used only by builds outside the BBH network (-PoutsideBbh). */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Import({Auth2SecurityFilterChain.class, SecurityContextAccessor.class})
public @interface EnableAuth2Security {
}
