# 发布和升级后端 Starter

后端公共模块按同一个版本发布。Maven 父 POM 统一管理 `common`、`auth-starter`、`captcha-starter`、`id-starter`、`storage-starter`、`dictionary-starter`、`audit-starter` 和 `account-starter`。消费方只声明需要的模块，业务项目自身的版本号独立。生成后可按需添加 [字典](MODULES.md#字典管理)、[审计](MODULES.md#登录与操作审计) 和 [账号管理](MODULES.md#账号管理)。

在仓库根目录执行（Bash、JDK 17+、Maven 3.9+）：

```sh
bash tools/release_starters.sh 1.0.0 /tmp/scaffold-releases
```

脚本在临时目录打包并测试这些模块，用 Maven 的标准部署阶段生成制品与校验文件，再写入指定目录。版本已存在时拒绝覆盖。这个文件仓库用于本地或内网验证，只保留固定版本的文件；不支持版本范围、`LATEST` 或 SNAPSHOT。团队若已有 Maven 制品库，可按团队流程导入这些版本；本脚本不会向远程推送。

## 从固定版本创建项目

```sh
bash tools/init_project.sh --name inventory --package com.acme.inventory \
  --frontend react --modules auth id --starter-version 1.0.0 \
  --starter-repository file:///tmp/scaffold-releases --output ../inventory

mvn -f ../inventory/backend/pom.xml package
```

PowerShell 对应参数为 `-StarterVersion 1.0.0 -StarterRepository file:///tmp/scaffold-releases`。仓库 URL 写入应用 POM，ID 为 `scaffold-releases`；如果团队已通过 Maven settings 提供仓库，可省略 URL 参数。仓库 URL 支持 HTTPS 或 file，空格用 %20，凭据通过 Maven settings 管理。应用仍使用原来的构建路径和运行配置，生成结果不复制 Starter 源码。

## 升级已经生成的项目

1. 先发布新版本，例如 `1.0.1`，保留旧版本。
2. 只修改 `backend/app/pom.xml` 中的 Starter 父 POM 版本；应用自己的版本保持独立。
3. 重新构建并运行目标项目的回归测试。需要回退时，恢复旧父 POM 版本并重新构建。

版本规则：补丁用于兼容性修复，次版本用于向后兼容的能力扩展，主版本用于破坏性变更。涉及配置、接口契约或数据库的变更，应随版本提供迁移说明。这里的 Starter 不会替业务项目执行数据库迁移。

省略 `--starter-version` 仍可生成独立源码快照。已有源码快照项目要改成版本化依赖，须先将其业务代码迁入版本化布局并验证配置，不能只改旧 reactor 的版本。前端仍生成锁定依赖的源码模板，本流程只管理 Maven 公共模块。

验证发布和升级：`bash tools/tests/starter_release_test.sh`。测试使用临时文件仓库构建两个版本，检查旧版本未被覆盖、升级后应用只包含新版本的公共 JAR，并实际启动验证 API 与业务源码未变。
