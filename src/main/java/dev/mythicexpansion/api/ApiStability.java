package dev.mythicexpansion.api;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares the binary/source stability contract of a public MythicExpansion API type or method.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface ApiStability {

    enum Level {
        /** Frozen contract guaranteed to remain backwards-compatible across minor 4.x releases. */
        STABLE,
        /** Evolving API that may change shape before promotion to {@link #STABLE}. */
        EXPERIMENTAL,
        /** Retained for backwards compatibility; check {@link #replacement()} for migration target. */
        DEPRECATED
    }

    Level level() default Level.STABLE;

    String since() default "4.0";

    String replacement() default "";
}
