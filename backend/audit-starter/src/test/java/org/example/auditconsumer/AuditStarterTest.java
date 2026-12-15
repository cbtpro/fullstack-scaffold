package org.example.auditconsumer;

import com.scaffold.audit.controller.LoginLogController;
import com.scaffold.audit.controller.OperationLogController;
import com.scaffold.audit.entity.OperationLogRecord;
import com.scaffold.audit.log.AuditAutoConfiguration;
import com.scaffold.audit.log.LoginAudit;
import com.scaffold.audit.log.LoginLogRecorder;
import com.scaffold.audit.mapper.LoginLogMapper;
import com.scaffold.audit.mapper.OperationLogMapper;
import com.scaffold.auth.AuthManager;
import com.scaffold.auth.AuthUserLoader;
import com.scaffold.auth.model.LoginRequest;
import com.scaffold.auth.model.LoginUser;
import com.scaffold.common.log.OperationLog;
import jakarta.servlet.Filter;
import org.apache.ibatis.annotations.Mapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.util.Map;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuditStarterTest {
    private static final String PASSWORD = "fixture-password";

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import(ConsumerController.class)
    static class ConsumerApplication {
        @Bean
        AuthUserLoader users(PasswordEncoder encoder) {
            String encodedPassword = encoder.encode(PASSWORD);
            return name -> {
                var user = new LoginUser();
                user.setId(42L);
                user.setUsername(name);
                user.setPassword(encodedPassword);
                return user;
            };
        }
    }

    @RestController
    static class ConsumerController {
        @PostMapping("/fixture")
        @OperationLog(module = "fixture", action = "update")
        public String update(@RequestBody Map<String, String> data) {
            return data.get("name");
        }
    }

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withUserConfiguration(ConsumerApplication.class)
            .withPropertyValues("auth.jwt.secret=audit-consumer-test-secret-with-more-than-32-bytes")
            .withBean(DataSource.class, DriverManagerDataSource::new);

    @Test
    void discoversAuditAndHostMappersWithoutReplacingTheHostExecutor() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(ConsumerMapper.class).hasSingleBean(LoginLogMapper.class)
                    .hasSingleBean(OperationLogMapper.class).hasSingleBean(LoginLogController.class)
                    .hasSingleBean(OperationLogController.class).hasSingleBean(Executor.class);
            assertThat(context.getBean(LoginAudit.class)).isInstanceOf(LoginLogRecorder.class);
        });
    }

    @Test
    void protectsQueriesAndAuditsAnAuthenticatedOperationWithRedactedParameters() {
        runner.withBean(OperationLogMapper.class, () -> mock(OperationLogMapper.class)).run(context -> {
            var mvc = MockMvcBuilders.webAppContextSetup(context.getSourceApplicationContext())
                    .addFilters(context.getBean("springSecurityFilterChain", Filter.class))
                    .build();
            mvc.perform(get("/api/login-log/list")).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/operation-log/list")).andExpect(status().isUnauthorized());

            var login = new LoginRequest();
            login.setUsername("fixture-user");
            login.setPassword(PASSWORD);
            String header = "Bearer " + context.getBean(AuthManager.class).login(login).getToken();
            mvc.perform(get("/api/login-log/list").header("Authorization", header))
                    .andExpect(jsonPath("$.code").value(40003));
            mvc.perform(get("/api/operation-log/list").header("Authorization", header))
                    .andExpect(jsonPath("$.code").value(40003));
            mvc.perform(post("/fixture").header("Authorization", header)
                            .header("X-User-Id", "99").header("X-Username", "untrusted-user")
                            .contentType("application/json")
                            .content("{\"name\":\"updated\",\"password\":\"example-secret\"}"))
                    .andExpect(status().isOk());

            var record = ArgumentCaptor.forClass(OperationLogRecord.class);
            verify(context.getBean(OperationLogMapper.class), timeout(2000)).insert(record.capture());
            assertThat(record.getValue().getOperatorId()).isEqualTo(42L);
            assertThat(record.getValue().getOperatorName()).isEqualTo("fixture-user");
            assertThat(record.getValue().getParams()).contains("\"password\":\"***\"")
                    .doesNotContain("example-secret");
        });
    }

    @Test
    void disablesOnlyAuditBeans() {
        runner.withPropertyValues(AuditAutoConfiguration.ENABLED_PROPERTY + "=false").run(context -> {
            assertThat(context).hasSingleBean(LoginAudit.class).hasSingleBean(ConsumerMapper.class)
                    .doesNotHaveBean(LoginLogMapper.class).doesNotHaveBean(OperationLogMapper.class)
                    .doesNotHaveBean(LoginLogController.class).doesNotHaveBean(OperationLogController.class)
                    .doesNotHaveBean("auditLogExecutor");
        });
    }
}

@Mapper
interface ConsumerMapper {
}
