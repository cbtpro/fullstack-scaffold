package com.scaffold.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

import java.nio.file.Path;

@ConfigurationProperties("scaffold.storage")
public record StorageProperties(Path root, @DefaultValue("10MB") DataSize maxSize) {}
