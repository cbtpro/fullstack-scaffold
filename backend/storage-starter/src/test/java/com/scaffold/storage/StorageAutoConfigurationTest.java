package com.scaffold.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StorageAutoConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(StorageAutoConfiguration.class));

    @TempDir Path temp;

    @Test
    void doesNothingUnlessEnabled() {
        runner.run(context -> assertThat(context).doesNotHaveBean(FileStorage.class));
    }

    @Test
    void enablesLocalStorageWithConfiguredLimit() {
        runner.withPropertyValues("scaffold.storage.enabled=true", "scaffold.storage.root=" + temp,
                        "scaffold.storage.max-size=2B")
                .run(context -> {
                    assertThat(context).hasSingleBean(FileStorage.class);
                    var storage = context.getBean(FileStorage.class);
                    assertThat(storage.put(new ByteArrayInputStream(new byte[2])).size()).isEqualTo(2);
                    assertThrows(StorageLimitExceededException.class,
                            () -> storage.put(new ByteArrayInputStream(new byte[3])));
                });
    }

    @Test
    void missingRootFailsFastWhenEnabled() {
        runner.withPropertyValues("scaffold.storage.enabled=true")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().hasRootCauseMessage("scaffold.storage.root must be an absolute directory"));
    }

    @Test
    void applicationCanSupplyItsOwnStorageWithoutLocalConfiguration() throws IOException {
        FileStorage custom = new LocalFileStorage(temp, 10);
        runner.withPropertyValues("scaffold.storage.enabled=true")
                .withBean(FileStorage.class, () -> custom)
                .run(context -> assertThat(context).hasSingleBean(FileStorage.class)
                        .getBean(FileStorage.class).isSameAs(custom));
    }
}
