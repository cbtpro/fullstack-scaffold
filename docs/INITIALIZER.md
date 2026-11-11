# 初始化一个独立项目

生成器适合从空白业务项目起步。它在指定目录生成独立的 Maven 工程，可选生成 React 或 Vue 前端，不引用原脚手架的路径，也不要求预先把 Starter 安装到本地 Maven 仓库。

在脚手架根目录执行。macOS 和 Linux 使用 Bash 3.2+；输出目录的父目录须已存在。

```sh
bash tools/init_project.sh \
  --name inventory \
  --package com.acme.inventory \
  --frontend react \
  --output ../inventory
```

Windows 在 PowerShell 5.1+ 中执行（无需 Bash）：

```powershell
.\tools\init_project.ps1 -Name inventory -Package com.acme.inventory -Frontend react -Output ..\inventory
```

默认只生成统一响应、异常处理和分页所需的 `common`，以及一张访问本地分页接口的列表页。`--frontend vue` 切换框架，`--frontend none` 只生成后端。生成器不会覆盖已有目录。

需要额外模块时，在命令末尾加上 `--modules auth captcha id storage`（PowerShell 用 `-Modules auth,captcha,id,storage`）。四项可独立选择：

| 模块 | 生成结果 |
| --- | --- |
| `auth` | JWT 验签及权限注解；列表要求 `record:list`。启动时显式设置与签发方一致的 `AUTH_JWT_SECRET`，样例前端可输入已有令牌，令牌只保存在页面内存。不会生成登录端点或账号。 |
| `captcha` | 接入图形验证码生成接口，使用单实例内存缓存。登录流程是否验证由目标项目决定。 |
| `id` | 示例记录使用 Snowflake 发号，前端收到字符串 ID。多实例使用不同的 `SNOWFLAKE_WORKER_ID`。 |
| `storage` | 本地文件存储接口，默认关闭；设置绝对目录后启用，不生成上传下载接口。 |

生成目录自带启动说明。最小项目启动方式：

```sh
cd ../inventory
mvn -f backend/pom.xml package
java -jar backend/app/target/app.jar
```

在另一终端进入新项目的 `frontend`，执行 `npm ci` 和 `npm run dev`（Node.js 22）。生成的锁文件固定依赖解析结果。Vite 默认把 `/api` 转发到本机 8080，可通过 `API_TARGET` 修改。

这版生成的是**源码快照**：只复制已选 Starter 和它们的公共依赖，不带入管理后台、网关、Docker 配置、种子数据或业务模块。以后要通过依赖版本为多个项目统一升级，可将公共包发布为独立版本；当前生成器不会更新已经生成的项目。

如果需要依赖升级而非复制源码，初始化时加 `--starter-version X.Y.Z`（PowerShell 用 `-StarterVersion X.Y.Z`）。先按 [Starter 发布和升级指南](STARTER_RELEASES.md) 准备 Maven 仓库。
