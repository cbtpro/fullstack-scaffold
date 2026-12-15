# 模块启用、关闭与替换

目标是让目标项目只带入需要的模块。初始化器的 `--modules` 控制依赖和源码是否进入生成结果；配置开关控制已引入模块是否装配。两者不是同一件事。

| 模块 | 启用与外部依赖 | 关闭方式 | 替换入口 |
| --- | --- | --- | --- |
| common | MVC 应用复用响应、分页与 JSON；不要求数据库 | 初始化器的基础契约，目前不提供整体关闭开关 | 自定义异常处理可继承默认处理器并注册 Bean；改变公共 JSON 规则前需要做契约回归 |
| auth | 选装；默认 JWT，启动必须提供共享密钥；Sa-Token 是另一种接入模式 | 新项目不选 auth 即不带入；不提供运行中关闭鉴权的开关 | 签发端提供 AuthUserLoader 替换账号来源、PasswordEncoder 替换密码策略、LoginTokenEnhancer 扩展登录；JWT 资源服务无需账号加载器 |
| captcha | 选装；生成项目使用 memory，无需 Redis；redis 模式需 StringRedisTemplate | captcha.enabled=false；生成项目的验证码控制器也随之退出 | 自定义 CaptchaCodeGenerator、CaptchaImageRenderer、CaptchaCache 或 CaptchaService Bean |
| id | 选装；默认固定 worker ID，不要求数据库 | scaffold.id.enabled=false；业务方若依赖发号器，也要关闭对应业务适配或提供替代实现 | Clock、WorkerIdProvider、TimestampBookkeeper、SnowflakeIdGenerator；JDBC/MyBatis/Actuator 适配只在存在对应组件时启用 |
| storage | 选装且默认关闭；显式配置本地绝对目录 | scaffold.storage.enabled=false | 应用提供 FileStorage Bean，本地实现自动退让 |

注意：

- 不承诺给所有模块加一个相同的开关。鉴权关闭会改变安全边界；基础契约关闭会影响所有调用方。需要不同策略时，优先在初始化阶段选择合适依赖。
- 新生成项目关闭验证码后不注册示例验证码路由。现有 user-service 保留登录挑战接口，通过显式状态通知双端，见下文。
- 生成项目选装 id 时，示例记录会注入发号器。直接关闭 id 而保留这一业务适配会启动失败，这是依赖缺失；不要使用静默降级生成另一类 ID。
- 账号、字典和审计可分别引入并配置。初始化器生成的项目独立于现有管理后台。

## 账号管理

### 独立应用接入

使用同版本 Starter 父 POM 的应用可以声明 `com.scaffold:account-starter`。模块提供 MyBatis-Plus 账号存储、本人资料和改密服务、角色权限读取及默认 `AuthUserLoader`。应用可提供自己的 `AuthUserLoader` 作为鉴权来源。自有账号来源与账号管理维护的表是否同步，由宿主决定。登录流程、设备管理和菜单输出由宿主接入。

配置 MySQL 数据源和 JDBC 驱动。独立新库使用 Flyway 时，声明 `flyway-core`、`flyway-mysql`，并在 `spring.flyway.locations` 中包含 `classpath:db/scaffold/account`。此目录的 V1 只建账号、角色、权限、权限组及四张关联表。与宿主共用迁移历史时为账号保留 V1。已有 V1 的宿主可采用独立 schema 和迁移历史，或在自己的迁移序列中编排等价的建表步骤。模块使用宿主配置的 MyBatis-Plus 主键生成器，未配置时使用 MyBatis-Plus 默认实现。

独立接入时后台维护默认关闭。Servlet 应用设置 `scaffold.management.account-admin.enabled=true` 后注册用户、角色、权限和权限组的管理服务与接口。账号迁移只建表，首个管理账号和权限由宿主按部署流程初始化。宿主提供 MyBatis-Plus 拦截器或字段填充器时，应保留分页插件以及账号创建时间、更新时间和逻辑删除标记的填充。

### 现有 user-service 升级

现有部署继续默认启用账号管理，可设置 `ACCOUNT_ADMIN_ENABLED=false` 或 `scaffold.management.account-admin.enabled=false`，在下次启动时撤下管理接口和双端菜单。登录、本人资料、本人改密、设备管理及角色权限读取继续运行。Docker 环境文件更新后，用 Maven 更新 user-service。详见 [Docker 单模块部署](DOCKER.md#单模块)。

原有 `V1__baseline_schema.sql` 与 `flyway_schema_history` 继续负责存量库。该 V1 同时包含设备和发号等表，保持原样。现有 user-service 的迁移位置维持当前配置，独立账号 V1 只用于独立应用。账号数据、角色分配和已存储的密码散列可继续使用，回退无需修改账号表。

管理接口路径保持原有约定。升级后，用户列表和详情都要求现有 `api:user:list` 权限，旧部署自定义的管理角色按需授予此权限。创建用户须显式提交 6–32 位密码，编辑时留空仍表示保留原密码。双端表单已同步调整。

```sh
mvn -f backend/pom.xml -pl user-service -am test \
  -Dtest=AccountStarterTest,AccountAdminFeatureTest,UserServiceBusinessTest,PermissionResolutionBusinessTest,ManagementMigrationTest \
  -Dsurefire.failIfNoSpecifiedTests=false
```

测试覆盖独立装配、管理权限、关闭后的登录及权限读取、独立建库和旧库升级。真实数据库用例使用 MySQL 测试实例，连接参数见下文。

## 字典管理

### 独立应用接入

`com.scaffold:dictionary-starter` 由 [Starter 发布流程](STARTER_RELEASES.md) 生成，可在采用同版本父 POM 的应用中加入以下依赖。

```xml
<dependency>
    <groupId>com.scaffold</groupId>
    <artifactId>dictionary-starter</artifactId>
</dependency>
```

配置 MySQL 数据源。使用 Flyway 的应用自行声明 `flyway-core`、`flyway-mysql` 与 MySQL JDBC 驱动，并把 `classpath:db/scaffold/dictionary` 加入 `spring.flyway.locations`。字典制品负责 `sys_dict_type`、`sys_dict_item` 的 DDL，宿主负责启用 Flyway、安排执行顺序并管理数据。共享迁移历史时须为字典保留 V4。如果宿主已使用 V4，接入前应选用独立 schema 和迁移历史，或在宿主的迁移序列中编排等价的建表步骤并采用该宿主自己的迁移目录。

Servlet 应用获得原有 `/api/dict-type`、`/api/dict-item` 接口。宿主按鉴权 Starter 配置 JWT 或 Sa-Token，并分配原有 `api:dict-type:*`、`api:dict-item:*` 权限码中的具体权限。按编码查询沿用登录校验。业务代码可注入 `DictService`，也可提供同类型 Bean 替换默认实现。若宿主已有 MyBatis-Plus 拦截器，应由宿主保留分页插件。字典使用宿主配置的主键生成器，未自定义时使用 MyBatis-Plus 默认实现。

### 现有 user-service 升级

新版 user-service 已声明字典依赖。字典迁移与应用、审计迁移共用同一条 Flyway 历史。升级前备份数据，按现有部署入口替换应用。如果环境自定义了 `SPRING_FLYWAY_LOCATIONS`，须包含 `classpath:db/scaffold/dictionary` 及下文的审计目录。V4 的文件名和内容与旧版逐字节一致，已有 V4 由 Flyway 校验后沿用，无需执行 `repair` 或回填历史。回退到旧版应用时恢复该版本原有的迁移目录配置。

现有部署默认启用。设置 `DICTIONARY_ENABLED=false` 或 `scaffold.management.dictionary.enabled=false`，在下次启动时停用字典接口、服务和 Mapper，双端侧栏同步隐藏入口。关闭期间继续加载 V4 迁移资源，使历史记录保持可校验。原有权限数据、字典表和业务数据可在重新启用后继续使用。配置只接受 `true` 或 `false`。

```sh
mvn -f backend/pom.xml -pl user-service -am test \
  -Dtest=DictionaryStarterTest,DictionaryFeatureTest,ManagementMigrationTest,DictServiceBusinessTest \
  -Dsurefire.failIfNoSpecifiedTests=false
```

迁移回归使用测试实例创建临时 schema，模拟旧布局已执行 V1 至 V4、字典已有数据的场景。提供可创建临时 schema 的 MySQL 测试账号，连接参数使用 `-Dit.db.url`、`-Dit.db.user` 和 `-Dit.db.password`。

## 登录与操作审计

### 独立应用接入

使用同版本 Starter 父 POM 的 Servlet 应用可以声明 `com.scaffold:audit-starter`。配置 MySQL 数据源和 JDBC 驱动。使用 Flyway 时声明 `flyway-core`、`flyway-mysql`，并将 `classpath:db/scaffold/audit` 加入 `spring.flyway.locations`。审计制品维护 `sys_operation_log` 和 `sys_login_log` 的表结构，宿主负责迁移执行和数据保留。共享迁移历史时为审计保留 V2、V3。版本冲突时可使用独立 schema 与迁移历史，或由宿主在自己的迁移序列中编排等价的建表步骤。

在需要留痕的 Servlet 入口使用 `@OperationLog`。宿主在登录和登出流程中调用 `LoginAudit.record`，由 Starter 采集请求信息并写入。查询沿用 `/api/operation-log/list`、`/api/login-log/list`，分别要求 `api:operation-log:list`、`api:login-log:list` 权限。宿主提供 MyBatis-Plus 拦截器时，由宿主保留分页插件。审计使用宿主配置的主键生成器，未自定义时使用 MyBatis-Plus 默认实现。

### 现有 user-service 升级

新版已声明审计依赖。若部署覆盖了 `SPRING_FLYWAY_LOCATIONS`，须追加 `classpath:db/scaffold/audit` 并保留该版本所需的其他目录。V2、V3 的文件名和内容原样保留，Flyway 使用原有历史表校验，已有记录继续查询。回退时恢复目标版本原有的迁移目录配置。

审计默认启用。设置 `AUDIT_ENABLED=false` 或 `scaffold.management.audit.enabled=false`，下次启动时停止登录、登出及操作审计写入，撤下审计查询和两端菜单。默认 `LoginAudit` 切换为空实现，验证码、账号锁定、鉴权和运行日志继续工作。迁移仍参与校验，重新启用后可继续查询历史记录。配置只接受 `true` 或 `false`。

```sh
mvn -f backend/pom.xml -pl user-service -am test \
  -Dtest=AuditStarterTest,AuditFeatureTest,LoginLogRecorderTest,AuditPersistenceTest,ManagementMigrationTest \
  -Dsurefire.failIfNoSpecifiedTests=false
```

数据库用例验证真实日志写入和分页查询，以及旧布局迁移后审计和字典数据的保留。连接参数与字典测试相同。

## 登录验证码策略

现有部署默认校验图形验证码。用户服务通过 `LoginCaptcha` 接口获取挑战与校验，启用时缺少验证码实现会阻止启动。若部署已明确选择关闭图形验证码，设置 `CAPTCHA_ENABLED=false`（或 `captcha.enabled=false`），并部署支持该状态的 React/Vue 版本。密码校验、失败计数、账号锁定和网关限流仍遵循各自原有配置。

`GET /api/auth/captcha` 始终可调用。启用时仍返回 `captchaId` 和 `image`，额外返回 `required: true`；关闭时仅返回 `required: false`。只有收到显式的 `false` 时双端才隐藏验证码，旧格式和请求失败不会被当成关闭。此开关需要重启用户服务，不是运行时切换。

```sh
mvn -f backend/pom.xml -pl user-service -am test \
  -Dtest=LoginCaptchaFeatureTest,AuditFeatureTest -Dsurefire.failIfNoSpecifiedTests=false
```

## 可重复验收

```sh
bash tools/tests/module_acceptance.sh
```

只需要现有 Bash、Maven/JDK、curl 和 OpenSSL，无需 Docker 或数据库。验收包括：

1. 独立示例的外部账号加载器、权限与分页测试。
2. 验证码关闭、内存缓存、组件替换、消费一次即失效；发号组件替换与关闭；存储默认关闭和自定义 Bean 退让。
3. 创建并构建只包含所选模块的新项目。
4. 启用鉴权、验证码时访问业务接口；关闭验证码后再次启动，确认业务接口仍受鉴权和权限控制、验证码路由不再存在。

网关转发已在接入样例阶段用本机进程验证，启动方法见 [接入指南](INTEGRATION.md)；当前统一验收脚本不启动网关。完整后台数据库回归和浏览器交互也不包含在此命令中。
