# 前端公共包发布与升级

`@fs/types`、`@fs/auth`、`@fs/request`、`@fs/locales` 和 `@fs/utils` 可以作为固定版本的 npm tarball 接入独立项目。只用现有的 Bash、Node.js 和 npm。打包读取工作区源码，不修改工作区版本或锁文件，不安装依赖，也不向注册表发布。

```sh
bash tools/release_frontend.sh 1.0.0 /tmp/frontend-releases
```

结果位于 `/tmp/frontend-releases/1.0.0/`。重复打包同一个版本会报错，旧文件保留。打包保留原有第三方依赖，把内部 `workspace:*` 链接换成固定版本，避免独立项目依赖原仓库布局。

## 按需安装

在独立 Vite 项目中，若只要请求客户端，安装它和它的两项内部依赖：

```sh
packages=/tmp/frontend-releases/1.0.0
npm install --save-exact \
  "$packages/fs-types-1.0.0.tgz" \
  "$packages/fs-auth-1.0.0.tgz" \
  "$packages/fs-request-1.0.0.tgz"
```

`locales` 和 `utils` 可单独安装，不需要连同请求客户端一起引入。包保留 TypeScript 源文件和现有导出，供 Vite 等支持 TypeScript 的构建工具使用。工作区专用 ESLint 和 tsconfig 不随运行包分发。初始化器继续生成精简项目，不会默认安装这些包。

使用文件归档时，将 tarball 存在开发机和 CI 都可访问的位置，或保存到项目内的固定相对目录，并提交更新后的锁文件。团队若已有私有 npm 注册表，可按其规则上传归档；发布脚本不会配置或操作远程仓库。

## 升级和回退

打包新版本后，重新运行安装命令，将当前使用的包换到同一版本，并提交新的锁文件。`auth` 和 `request` 固定依赖同批的内部包，升级时一起更换。运行构建与业务回归；需要回退时，恢复旧的包引用和锁文件，再执行 `npm ci`。兼容性修复用补丁版本，向后兼容的功能用次版本，破坏性变更用主版本并附迁移说明。

用 `bash tools/tests/frontend_release_test.sh` 验证发布和升级。测试生成独立 Vue 项目，安装两个版本的公共包，分别通过锁文件重装和构建，并检查业务源码未变化。
