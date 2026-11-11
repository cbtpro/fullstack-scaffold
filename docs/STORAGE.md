# 可选文件存储

`storage-starter` 提供 `FileStorage` 接口、本地磁盘实现和 Spring Boot 自动配置。它只使用项目现有的 Spring Boot 与 Java 文件 API，不依赖数据库、Redis 或对象存储 SDK。

初始化项目时加 `--modules storage`（PowerShell 用 `-Modules storage`），或者在已有 Maven 项目中引入：

```xml
<dependency>
    <groupId>com.scaffold</groupId>
    <artifactId>storage-starter</artifactId>
</dependency>
```

依赖版本由脚手架父 POM 管理；使用版本化接入时，需要先发布包含此模块的新版本。当前运行中的用户服务未接入此模块。

## 显式启用

```yaml
scaffold:
  storage:
    enabled: true
    root: /srv/example/objects
    max-size: 10MB
```

默认关闭，不创建目录。启用时必须配置绝对路径；大小上限必须为正数。初始化器生成的环境变量为 `STORAGE_ENABLED`、`STORAGE_ROOT` 和 `STORAGE_MAX_SIZE`。

使用示例：

```java
FileStorage.StoredFile file = storage.put(input);
try (InputStream stream = storage.open(file.key())) {
    // 在业务授权检查后处理流。
}
storage.delete(file.key());
```

调用方负责关闭输入流及读取流。`put` 生成不可指定的对象键，返回键与实际字节数；大小以实际读取内容为准，不信任请求中的长度。只有完整写入才发布对象，超限或异常会尝试清理临时文件。读取不存在的键抛出 IOException，重复删除返回 false。无效键（含目录路径）抛出 IllegalArgumentException。

对象键不是访问凭证。业务项目负责用户权限、租户隔离、原始文件名、MIME 类型和引用关系。目录必须由应用独占管理，不能允许不可信进程修改文件或父目录。组件拒绝把路径当作键，也不会跟随读取对象键处的符号链接。

本地目录需要独立持久化和备份；多实例只有在共享同一存储目录时才能读取相同文件。当前实现要求文件系统支持同目录原子移动；进程被强制终止或宿主机断电可能留下临时文件，不保证断电时数据已落盘，运维可在确认没有活跃写入后清理 `.upload-*.tmp`。

## 替换实现

业务应用提供自己的 `FileStorage` Bean 时，默认本地实现自动退让，不要求本地目录配置。对象存储、加密或其他策略由该实现承担。组件没有开放 HTTP 接口，也没有默认上传目录映射，上传鉴权和下载策略由目标项目决定。

验证：`mvn -f backend/pom.xml -pl storage-starter -am test`。

设计依据：[Spring Boot 自动配置与用户 Bean 退让](https://docs.spring.io/spring-boot/reference/features/developing-auto-configuration.html)、[Java 17 Files 原子移动的语义与限制](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/nio/file/Files.html)。这里的原子移动用于避免读到半个文件，不承诺断电持久性；文件系统不支持时会报错，不会静默降级成普通拷贝。
