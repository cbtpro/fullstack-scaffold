package org.example.accountconsumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.account.AccountAutoConfiguration;
import com.scaffold.account.controller.UserAdminController;
import com.scaffold.account.entity.User;
import com.scaffold.account.mapper.UserMapper;
import com.scaffold.account.service.RbacService;
import com.scaffold.account.service.UserAdminService;
import com.scaffold.account.service.UserService;
import com.scaffold.auth.AuthManager;
import com.scaffold.auth.AuthUserLoader;
import com.scaffold.auth.model.LoginRequest;
import com.scaffold.auth.model.LoginUser;
import jakarta.servlet.Filter;
import org.apache.ibatis.annotations.Mapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AccountStarterTest {

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class ConsumerApplication {
    }

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withUserConfiguration(ConsumerApplication.class)
            .withPropertyValues("auth.jwt.secret=account-consumer-test-secret-with-more-than-32-bytes")
            .withBean(DataSource.class, DriverManagerDataSource::new);

    @Test
    void discoversBothSetsOfMappersAndKeepsAdministrationDisabledByDefault() {
        runner.run(context -> assertThat(context).hasSingleBean(ConsumerMapper.class).hasSingleBean(UserMapper.class)
                .hasSingleBean(UserService.class).hasSingleBean(RbacService.class).hasSingleBean(AuthUserLoader.class)
                .doesNotHaveBean(UserAdminService.class).doesNotHaveBean(UserAdminController.class));
    }

    @Test
    void enablesAdministrationAndHonorsTheHostsIdentityProviderAndPermissions() {
        String password = "test-pass";
        String hash = new BCryptPasswordEncoder().encode(password);
        AuthUserLoader hostAccounts = username -> {
            var user = new LoginUser();
            user.setId(42L);
            user.setUsername(username);
            user.setPassword(hash);
            return user;
        };
        runner.withPropertyValues(AccountAutoConfiguration.ADMIN_ENABLED + "=true")
                .withBean(AuthUserLoader.class, () -> hostAccounts)
                .run(context -> {
                    assertThat(context).hasSingleBean(UserAdminController.class).hasSingleBean(UserAdminService.class)
                            .hasSingleBean(AuthUserLoader.class);
                    assertThat(context.getBean(AuthUserLoader.class)).isSameAs(hostAccounts);
                    var mvc = MockMvcBuilders.webAppContextSetup(context.getSourceApplicationContext())
                            .addFilters(context.getBean("springSecurityFilterChain", Filter.class))
                            .build();
                    mvc.perform(get("/api/user/list")).andExpect(status().isUnauthorized());

                    var login = new LoginRequest();
                    login.setUsername("fixture");
                    login.setPassword(password);
                    String token = context.getBean(AuthManager.class).login(login).getToken();
                    mvc.perform(get("/api/user/list").header("Authorization", "Bearer " + token))
                            .andExpect(jsonPath("$.code").value(40003));
                    mvc.perform(get("/api/user/42").header("Authorization", "Bearer " + token))
                            .andExpect(jsonPath("$.code").value(40003));
                });
    }

    @Test
    void acceptsPasswordInputWithoutSerializingIt() throws Exception {
        var json = new ObjectMapper();
        User user = json.readValue("{\"username\":\"fixture\",\"password\":\"provided\"}", User.class);
        assertThat(user.getPassword()).isEqualTo("provided");
        assertThat(json.writeValueAsString(user)).doesNotContain("password", "provided");
    }
}

@Mapper
interface ConsumerMapper {
}
