package com.scaffold.user.security;

import com.scaffold.captcha.CaptchaService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class LoginCaptchaConfiguration {
    @Bean
    @ConditionalOnProperty(name = "captcha.enabled", havingValue = "true", matchIfMissing = true)
    LoginCaptcha requiredLoginCaptcha(CaptchaService service) {
        return new RequiredCaptcha(service);
    }

    @Bean
    @ConditionalOnProperty(name = "captcha.enabled", havingValue = "false")
    LoginCaptcha disabledLoginCaptcha() {
        return new DisabledCaptcha();
    }

    private record RequiredCaptcha(CaptchaService service) implements LoginCaptcha {
        @Override
        public LoginCaptchaChallenge challenge() {
            var challenge = service.generate();
            return new LoginCaptchaChallenge(true, challenge.captchaId(), challenge.image());
        }

        @Override
        public boolean verify(String captchaId, String captchaCode) {
            return service.verify(captchaId, captchaCode);
        }
    }

    private static final class DisabledCaptcha implements LoginCaptcha {
        @Override
        public LoginCaptchaChallenge challenge() {
            return new LoginCaptchaChallenge(false, null, null);
        }

        @Override
        public boolean verify(String captchaId, String captchaCode) {
            return true;
        }
    }
}
