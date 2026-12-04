# 标准交付记录

> Issue [#1531](https://github.com/HardyDou/mango/issues/1531)：模块可以使用自己的数据库（多数据源）。

## 1. 元数据

- 任务 ID：#1531
- 交付模式：STANDARD
- 需求影响：L2 - 持久化底座新增「模块 → 库」归属能力，未声明数据源时行为不变
- 方案风险：L2 - 改写 `MapperFactoryBean` 定义并新增每库 SqlSessionFactory；单库部署不做任何替换，已用回归证明
- 最终风险：L2
- 工作区决策：CREATE（分支 `feat/1531-information-datasource`，worktree `/data/work/mango/mango-information-ds`）

## 2. 目标与范围

- 目标：一个进程里多个模块各用各的库；业务代码零改动（不写 `@DS`、不改注解、不指定事务管理器名）。
- 成功条件：`@PersistenceDataSource` > 模块 `persistence-package` 归属库 > 默认库这一条链在真实 MySQL 上成立；未配置独立库的部署与升级前逐字节同行为。
- 处理范围：`mango-infra-persistence-api` 的上下文改造、`mango-infra-persistence-starter` 的多库基础设施、`mango-information` 的 `persistence-package` 声明、设计/计划/使用文档。
- 不处理范围：分布式事务（跨库不原子，只打 WARN）；冷基线多数据源组（`MANGO-BASELINE-048` 保持一个组，多库应用走 Flyway）；`mango-ops` 的部署改动（独立仓库，另一个 PR）。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 业务模块，mapper 调用 | `mango.persistence.datasources` 声明多变数据源 + 模块 `persistence-package` | 模块包下的 mapper 落模块库 | 无 | 真 MySQL 上写读落在模块库 |
| R2 | 业务模块，mapper 调用 | 同上 | 未声明包归属的 mapper 仍落默认库 | 无 | 默认库写入成功、模块库不受影响 |
| R3 | 业务代码，`@PersistenceDataSource` | 方法级/类级注解 | 注解库优先于包映射 | 写了不存在的库名时回退包映射并 WARN | 四类覆盖用例通过 |
| R4 | 事务入口 | 模块库内 `@Transactional` | 提交/回滚只作用于该库 | 回滚不影响别的库 | 主库行在模块事务回滚后保留 |
| R5 | 事务入口 | 模块事务内访问另一个库 | 内层独立提交 | 日志 WARN `Independent transaction started inside an active one` | 外层回滚后内层写入仍在 |
| R6 | 部署（单库） | 未声明 `mango.persistence.datasources` | 与升级前完全一致 | 无 | 原有 126 个测试与启动校验行为不变 |
| R7 | 部署（环境变量） | `MANGO_PERSISTENCE_DATASOURCES_<NAME>_URL` 等变量 | 与配置文件等价 | 变量缺失时该数据源不注册，日志提示 | 单测断言 `envbind*` bean 注册 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1、R2、R3 | 每个非默认库一套 `DataSource` / `SqlSessionFactory` / `SqlSessionTemplate` / `TransactionManager`；mapper 归属在分派层决定，因为 `MappedStatement` 属于某个 `Configuration`，session 层无法路由 | `MangoDataSourceInfrastructureAutoConfiguration`、`MangoModuleSqlSessionFactoryBean`、`MangoMapperFactoryBean` | 回退提交 |
| D2 | R1、R3 | `@MapperScan` 与框架 BDRPP 同属 `BeanDefinitionRegistryPostProcessor`，注册顺序不可控，因此在 `BeanFactoryPostProcessor` 阶段改写 mapper 定义；仅改写声明包内、且已声明数据源时的定义 | `MangoMapperDefinitionPostProcessor` | 回退提交 |
| D3 | R4、R5 | 新增 `@Primary` 的 `MangoModuleTransactionManager`：按调用包选真实事务管理器；内外层管理器不同时打 WARN，不做分布式事务 | 同上 | 回退提交 |
| D4 | R1 | 删除运行时切连接的 `MangoRoutingDataSource`：`DataSourceUtils` 以 DataSource 对象 identity 为 key、`SpringManagedTransaction` 从 `Environment.getDataSource()` 取库，单 factory 下两条语句不可能走两个库 | `PersistenceDataSourceAutoConfiguration`、`PersistenceDataSourceContext` | 回退提交 |
| D5 | R6 | 默认库来自 `PersistenceDataSourceRegistry`，未声明数据源时保持 `spring.datasource` 那条既有路径，不注册任何额外 bean | `PersistenceDataSourceAutoConfiguration#dataSource` | 无需回滚 |
| D6 | R7 | 数据源名集合用 `Binder` 绑定（配置文件与环境变量两种形态等价） | `MangoDataSourceInfrastructureAutoConfiguration#datasourceNames` | 回退提交 |
| D7 | 全部 | 启动表结构校验改为按库逐个执行，违规消息带库名前缀 | `SchemaValidationRunner`、`SchemaValidationAutoConfiguration` | 回退提交 |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| I1 | D1、D2 | 1 | `mango/mango-infra/mango-infra-persistence/mango-infra-persistence-starter/src/main/java/io/mango/infra/persistence/starter/datasource/MangoDataSourceInfrastructureAutoConfiguration.java` | 按声明注册每库 factory/template/事务管理器 + `@Primary` 的模块事务管理器 |
| I2 | D1、D3 | 2 | 同目录 `MangoModuleSqlSessionFactoryBean.java`、`MangoMapperFactoryBean.java`、`MangoMapperDefinitionPostProcessor.java`、`MangoModuleTransactionManager.java` | 分派、改写、事务选择三处均可用 |
| I3 | D4 | 3 | 同目录删除 `MangoRoutingDataSource.java`；`PersistenceDataSourceAutoConfiguration.java`、`PersistenceDataSourceContext.java` 同步 | 编译通过，无残留引用 |
| I4 | D7 | 4 | `mango/mango-infra/mango-infra-persistence/mango-infra-persistence-starter/src/main/java/io/mango/infra/persistence/starter/SchemaValidationRunner.java`、`SchemaValidationAutoConfiguration.java` | 每库分别校验 |
| I5 | R1 | 5 | `mango/mango-platform/mango-information/mango-information-starter/src/main/resources/META-INF/mango/module.properties` | 声明 `persistence-datasource=information`、`persistence-package=io.mango.information.core` |
| I6 | R1–R7 | 6 | `mango-infra-persistence-starter/src/test/java/io/mango/infra/persistence/starter/datasource/` 下 `PersistenceMybatisPlusMultiDataSourceIntegrationTest`、`PersistenceModuleDataSourceMysqlIntegrationTest`、`MangoMapperDefinitionPostProcessorTest`、`MangoDataSourceEnvVariableBindingTest` | 13 个真实 MySQL 场景 + 单库回归 + 定义改写 + 环境变量覆盖 |
| I7 | 全部 | 7 | `mango-docs/designs/2026-12-03-module-datasource-routing-options.md`、`mango-docs/plans/2026-12-03-module-datasource-multi-factory-plan.md`、`mango-docs/guides/operations/module-independent-database.md` | 方案、实施计划、使用说明齐备 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 命令或步骤 | 结果 | 证据 |
|---|---|---|---|---|
| R1–R5 | 真实 MySQL 集成测试（本机 MySQL 8.0.46，库前缀 `mango_dev_ds_it_`） | `mvn -o -pl mango/mango-infra/mango-infra-persistence/mango-infra-persistence-starter test -Dmango.it.mysql=true -Dmango.it.mysql.password=****` | PASS（13 个场景全绿） | `PersistenceModuleDataSourceMysqlIntegrationTest` |
| R6 | 模块默认回归（H2） | `mvn -o -pl mango-infra-persistence-starter test` | PASS（139 tests, 0 failures, 14 skipped） | 跳过项为 MySQL 开关用例与原有性能用例 |
| R1–R3 | 模块集成测试（H2 双库） | `mvn -o -pl mango/mango-platform/mango-information/mango-information-core test` | PASS（27 tests） | `InformationMultiDataSourceRoutingIntegrationTest` 9 例 |
| R1、R3 | 定义改写单元测试 | 同上模块内 `MangoMapperDefinitionPostProcessorTest` | PASS（2 例：不声明时不动、声明包内替换） | 断言 `MapperFactoryBean` → `MangoMapperFactoryBean`、`AUTOWIRE_NO` |
| R7 | 环境变量形态单测 | 同上模块内 `MangoDataSourceEnvVariableBindingTest` | PASS（`envbind*` bean 注册、`primary*` 不重复注册） | 用真实 `SystemEnvironmentPropertySource` |
| 全部 | 静态检查 | `mvn -o -pl mango-infra-persistence-api,mango-infra-persistence-starter,mango-information-core,mango-information-starter checkstyle:check` | PASS（0 violations） | 本地 Maven 输出 |
| 文档 | 交付文档门禁 | `node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD` | PASS（38 changed files inspected） | 本地输出 |

## 7. 例外与剩余风险

- 冷基线只支持一个数据源组（`BaselineGenerator` 的 `MANGO-BASELINE-048`，`ResourceBaselineApplicationRunner` 只传单个 `SPRING_DATASOURCE_URL`）：多库应用必须走 Flyway 建表，暂不能产出 bsql 冷基线镜像。
- 跨库不原子：模块事务里写另一个库时内层独立提交，只有 WARN 日志，没有强校验。需要强一致时应拆成显式两阶段或改用消息补偿。
- 一个 mapper 只属于一个库：跨库 join 不可能，跨模块取数必须走接口调用。
- 部署侧多库能力在 `mango-ops` 仓库单独交付（建库、按库备份、按库恢复），本仓 PR 不含该改动，两者需同批上线。
- 未验证：真实业务模块（如 cms/payment）在独立库上的完整启动（本次只用 information 模块与测试夹具验证机制）。
