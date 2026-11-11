package com.scaffold.user.log;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.auth.AuthManager;
import com.scaffold.auth.AuthProperties;
import com.scaffold.auth.model.LoginResult;
import com.scaffold.auth.model.UserInfo;
import com.scaffold.captcha.CaptchaService;
import com.scaffold.common.api.ResultCode;
import com.scaffold.common.exception.BizException;
import com.scaffold.common.exception.GlobalExceptionHandler;
import com.scaffold.user.controller.LoginController;
import com.scaffold.user.controller.LoginLogController;
import com.scaffold.user.controller.OperationLogController;
import com.scaffold.user.controller.UserController;
import com.scaffold.user.entity.Permission;
import com.scaffold.user.mapper.LoginLogMapper;
import com.scaffold.user.mapper.OperationLogMapper;
import com.scaffold.user.mapper.PermissionMapper;
import com.scaffold.user.mapper.RoleMapper;
import com.scaffold.user.security.LoginLockoutService;
import com.scaffold.user.security.LoginCaptchaConfiguration;
import com.scaffold.user.service.UserService;
import com.scaffold.user.service.impl.LoginLogServiceImpl;
import com.scaffold.user.service.impl.OperationLogServiceImpl;
import com.scaffold.user.service.impl.RbacServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuditFeatureTest {
    private static final String TOKEN = "Bearer fixture";
    private static final String LOGIN_BODY = """
            {"username":"fixture","password":"example","captchaId":"captcha","captchaCode":"code"}
            """;

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import({AuditAsyncConfig.class, LoginLogRecorder.class, DisabledLoginAudit.class,
            OperationLogAspect.class, OperationLogRecorder.class, AuditMenuVisibility.class,
            LoginLogServiceImpl.class, OperationLogServiceImpl.class,
            LoginLogController.class, OperationLogController.class,
            LoginController.class, LoginCaptchaConfiguration.class, UserController.class,
            RbacServiceImpl.class, GlobalExceptionHandler.class})
    static class FeatureContext {}

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withUserConfiguration(FeatureContext.class)
            .withBean(LoginLogMapper.class, () -> mock(LoginLogMapper.class))
            .withBean(OperationLogMapper.class, () -> mock(OperationLogMapper.class))
            .withBean(RoleMapper.class, () -> mock(RoleMapper.class))
            .withBean(PermissionMapper.class, AuditFeatureTest::permissions)
            .withBean(AuthManager.class, AuditFeatureTest::auth)
            .withBean(UserService.class, () -> mock(UserService.class))
            .withBean(CaptchaService.class, AuditFeatureTest::captcha)
            .withBean(LoginLockoutService.class, () -> mock(LoginLockoutService.class))
            .withBean(AuthProperties.class, AuthProperties::new)
            .withBean(ObjectMapper.class, ObjectMapper::new);

    @Test
    void defaultKeepsAuditCaptureAndQueryRoutes() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(LoginAudit.class).hasSingleBean(OperationLogAspect.class)
                    .hasBean("auditLogExecutor");
            assertThat(context.getBean(LoginAudit.class)).isInstanceOf(LoginLogRecorder.class);
            var mappings = context.getBean(RequestMappingHandlerMapping.class).getHandlerMethods().keySet();
            assertThat(mappings).anyMatch(mapping -> mapping.getPatternValues().contains("/api/login-log/list"));
            assertThat(mappings).anyMatch(mapping -> mapping.getPatternValues().contains("/api/operation-log/list"));
        });
    }

    @Test
    void disablingAuditLeavesLoginLogoutCaptchaAndLockoutInPlace() {
        runner.withPropertyValues(AuditEnabled.PROPERTY + "=false").run(context -> {
            assertThat(context).hasSingleBean(LoginAudit.class).doesNotHaveBean(OperationLogAspect.class)
                    .doesNotHaveBean(LoginLogRecorder.class).doesNotHaveBean(OperationLogRecorder.class)
                    .doesNotHaveBean("auditLogExecutor");
            var mvc = MockMvcBuilders.webAppContextSetup(context.getSourceApplicationContext()).build();
            mvc.perform(get("/api/login-log/list")).andExpect(status().isNotFound());
            mvc.perform(get("/api/operation-log/list")).andExpect(status().isNotFound());
            mvc.perform(get("/api/user/menus").header("Authorization", TOKEN))
                    .andExpect(jsonPath("$.data.length()").value(1))
                    .andExpect(jsonPath("$.data[0].path").value("/user"));
            mvc.perform(post("/api/auth/login").contentType("application/json").content(LOGIN_BODY))
                    .andExpect(jsonPath("$.code").value(0))
                    .andExpect(jsonPath("$.data.token").value("issued-token"));
            mvc.perform(post("/api/auth/login").contentType("application/json")
                            .content(LOGIN_BODY.replace("\"code\"", "\"wrong\"")))
                    .andExpect(jsonPath("$.code").value(40005));
            LoginLockoutService lockout = context.getBean(LoginLockoutService.class);
            doThrow(new BizException(ResultCode.FORBIDDEN)).when(lockout).assertNotLocked("fixture");
            mvc.perform(post("/api/auth/login").contentType("application/json").content(LOGIN_BODY))
                    .andExpect(jsonPath("$.code").value(40003));
            mvc.perform(post("/api/auth/logout").header("Authorization", TOKEN))
                    .andExpect(jsonPath("$.code").value(0));
            verify(context.getBean(AuthManager.class)).login(any());
            verify(context.getBean(AuthManager.class)).logout("fixture");
            verify(lockout, times(2)).assertNotLocked("fixture");
            verify(lockout).reset("fixture");
            verifyNoInteractions(context.getBean(LoginLogMapper.class), context.getBean(OperationLogMapper.class));
        });
    }

    private static AuthManager auth() {
        AuthManager auth = mock(AuthManager.class);
        var info = new UserInfo();
        info.setId(42L);
        info.setUsername("fixture");
        when(auth.getTokenHeaderName()).thenReturn("Authorization");
        when(auth.parseToken(TOKEN)).thenReturn("fixture");
        when(auth.getLoginUser("fixture")).thenReturn(info);
        var result = new LoginResult();
        result.setToken("issued-token");
        when(auth.login(any())).thenReturn(result);
        return auth;
    }

    private static CaptchaService captcha() {
        CaptchaService service = mock(CaptchaService.class);
        when(service.verify("captcha", "code")).thenReturn(true);
        return service;
    }

    private static PermissionMapper permissions() {
        PermissionMapper mapper = mock(PermissionMapper.class);
        when(mapper.selectMenusByUserId(42L)).thenReturn(List.of(
                menu(1L, "menu:login-log", "/login-log"),
                menu(2L, "custom:audit", "/operation-log"),
                menu(3L, "menu:user", "/user")));
        return mapper;
    }

    private static Permission menu(long id, String code, String path) {
        var permission = new Permission();
        permission.setId(id);
        permission.setCode(code);
        permission.setName(code);
        permission.setPath(path);
        return permission;
    }
}
