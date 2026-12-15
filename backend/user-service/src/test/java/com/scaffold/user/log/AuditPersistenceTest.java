package com.scaffold.user.log;

import com.scaffold.audit.dto.LoginLogQuery;
import com.scaffold.audit.dto.OperationLogQuery;
import com.scaffold.audit.entity.OperationLogRecord;
import com.scaffold.audit.log.LoginAudit;
import com.scaffold.audit.log.OperationLogRecorder;
import com.scaffold.audit.service.LoginLogService;
import com.scaffold.audit.service.OperationLogService;
import com.scaffold.common.api.PageQuery;
import com.scaffold.user.support.ItDatabase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest
@ActiveProfiles("test")
@EnabledIf("databaseReachable")
class AuditPersistenceTest {
    @Autowired
    private LoginAudit loginAudit;

    @Autowired
    private OperationLogRecorder operations;

    @Autowired
    private LoginLogService loginLogs;

    @Autowired
    private OperationLogService operationLogs;

    @Autowired
    private JdbcTemplate jdbc;

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        ItDatabase.register(registry);
    }

    static boolean databaseReachable() {
        return ItDatabase.isReachable();
    }

    @Test
    void writesAndReadsBothAuditRecordsThroughTheExtractedModule() {
        String marker = "audit-" + UUID.randomUUID();
        try {
            loginAudit.record(marker, LoginAudit.EVENT_LOGOUT, true, "test event", null);
            var operation = new OperationLogRecord();
            operation.setModule(marker);
            operation.setAction("update");
            operation.setOperatorId(42L);
            operation.setSuccess(true);
            operations.record(operation);

            var loginFilter = new LoginLogQuery();
            loginFilter.setKeyword(marker);
            var operationFilter = new OperationLogQuery();
            operationFilter.setKeyword(marker);

            await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
                var logins = loginLogs.page(new PageQuery(), loginFilter);
                assertThat(logins.getTotal()).isEqualTo(1);
                assertThat(logins.getList()).singleElement().satisfies(record -> {
                    assertThat(record.getUsername()).isEqualTo(marker);
                    assertThat(record.getEventType()).isEqualTo(LoginAudit.EVENT_LOGOUT);
                    assertThat(record.getCreateTime()).isNotNull();
                });
                var changes = operationLogs.page(new PageQuery(), operationFilter);
                assertThat(changes.getTotal()).isEqualTo(1);
                assertThat(changes.getList()).singleElement().satisfies(record -> {
                    assertThat(record.getModule()).isEqualTo(marker);
                    assertThat(record.getOperatorId()).isEqualTo(42L);
                    assertThat(record.getCreateTime()).isNotNull();
                });
            });
        } finally {
            jdbc.update("DELETE FROM sys_login_log WHERE username = ?", marker);
            jdbc.update("DELETE FROM sys_operation_log WHERE module = ?", marker);
        }
    }
}
