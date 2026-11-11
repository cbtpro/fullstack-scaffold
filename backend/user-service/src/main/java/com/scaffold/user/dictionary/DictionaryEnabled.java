package com.scaffold.user.dictionary;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Single activation rule for the dictionary HTTP and service layers. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ConditionalOnProperty(name = DictionaryEnabled.PROPERTY, havingValue = "true", matchIfMissing = true)
public @interface DictionaryEnabled {
    String PROPERTY = "scaffold.management.dictionary.enabled";
}
