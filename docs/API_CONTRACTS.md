# 前后端接口契约

先以可选 `demo-service` 的 `GET /api/demo/records` 为样例。测试通过 Spring MVC 获取真实 OpenAPI，从查询参数和 HTTP 200 响应结构生成 TypeScript 类型与请求函数。React 列表直接调用生成的函数，鉴权、响应解包和业务错误仍交给现有 `@fs/request`。

Springdoc 复用仓库现有版本，只放在样例的测试依赖中，不进入运行镜像。契约检查运行在现有 Maven 测试里，不需要启动数据库、网关或另装生成工具。

修改接口后，从仓库根目录重新生成并检查差异：

```sh
mvn -f backend/pom.xml -Pexample -pl demo-service -am test -Dscaffold.updateDemoContract=true
git diff -- frontend/apps/web-react/src/pages/demo-records/contract.generated.ts
```

普通测试只比较，不修改文件：

```sh
mvn -f backend/pom.xml -Pexample -pl demo-service -am test
```

提交后端改动与对应契约。后端 CI 会在后端或生成文件改动时执行比对；查询参数或响应结构产生差异而未重新生成时，测试会报错。大整数 ID 在该接口明确输出为字符串，测试同时检查真实响应。

这个样例覆盖查询参数与成功响应。生成逻辑仅支持用到的对象、数组、基本类型和本地引用，遇到不支持的结构会失败；HTTP 错误、业务错误仍由既有测试覆盖。

## 个人中心（React 和 Vue 共用）

`GET /api/user/profile` 和 `PUT /api/user/profile` 的请求与响应字段从 user-service 的 OpenAPI 生成到 `@fs/request/profile`。两端共用读取和保存函数，普通请求客户端的入口与用法不变。专用响应 DTO 保持已有字段，避免持久化实体的新增字段被意外对外暴露。更新只接受昵称、邮箱和手机；个人资料返回的 ID 保持原有兼容规则：安全整数为数字，超出 JavaScript 安全范围时为字符串。

在仓库根目录重新生成：

```sh
mvn -f backend/pom.xml -pl user-service -am test \
  -Dtest=ProfileContractTest -Dsurefire.failIfNoSpecifiedTests=false \
  -Dscaffold.updateProfileContract=true
```

去掉最后一个属性即为只读校验。测试加载真实控制器和序列化配置，替换服务及登录解析，因此无需启动 MySQL、Redis 或 Nacos；它不代替完整鉴权及数据库集成测试。提交时同时提交后端改动与 `frontend/packages/request/src/profile.generated.ts`，现有后端 CI 会比对。
