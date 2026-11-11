package com.scaffold.user.log;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Shared activation rule for audit capture, persistence and queries. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ConditionalOnProperty(name = AuditEnabled.PROPERTY, havingValue = "true", matchIfMissing = true)
public @interface AuditEnabled {
    String PROPERTY = "scaffold.management.audit.enabled";
}
