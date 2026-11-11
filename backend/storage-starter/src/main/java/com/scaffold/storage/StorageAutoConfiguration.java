package com.scaffold.storage;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import java.io.IOException;

@AutoConfiguration
@EnableConfigurationProperties(StorageProperties.class)
@ConditionalOnProperty(prefix = "scaffold.storage", name = "enabled", havingValue = "true")
public class StorageAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean(FileStorage.class)
    FileStorage localFileStorage(StorageProperties properties) throws IOException {
        return new LocalFileStorage(properties.root(), properties.maxSize().toBytes());
    }
}
