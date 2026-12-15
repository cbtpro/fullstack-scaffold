package com.scaffold.user.security;

import com.scaffold.auth.AuthManager;
import com.scaffold.auth.model.LoginResult;
import com.scaffold.captcha.CaptchaChallenge;
import com.scaffold.captcha.CaptchaService;
import com.scaffold.common.api.ResultCode;
import com.scaffold.common.exception.BizException;
import com.scaffold.common.exception.GlobalExceptionHandler;
import com.scaffold.user.controller.CaptchaController;
import com.scaffold.user.controller.LoginController;
import com.scaffold.audit.log.LoginAudit;
import com.scaffold.account.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class LoginCaptchaFeatureTest {
    private static final String LOGIN = "/api/auth/login";
    private static final String CAPTCHA = "/api/auth/captcha";
    private static final String CREDENTIALS = "{\"username\":\"fixture\",\"password\":\"example\"}";

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import({LoginCaptchaConfiguration.class, LoginController.class, CaptchaController.class, GlobalExceptionHandler.class})
    static class FeatureContext {}

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withUserConfiguration(FeatureContext.class)
            .withBean(AuthManager.class, () -> mock(AuthManager.class))
            .withBean(UserService.class, () -> mock(UserService.class))
            .withBean(LoginLockoutService.class, () -> mock(LoginLockoutService.class))
            .withBean(LoginAudit.class, () -> (user, event, success, message, request) -> {});

    @Test
    void defaultRequiresCaptchaAndPreservesChallengeFields() {
        runner.withBean(CaptchaService.class, () -> {
            CaptchaService service = mock(CaptchaService.class);
            when(service.generate()).thenReturn(new CaptchaChallenge("id", "data:image/png;base64,fixture"));
            return service;
        }).run(context -> {
            var mvc = MockMvcBuilders.webAppContextSetup(context.getSourceApplicationContext()).build();
            mvc.perform(get(CAPTCHA)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.required").value(true))
                    .andExpect(jsonPath("$.data.captchaId").value("id"))
                    .andExpect(jsonPath("$.data.image").value("data:image/png;base64,fixture"));
            mvc.perform(post(LOGIN).contentType("application/json").content(CREDENTIALS))
                    .andExpect(jsonPath("$.code").value(40005));
            verifyNoInteractions(context.getBean(AuthManager.class), context.getBean(LoginLockoutService.class));
        });
    }

    @Test
    void disablingCaptchaKeepsCredentialValidationAndLockout() {
        runner.withPropertyValues("captcha.enabled=false").run(context -> {
            assertThat(context).doesNotHaveBean(CaptchaService.class);
            var mvc = MockMvcBuilders.webAppContextSetup(context.getSourceApplicationContext()).build();
            AuthManager auth = context.getBean(AuthManager.class);
            LoginLockoutService lockout = context.getBean(LoginLockoutService.class);

            mvc.perform(get(CAPTCHA)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.required").value(false))
                    .andExpect(jsonPath("$.data.captchaId").doesNotHaveJsonPath())
                    .andExpect(jsonPath("$.data.image").doesNotHaveJsonPath());
            when(auth.login(any())).thenThrow(new BizException(ResultCode.UNAUTHORIZED));
            mvc.perform(post(LOGIN).contentType("application/json").content(CREDENTIALS))
                    .andExpect(jsonPath("$.code").value(40001));
            verify(lockout).recordFailure(eq("fixture"), any());

            var result = new LoginResult();
            result.setToken("issued-token");
            doReturn(result).when(auth).login(any());
            mvc.perform(post(LOGIN).contentType("application/json").content(CREDENTIALS))
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.token").value("issued-token"));
            verify(lockout).reset("fixture");

            doThrow(new BizException(ResultCode.FORBIDDEN)).when(lockout).assertNotLocked("fixture");
            mvc.perform(post(LOGIN).contentType("application/json").content(CREDENTIALS))
                    .andExpect(jsonPath("$.code").value(40003));
            verify(auth, times(2)).login(any());
        });
    }

    @Test
    void missingRequiredServiceOrInvalidFlagCannotSilentlyDisableCaptcha() {
        runner.run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("captcha.enabled=invalid").run(context -> assertThat(context).hasFailed());
    }
}
