package com.scaffold.captcha;

import com.scaffold.captcha.cache.MemoryCaptchaCache;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class CaptchaModuleTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CaptchaAutoConfiguration.class));

    @Test
    void canDisableWithoutRedisOrReplacementBeans() {
        runner.withPropertyValues("captcha.enabled=false").run(context -> assertThat(context)
                .doesNotHaveBean(CaptchaService.class).doesNotHaveBean(CaptchaCache.class)
                .doesNotHaveBean(CaptchaCodeGenerator.class).doesNotHaveBean(CaptchaImageRenderer.class));
    }

    @Test
    void memoryModeDoesNotNeedRedis() {
        runner.withPropertyValues("captcha.cache-mode=memory").run(context -> {
            assertThat(context).hasSingleBean(CaptchaService.class);
            assertThat(context.getBean(CaptchaCache.class)).isInstanceOf(MemoryCaptchaCache.class);
        });
    }

    @Test
    void eachComponentCanBeReplacedWithoutChangingDefaultMode() {
        CaptchaCache cache = new MemoryCaptchaCache();
        runner.withBean(CaptchaCache.class, () -> cache)
                .withBean(CaptchaCodeGenerator.class, () -> () -> "custom-code")
                .withBean(CaptchaImageRenderer.class, () -> code -> "rendered:" + code)
                .run(context -> {
                    assertThat(context).hasSingleBean(CaptchaCache.class)
                            .hasSingleBean(CaptchaCodeGenerator.class).hasSingleBean(CaptchaImageRenderer.class);
                    assertThat(context.getBean(CaptchaCache.class)).isSameAs(cache);
                    CaptchaService service = context.getBean(CaptchaService.class);
                    var challenge = service.generate();
                    assertThat(challenge.image()).isEqualTo("rendered:custom-code");
                    assertThat(service.verify(challenge.captchaId(), "custom-code")).isTrue();
                    assertThat(service.verify(challenge.captchaId(), "custom-code")).isFalse();
                });
    }

    @Test
    void explicitRedisModeFailsWithoutRedisInsteadOfSilentlyChangingStorage() {
        runner.withPropertyValues("captcha.cache-mode=redis")
                .run(context -> assertThat(context).hasFailed());
    }
}
