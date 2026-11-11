package com.scaffold.id;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class IdModuleTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SnowflakeAutoConfiguration.class));

    @Test
    void canBeDisabled() {
        runner.withPropertyValues("scaffold.id.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(SnowflakeIdGenerator.class));
    }

    @Test
    void canReplaceWorkerIdProviderWithoutChangingCore() {
        WorkerIdProvider provider = () -> 17;
        runner.withBean(WorkerIdProvider.class, () -> provider)
                .run(context -> {
                    assertThat(context).hasSingleBean(SnowflakeIdGenerator.class).hasSingleBean(WorkerIdProvider.class);
                    assertThat(context.getBean(WorkerIdProvider.class)).isSameAs(provider);
                    var generator = context.getBean(SnowflakeIdGenerator.class);
                    assertThat(generator.nextId()).isPositive();
                });
    }
}
