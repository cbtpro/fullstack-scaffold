package com.scaffold.user.dictionary;

import com.scaffold.auth.AuthManager;
import com.scaffold.auth.model.UserInfo;
import com.scaffold.common.exception.GlobalExceptionHandler;
import com.scaffold.dictionary.DictionaryAutoConfiguration;
import com.scaffold.dictionary.controller.DictItemController;
import com.scaffold.dictionary.controller.DictTypeController;
import com.scaffold.user.controller.UserController;
import com.scaffold.account.entity.Permission;
import com.scaffold.account.entity.User;
import com.scaffold.dictionary.mapper.DictItemMapper;
import com.scaffold.dictionary.mapper.DictTypeMapper;
import com.scaffold.account.mapper.PermissionMapper;
import com.scaffold.account.mapper.RoleMapper;
import com.scaffold.dictionary.service.DictService;
import com.scaffold.account.service.UserService;
import com.scaffold.account.service.impl.RbacServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DictionaryFeatureTest {
    private static final String HEADER = "Authorization";
    private static final String TOKEN = "Bearer fixture";
    private static final long USER_ID = 42L;

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import({DictionaryMenuVisibility.class, RbacServiceImpl.class, UserController.class, GlobalExceptionHandler.class})
    static class FeatureContext {}

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DictionaryAutoConfiguration.class))
            .withUserConfiguration(FeatureContext.class)
            .withBean(DictTypeMapper.class, () -> mock(DictTypeMapper.class))
            .withBean(DictItemMapper.class, () -> mock(DictItemMapper.class))
            .withBean(RoleMapper.class, () -> mock(RoleMapper.class))
            .withBean(PermissionMapper.class, DictionaryFeatureTest::permissions)
            .withBean(AuthManager.class, DictionaryFeatureTest::authenticatedUser)
            .withBean(UserService.class, DictionaryFeatureTest::users);

    @Test
    void enabledByDefaultPreservesDictionaryRoutesAndMenus() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(DictService.class);
            var mvc = MockMvcBuilders.webAppContextSetup(context.getSourceApplicationContext()).build();
            mvc.perform(get("/api/dict-type/all"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0));
            mvc.perform(get("/api/dict-item/by-code/example"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(0));
            mvc.perform(get("/api/user/menus").header(HEADER, TOKEN))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[*].path").value(
                            org.hamcrest.Matchers.containsInAnyOrder("/dict", "/dict", "/user")));
        });
    }

    @Test
    void disablingDictionaryRemovesRoutesAndMenuButKeepsProfile() {
        runner.withPropertyValues(DictionaryAutoConfiguration.ENABLED_PROPERTY + "=false").run(context -> {
            assertThat(context).doesNotHaveBean(DictService.class)
                    .doesNotHaveBean(DictTypeController.class).doesNotHaveBean(DictItemController.class);
            var mvc = MockMvcBuilders.webAppContextSetup(context.getSourceApplicationContext()).build();
            mvc.perform(get("/api/dict-type/all")).andExpect(status().isNotFound());
            mvc.perform(get("/api/dict-item/by-code/example")).andExpect(status().isNotFound());
            mvc.perform(get("/api/user/menus").header(HEADER, TOKEN))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1))
                    .andExpect(jsonPath("$.data[0].path").value("/user"));
            mvc.perform(get("/api/user/profile").header(HEADER, TOKEN))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.username").value("fixture"));
        });
    }

    @Test
    void rejectsInvalidFlagInsteadOfStartingWithInconsistentRoutesAndMenus() {
        runner.withPropertyValues(DictionaryAutoConfiguration.ENABLED_PROPERTY + "=tru")
                .run(context -> assertThat(context).hasFailed().getFailure()
                        .hasRootCauseMessage(DictionaryAutoConfiguration.ENABLED_PROPERTY + " must be true or false"));
    }

    private static PermissionMapper permissions() {
        PermissionMapper mapper = mock(PermissionMapper.class);
        when(mapper.selectMenusByUserId(USER_ID)).thenReturn(List.of(
                menu(1L, "menu:dict", "/dict"),
                menu(2L, "custom:lookup", "/dict"),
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

    private static AuthManager authenticatedUser() {
        AuthManager auth = mock(AuthManager.class);
        var info = new UserInfo();
        info.setId(USER_ID);
        when(auth.getTokenHeaderName()).thenReturn(HEADER);
        when(auth.parseToken(TOKEN)).thenReturn("fixture");
        when(auth.getLoginUser("fixture")).thenReturn(info);
        return auth;
    }

    private static UserService users() {
        UserService users = mock(UserService.class);
        var user = new User();
        user.setId(USER_ID);
        user.setUsername("fixture");
        when(users.getProfile(USER_ID)).thenReturn(user);
        return users;
    }
}
