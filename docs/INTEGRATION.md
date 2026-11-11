# 接入第一个业务服务

`demo-service` 演示如何用独立 Java 包实现一个分页业务接口。它只引入 `auth-starter` 和 Spring MVC（统一响应、异常、分页与 JSON 配置由传递依赖 `common` 提供），不依赖 `user-service`、验证码、发号、数据库、Redis 或 Nacos。默认 Maven 构建、Docker 部署和生产前端均不启用示例。

## 启用示例

1. 用 Maven 构建：`mvn -f backend/pom.xml -Pexample -pl demo-service,gateway-service -am package`。
2. 在宿主机启动示例服务：`java -jar backend/demo-service/target/demo-service-1.0.0-SNAPSHOT.jar --spring.profiles.active=dev`。启动前在环境中配置 `AUTH_JWT_SECRET` 与 `AUTH_GATEWAY_SECRET`，分别与现有签发服务及网关配置保持一致。示例服务默认仅监听本机 8002。
3. 启用网关开发档的示例路由：设置 `SCAFFOLD_EXAMPLE_ENABLED=true`，启动本机网关（`java -jar backend/gateway-service/target/gateway-service.jar`）。默认转发到 `http://127.0.0.1:8002`，可通过 `SCAFFOLD_EXAMPLE_URI` 调整。网关与用户服务仍需按 README 启动各自依赖，避免与已有网关争用 8080。部署在容器里时，目标地址必须从网关容器可达，且业务服务端口应保留在私有网络。
4. 从 `frontend` 执行 `VITE_ENABLE_DEMO=true pnpm --filter web-react dev`，用现有账号登录，打开 `/demo-records`。查询需要 `demo:record:list` 权限，已有超级管理员通配权限也可使用。角色权限变更后重新登录以刷新 token。

接口：`GET /api/demo/records?page=1&size=10`。服务端使用 `@RequirePermission` 判权，前端守卫只负责界面访问。返回 `Result<PageResult<Item>>`，超出 JavaScript 安全整数范围的记录 ID 会序列化为字符串。样例数据固定在内存，生产项目可替换成自己的查询层。

## 替换和关闭

- 资源服务只消费 JWT，无需实现用户查询或引入登录功能。若项目自建账号服务，在签发服务实现 `AuthUserLoader`，提供账户、密码摘要及权限，并通过 `AuthManager` 签发；资源服务只需保持 JWT 契约一致。样例集成测试用内存账号 Bean 验证该替换点，该 Bean 不会进入运行包。
- 验证码是签发端可选能力；示例服务无需添加验证码 Starter。现有登录端的验证码策略不受影响。
- 不启用 Maven `example` profile 即跳过模块；不启用网关和 React 的示例开关即不提供对应路由。真实业务路由可使用网关原有的 `spring.cloud.gateway.routes` 配置；示例路由仅在网关 dev 档生效。

只跑接入验证：`mvn -f backend/pom.xml -Pexample -pl demo-service -am test`。测试无需启动数据库或中间件，覆盖信任头、登录态、权限、外部账号来源、分页边界和大整数 ID。
