# 模块使用独立数据库

多数据源默认不启用：只有 `mango.persistence.datasources` 声明了数据源时才生效。没有声明时，所有模块照旧走 `spring.datasource`，行为与升级前一致。

## 1. 声明数据源

```yaml
mango:
  persistence:
    datasources:
      primary:
        primary: true
        url: jdbc:mysql://127.0.0.1:3306/mango?useUnicode=true&characterEncoding=utf8
        username: mango
        password: ${MANGO_DB_PASSWORD}
      information:
        url: jdbc:mysql://127.0.0.1:3306/mango_information?useUnicode=true&characterEncoding=utf8
        username: mango
        password: ${MANGO_DB_PASSWORD}
```

`primary: true` 是默认库，未标记时名为 `primary` 的数据源承担该角色。每个数据源自带连接池、Flyway history 和启动校验。

环境变量形态等价，部署时可以只给变量：

```
MANGO_PERSISTENCE_DATASOURCES_INFORMATION_URL=jdbc:mysql://...
MANGO_PERSISTENCE_DATASOURCES_INFORMATION_USERNAME=mango
MANGO_PERSISTENCE_DATASOURCES_INFORMATION_PASSWORD=...
```

## 2. 告诉框架哪个模块归哪个库

模块的 `META-INF/mango/module.properties` 加一行：

```properties
persistence-datasource=information
persistence-package=io.mango.information.core
```

`persistence-package` 是这个模块的 Java 包前缀。该包下的 mapper 走 `information` 库，事务管理器也按调用所在包选择。

## 3. 选择顺序

1. 方法或类上的 `@PersistenceDataSource("name")`：显式指定，优先级最高；
2. 调用所在包命中某个模块的 `persistence-package`：用该模块声明的库；
3. 其余：默认库。

## 4. 语义与限制

- 一次调用只在一个库里提交，库内事务完整原子。
- 跨模块调用另起事务、独立提交：外层回滚**不会**撤销内层。跨库时日志里有 `Independent transaction started inside an active one` 的 WARN，没有分布式事务。
- 一个 mapper 只属于一个库；跨库数据只能通过模块接口调用，不能 join。
- 每个库一份连接池，池大小按「并发 × 嵌套层数」单独规划；跨库加锁要固定顺序，避免死锁。
- 冷基线（bsql）支持多个数据源组，每组单独回放并产出自己的 bsql；物化 Resource 时只走 `resource` 模块所在的那个组。部署侧的冷基线导入仍按单库（`build.targets[].bsql.database`），多库环境用 Flyway 建表。
- 部署侧多库（建库、备份、恢复）见 `mango-ops` 的 `docs/project-onboarding.md`「多库（模块各用各的库）」。
