package com.scaffold.user.migration;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.scaffold.account.AccountAutoConfiguration;
import com.scaffold.account.entity.Permission;
import com.scaffold.account.entity.Role;
import com.scaffold.account.entity.User;
import com.scaffold.account.service.PermissionService;
import com.scaffold.account.service.RoleService;
import com.scaffold.account.service.UserAdminService;
import com.scaffold.account.service.UserService;
import com.scaffold.auth.AuthAutoConfiguration;
import com.scaffold.auth.AuthManager;
import com.scaffold.auth.model.LoginRequest;
import com.scaffold.user.support.ItDatabase;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ManagementMigrationTest {
    private static final String USER_LOCATION = "classpath:db/migration";
    private static final String AUDIT_LOCATION = "classpath:db/scaffold/audit";
    private static final String DICTIONARY_LOCATION = "classpath:db/scaffold/dictionary";
    private static final String ACCOUNT_LOCATION = "classpath:db/scaffold/account";
    private static final Pattern CREATE_TABLE = Pattern.compile("(?m)^CREATE TABLE IF NOT EXISTS [\\s\\S]+?^\\) ENGINE=.*?;$");
    private static final List<PublishedMigration> RELOCATED_MIGRATIONS = List.of(
            new PublishedMigration("audit", "V2__operation_log.sql",
                    "fbd703d039adfa48b998e572ea4fb9211c88851481acba7871b68fda16dd38a7"),
            new PublishedMigration("audit", "V3__login_log.sql",
                    "05a0fb95c8549050a52863fd2159ebdb4f570170348ba11eb62f02123fa15835"),
            new PublishedMigration("dictionary", "V4__dict.sql",
                    "d479c5efbdbd1e6c93293b5a56adeaf14947c3f431c018448dfee73efafc6787"));

    @Test
    void publishedScriptsAreUnchangedAndPackagedOnlyInTheirModuleLocations() throws Exception {
        for (PublishedMigration migration : RELOCATED_MIGRATIONS) {
            assertThat(getClass().getResource("/db/migration/" + migration.filename())).isNull();
            String sql = new String(migration.read(), StandardCharsets.UTF_8).replace("\r\n", "\n");
            byte[] checksum = MessageDigest.getInstance("SHA-256").digest(sql.getBytes(StandardCharsets.UTF_8));
            assertThat(HexFormat.of().formatHex(checksum)).as(migration.filename()).isEqualTo(migration.sha256());
        }
    }

    @Test
    void standaloneAccountSchemaUsesTheSameDefinitionsWithoutChangingPublishedV1() throws Exception {
        String legacy = readSql("/db/migration/V1__baseline_schema.sql");
        byte[] checksum = MessageDigest.getInstance("SHA-256").digest(legacy.getBytes(StandardCharsets.UTF_8));
        assertThat(HexFormat.of().formatHex(checksum))
                .isEqualTo("fc6b364a3930921d7f017ead4e862498c54fcc7c867abc8ec218bd9930aafdbc");
        List<String> standalone = CREATE_TABLE.matcher(readSql("/db/scaffold/account/V1__accounts.sql"))
                .results().map(MatchResult::group).toList();
        assertThat(standalone).hasSize(8).containsExactlyElementsOf(
                CREATE_TABLE.matcher(legacy).results().map(MatchResult::group).limit(8).toList());
    }

    @Test
    void freshStandaloneAccountsCanLogInAndResolvePermissionsWithAdminDisabled() throws Exception {
        assumeTrue(ItDatabase.isReachable(), "MySQL test instance is unavailable");
        String schema = "standalone_account_" + UUID.randomUUID().toString().replace("-", "");
        try (var connection = DriverManager.getConnection(ItDatabase.URL, ItDatabase.USER, ItDatabase.PASSWORD);
             var statement = connection.createStatement()) {
            statement.executeUpdate("CREATE DATABASE " + schema);
            try {
                assertThat(flyway(schema, ACCOUNT_LOCATION).migrate().migrationsExecuted).isEqualTo(1);
                var dataSource = new DriverManagerDataSource(ItDatabase.URL, ItDatabase.USER, ItDatabase.PASSWORD);
                dataSource.setCatalog(schema);
                var runner = new ApplicationContextRunner()
                        .withConfiguration(AutoConfigurations.of(MybatisPlusAutoConfiguration.class,
                                AccountAutoConfiguration.class, AuthAutoConfiguration.class,
                                DataSourceTransactionManagerAutoConfiguration.class, TransactionAutoConfiguration.class))
                        .withBean(DataSource.class, () -> dataSource)
                        .withPropertyValues("auth.jwt.secret=standalone-accounts-test-secret-at-least-32-bytes");
                var login = new LoginRequest();
                login.setUsername("fixture-account");
                login.setPassword("fixture-password");

                runner.withPropertyValues(AccountAutoConfiguration.ADMIN_ENABLED + "=true").run(context -> {
                    assertThat(context).hasSingleBean(UserAdminService.class);
                    var accounts = context.getBean(UserAdminService.class);
                    var roles = context.getBean(RoleService.class);
                    var user = new User();
                    user.setUsername(login.getUsername());
                    user.setPassword(login.getPassword());
                    accounts.create(user);
                    assertThat(user.getId()).isNotNull();
                    assertThat(user.getCreateTime()).isNotNull();
                    var role = new Role();
                    role.setCode("fixture-role");
                    role.setName("Fixture role");
                    roles.create(role);
                    var permission = new Permission();
                    permission.setCode("business:read");
                    permission.setName("Read business records");
                    permission.setType(3);
                    permission.setParentId(0L);
                    context.getBean(PermissionService.class).create(permission);
                    roles.assignPermissions(role.getId(), List.of(permission.getId()));
                    accounts.assignRoles(user.getId(), List.of(role.getId()));
                });

                runner.run(context -> {
                    assertThat(context).doesNotHaveBean(UserAdminService.class).doesNotHaveBean(RoleService.class);
                    var auth = context.getBean(AuthManager.class);
                    var user = auth.getLoginUser(auth.login(login).getToken());
                    assertThat(user.getRoles()).containsExactly("fixture-role");
                    assertThat(user.getPermissions()).containsExactly("business:read");
                    var accounts = context.getBean(UserService.class);
                    assertThat(accounts.getProfile(user.getId()).getUsername()).isEqualTo(login.getUsername());
                    accounts.changePassword(user.getId(), login.getPassword(), "replacement-password");
                    login.setPassword("replacement-password");
                    assertThat(auth.login(login).getToken()).isNotBlank();
                });
            } finally {
                statement.executeUpdate("DROP DATABASE " + schema);
            }
        }
    }

    @Test
    void existingHistoryValidatesWithoutReapplyingMigrationsOrChangingData(@TempDir Path legacyLocation) throws Exception {
        assumeTrue(ItDatabase.isReachable(), "MySQL test instance is unavailable");
        for (PublishedMigration migration : RELOCATED_MIGRATIONS) {
            Files.write(legacyLocation.resolve(migration.filename()), migration.read());
        }
        String schema = "management_upgrade_" + UUID.randomUUID().toString().replace("-", "");
        try (var connection = DriverManager.getConnection(ItDatabase.URL, ItDatabase.USER, ItDatabase.PASSWORD);
             var statement = connection.createStatement()) {
            statement.executeUpdate("CREATE DATABASE " + schema);
            try {
                Flyway oldLayout = flyway(schema, USER_LOCATION, "filesystem:" + legacyLocation);
                assertThat(oldLayout.migrate().migrationsExecuted).isEqualTo(4);
                statement.executeUpdate("INSERT INTO " + schema
                        + ".sys_dict_type (id, code, name) VALUES (1, 'legacy', 'Existing dictionary')");
                statement.executeUpdate("INSERT INTO " + schema
                        + ".sys_dict_item (id, type_id, label, value) VALUES (2, 1, 'Existing item', 'keep')");
                statement.executeUpdate("INSERT INTO " + schema
                        + ".sys_operation_log (id, module, action) VALUES (3, 'legacy', 'update')");
                statement.executeUpdate("INSERT INTO " + schema
                        + ".sys_login_log (id, username, event_type) VALUES (4, 'legacy-user', 'LOGOUT')");
                statement.executeUpdate("INSERT INTO " + schema
                        + ".`user` (id, username, password) VALUES (5, 'legacy-user', 'fixture-hash')");

                Flyway newLayout = flyway(schema, USER_LOCATION, AUDIT_LOCATION, DICTIONARY_LOCATION);
                assertThat(newLayout.validateWithResult().validationSuccessful).isTrue();
                assertThat(newLayout.migrate().migrationsExecuted).isZero();
                try (var row = statement.executeQuery("SELECT t.code, i.value FROM " + schema
                        + ".sys_dict_type t JOIN " + schema + ".sys_dict_item i ON i.type_id = t.id")) {
                    assertThat(row.next()).isTrue();
                    assertThat(row.getString(1)).isEqualTo("legacy");
                    assertThat(row.getString(2)).isEqualTo("keep");
                    assertThat(row.next()).isFalse();
                }
                assertStoredValues(statement, "SELECT module, action FROM " + schema + ".sys_operation_log",
                        "legacy", "update");
                assertStoredValues(statement, "SELECT username, event_type FROM " + schema + ".sys_login_log",
                        "legacy-user", "LOGOUT");
                assertStoredValues(statement, "SELECT username, password FROM " + schema + ".`user`",
                        "legacy-user", "fixture-hash");
                assertThat(oldLayout.validateWithResult().validationSuccessful).isTrue();
            } finally {
                statement.executeUpdate("DROP DATABASE " + schema);
            }
        }
    }

    private static String readSql(String resource) throws IOException {
        try (var sql = ManagementMigrationTest.class.getResourceAsStream(resource)) {
            assertThat(sql).as(resource).isNotNull();
            return new String(sql.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }

    private static void assertStoredValues(Statement statement, String sql, String first, String second) throws Exception {
        try (var row = statement.executeQuery(sql)) {
            assertThat(row.next()).isTrue();
            assertThat(row.getString(1)).isEqualTo(first);
            assertThat(row.getString(2)).isEqualTo(second);
            assertThat(row.next()).isFalse();
        }
    }

    private record PublishedMigration(String module, String filename, String sha256) {
        byte[] read() throws IOException {
            try (var script = getClass().getResourceAsStream("/db/scaffold/" + module + "/" + filename)) {
                assertThat(script).as(filename).isNotNull();
                return script.readAllBytes();
            }
        }
    }

    private static Flyway flyway(String schema, String... locations) {
        return Flyway.configure().dataSource(ItDatabase.URL, ItDatabase.USER, ItDatabase.PASSWORD)
                .defaultSchema(schema).schemas(schema).locations(locations).load();
    }
}
