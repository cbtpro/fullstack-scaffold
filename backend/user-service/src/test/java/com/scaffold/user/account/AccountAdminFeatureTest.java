package com.scaffold.user.account;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.scaffold.account.AccountAutoConfiguration;
import com.scaffold.auth.AuthManager;
import com.scaffold.auth.model.LoginResult;
import com.scaffold.auth.model.UserInfo;
import com.scaffold.common.exception.GlobalExceptionHandler;
import com.scaffold.user.controller.LoginController;
import com.scaffold.account.controller.PermissionController;
import com.scaffold.account.controller.PermissionGroupController;
import com.scaffold.account.controller.RoleController;
import com.scaffold.account.controller.UserAdminController;
import com.scaffold.user.controller.UserController;
import com.scaffold.account.dto.ProfileUpdateRequest;
import com.scaffold.account.entity.Permission;
import com.scaffold.account.entity.Role;
import com.scaffold.account.entity.User;
import com.scaffold.audit.log.LoginAudit;
import com.scaffold.account.mapper.PermissionMapper;
import com.scaffold.account.mapper.RoleMapper;
import com.scaffold.user.security.LoginCaptcha;
import com.scaffold.user.security.LoginLockoutService;
import com.scaffold.account.service.RbacService;
import com.scaffold.account.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import javax.sql.DataSource;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AccountAdminFeatureTest {
    private static final String HEADER = "Authorization";
    private static final String TOKEN = "Bearer fixture";
    private static final long USER_ID = 42L;

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import({UserController.class, LoginController.class, AccountAdminMenuVisibility.class, GlobalExceptionHandler.class})
    static class FeatureContext {}

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MybatisPlusAutoConfiguration.class, AccountAutoConfiguration.class))
            .withUserConfiguration(FeatureContext.class)
            .withBean(DataSource.class, DriverManagerDataSource::new)
            .withBean(PasswordEncoder.class, BCryptPasswordEncoder::new)
            .withBean(AuthManager.class, AccountAdminFeatureTest::auth)
            .withBean(UserService.class, AccountAdminFeatureTest::users)
            .withBean(PermissionMapper.class, AccountAdminFeatureTest::permissions)
            .withBean(RoleMapper.class, AccountAdminFeatureTest::roles)
            .withBean(LoginAudit.class, () -> mock(LoginAudit.class))
            .withBean(LoginLockoutService.class, () -> mock(LoginLockoutService.class))
            .withBean(LoginCaptcha.class, () -> {
                LoginCaptcha captcha = mock(LoginCaptcha.class);
                when(captcha.verify("challenge", "code")).thenReturn(true);
                return captcha;
            });

    @Test
    void scaffoldDeploymentKeepsAdministrationRoutesAndMenusWhenEnabled() {
        runner.withPropertyValues(AccountAutoConfiguration.ADMIN_ENABLED + "=true").run(context -> {
            assertThat(context).hasSingleBean(UserAdminController.class).hasSingleBean(RoleController.class)
                    .hasSingleBean(PermissionController.class).hasSingleBean(PermissionGroupController.class);
            var mvc = MockMvcBuilders.webAppContextSetup(context.getSourceApplicationContext()).build();
            mvc.perform(get("/api/user/menus").header(HEADER, TOKEN))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(5));
        });
    }

    @Test
    void disablingAdministrationRemovesItsRoutesAndMenusWhileKeepingLoginProfileAndRbac() {
        runner.withPropertyValues(AccountAutoConfiguration.ADMIN_ENABLED + "=false").run(context -> {
            assertThat(context).doesNotHaveBean(UserAdminController.class).doesNotHaveBean(RoleController.class)
                    .doesNotHaveBean(PermissionController.class).doesNotHaveBean(PermissionGroupController.class);
            var mvc = MockMvcBuilders.webAppContextSetup(context.getSourceApplicationContext()).build();
            mvc.perform(get("/api/user/list").header(HEADER, TOKEN)).andExpect(status().isNotFound());
            mvc.perform(put("/api/user/42/password/reset").header(HEADER, TOKEN)).andExpect(status().isNotFound());
            mvc.perform(get("/api/role/all").header(HEADER, TOKEN)).andExpect(status().isNotFound());
            mvc.perform(get("/api/permission/list").header(HEADER, TOKEN)).andExpect(status().isNotFound());
            mvc.perform(get("/api/permission-group/all").header(HEADER, TOKEN)).andExpect(status().isNotFound());
            mvc.perform(post("/api/auth/login").contentType("application/json").content("""
                            {"username":"fixture","password":"example","captchaId":"challenge","captchaCode":"code"}
                            """))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.token").value("issued-token"));
            mvc.perform(get("/api/user/info").header(HEADER, TOKEN))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.username").value("fixture"));
            mvc.perform(get("/api/user/profile").header(HEADER, TOKEN))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.username").value("fixture"));
            mvc.perform(put("/api/user/profile").header(HEADER, TOKEN).contentType("application/json")
                            .content("{\"nickname\":\"Updated\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0));
            verify(context.getBean(UserService.class)).updateProfile(
                    USER_ID, new ProfileUpdateRequest("Updated", null, null));
            mvc.perform(post("/api/auth/password").header(HEADER, TOKEN).contentType("application/json")
                            .content("""
                                    {"oldPassword":"previous","newPassword":"replacement"}
                                    """))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0));
            verify(context.getBean(UserService.class)).changePassword(USER_ID, "previous", "replacement");
            mvc.perform(get("/api/user/menus").header(HEADER, TOKEN))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1))
                    .andExpect(jsonPath("$.data[0].path").value("/device"));

            var rbac = context.getBean(RbacService.class);
            assertThat(rbac.listRoleCodesByUserId(USER_ID)).containsExactly("fixture-role");
            assertThat(rbac.listPermissionCodesByUserId(USER_ID)).containsExactly("menu:user", "business:read");
        });
    }

    @Test
    void rejectsInvalidConfiguration() {
        runner.withPropertyValues(AccountAutoConfiguration.ADMIN_ENABLED + "=tru")
                .run(context -> assertThat(context).hasFailed().getFailure()
                        .hasRootCauseMessage(AccountAutoConfiguration.ADMIN_ENABLED + " must be true or false"));
    }

    private static AuthManager auth() {
        AuthManager auth = mock(AuthManager.class);
        var info = new UserInfo();
        info.setId(USER_ID);
        info.setUsername("fixture");
        when(auth.getTokenHeaderName()).thenReturn(HEADER);
        when(auth.parseToken(TOKEN)).thenReturn("fixture");
        when(auth.getLoginUser("fixture")).thenReturn(info);
        var result = new LoginResult();
        result.setToken("issued-token");
        when(auth.login(any())).thenReturn(result);
        return auth;
    }

    private static UserService users() {
        UserService service = mock(UserService.class);
        var user = new User();
        user.setId(USER_ID);
        user.setUsername("fixture");
        when(service.getProfile(USER_ID)).thenReturn(user);
        when(service.updateProfile(any(), any())).thenReturn(user);
        return service;
    }

    private static RoleMapper roles() {
        RoleMapper mapper = mock(RoleMapper.class);
        var role = new Role();
        role.setCode("fixture-role");
        when(mapper.selectByUserId(USER_ID)).thenReturn(List.of(role));
        return mapper;
    }

    private static PermissionMapper permissions() {
        PermissionMapper mapper = mock(PermissionMapper.class);
        Permission userMenu = permission(1L, "menu:user", null);
        when(mapper.selectByUserId(USER_ID)).thenReturn(List.of(userMenu, permission(6L, "business:read", null)));
        when(mapper.selectMenusByUserId(USER_ID)).thenReturn(List.of(
                userMenu,
                permission(2L, "menu:role", "/role"),
                permission(3L, "custom:permission", "/permission"),
                permission(4L, "menu:permission-group", "/permission-group"),
                permission(5L, "menu:device", "/device")));
        return mapper;
    }

    private static Permission permission(long id, String code, String path) {
        var permission = new Permission();
        permission.setId(id);
        permission.setCode(code);
        permission.setName(code);
        permission.setPath(path);
        return permission;
    }
}
