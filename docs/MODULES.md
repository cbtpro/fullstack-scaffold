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
- 验证码关闭测试针对新生成项目。现有 user-service 的登录控制器强制使用验证码，不支持直接关闭；若要拆成可选的登录策略，还需单独改造并补安全回归。
- 生成项目选装 id 时，示例记录会注入发号器。直接关闭 id 而保留这一业务适配会启动失败，这是依赖缺失；不要使用静默降级生成另一类 ID。
- 当前管理能力仍由 user-service 承载。字典、审计已支持独立关闭，尚未拆成独立制品；用户和角色尚未选装化。初始化器不复制管理后台。

## 字典管理

现有部署默认启用。给 user-service 设置 `DICTIONARY_ENABLED=false` 并重启，或设置 `scaffold.management.dictionary.enabled=false`。关闭后，字典类型、字典项（含按编码查询）的 HTTP 入口及字典服务不注册；两个前端通过后端菜单树同步隐藏入口。前端资源仍包含原页面，直接访问书签也不能调用已关闭的接口。关闭前应确认没有业务依赖按编码查询。

字典类型和字典项的数据仍由 user-service 拥有；Flyway V4、表、角色权限和种子数据不变。重新启用后原数据可继续使用。菜单可见性在 RBAC 查询后单独过滤，只能移除菜单，不授予权限。配置只接受 `true` 或 `false`，错误值会阻止启动。

```sh
mvn -f backend/pom.xml -pl user-service -am test \
  -Dtest=DictionaryFeatureTest -Dsurefire.failIfNoSpecifiedTests=false
```

此测试验证两种配置下的控制器、菜单响应及非字典接口，使用 Mapper 和身份解析测试替身，不要求数据库或网关。

## 登录与操作审计

现有部署默认启用。给 user-service 设置 `AUDIT_ENABLED=false` 并重启，或设置 `scaffold.management.audit.enabled=false`。关闭后停止应用的登录、登出及操作审计写入，撤下审计查询接口和两个前端菜单。运行日志、网关日志、验证码、账号锁定和鉴权不受此开关控制。配置仅接受 `true` 或 `false`。

审计表、迁移、权限和历史记录保留；重新启用后可继续查询旧记录。登录控制器只依赖 `LoginAudit` 接口，关闭时由空实现承接调用；操作审计切面、记录器与专用线程池随开关退出。此开关不迁移数据，也不在运行中切换。

```sh
mvn -f backend/pom.xml -pl user-service -am test \
  -Dtest=AuditFeatureTest,LoginLogRecorderTest -Dsurefire.failIfNoSpecifiedTests=false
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
