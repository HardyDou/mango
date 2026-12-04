# 方案 C：模块级独立库（每模块一套 DataSource + SqlSessionFactory + 事务管理器）

## 1. 目标语义

- 一个进程里多个模块，可以各用各的库；没配独立库的模块行为与今天完全一致。
- 业务代码零改动：不写 `@DS`、不改注解、不指定事务管理器名。
- 选择顺序只有一条链：`@PersistenceDataSource` 显式声明 > 模块 `persistence-package` 声明的归属库 > 主库。
- 一次调用只在一个库里提交，库内事务完整原子；跨库调用另开事务独立提交，外层回滚不撤销内层（只打一条 WARN）。不做分布式事务。

## 2. 实现要点

| 关注点 | 做法 |
| --- | --- |
| mapper 归属 | `MangoMapperDefinitionPostProcessor`（`BeanFactoryPostProcessor`，`LOWEST_PRECEDENCE`）把命中模块包的 `MapperFactoryBean` 换成 `MangoMapperFactoryBean`，调用时按「注解 > 包 > 主库」取 `<ds>SqlSessionTemplate` |
| 每库基础设施 | `MangoDataSourceInfrastructureAutoConfiguration`（BDRPP）为每个非主库注册 `<ds>SqlSessionFactory`/`<ds>SqlSessionTemplate`/`<ds>TransactionManager` |
| 事务管理器选择 | `ModuleDataSourceAspect`（`HIGHEST_PRECEDENCE`）按服务包推 `useModule(...)`，`MangoModuleTransactionManager`（`@Primary`）据此取真正的事务管理器；`PersistenceDataSourceAspect`（`HIGHEST_PRECEDENCE + 1`）的注解覆盖它 |
| 启动校验 | `SchemaValidationRunner` 改为按库逐个校验（`Map<String, DataSource>`） |
| 迁移 | Flyway 已按模块取库（`PersistenceFlywayAutoConfiguration` 用 registry + resolver），无需改动 |
| 跨库保护 | `MangoModuleTransactionManager` 在内外层管理器不同时打 WARN；不提供分布式事务 |

## 3. 关键约束

- 一个 mapper 只属于一个库；跨库数据只能走跨模块调用（接口调用，不是 join）。
- `useModule(...)` 只影响事务管理器，不影响 mapper 归属，否则模块事务里调用别的模块 mapper 会串库。
- 每个独立库一份连接池、一份 Flyway history、一份启动校验。

## 4. 场景矩阵与验证

真实 MySQL（8.0）三库回归：`PersistenceModuleDataSourceMysqlIntegrationTest`，13 个场景（原 S14 与 S5 重复，已删）。

| # | 场景 | 期望 |
| --- | --- | --- |
| S1 | 模块 mapper、无事务 | 落模块库 |
| S2 | 默认库 mapper | 落主库 |
| S3 | 方法级 `@PersistenceDataSource` 覆盖包映射 | 落注解指定库 |
| S4 | 类级注解 | 整个服务落注解指定库 |
| S5 | 方法级注解覆盖类级注解 | 方法内落方法注解库 |
| S6 | 注解写了不存在的库名 | 回退到包映射，打 WARN |
| S7 | 模块事务提交 | 落模块库 |
| S8 | 模块事务回滚 | 只撤模块库，主库保留 |
| S9 | 模块事务里读主库 | 两库各走各的连接，不串库 |
| S10 | 模块事务里写另一个模块库 | 内层独立提交，外层回滚不撤销 |
| S11 | `REQUIRES_NEW` 跨库 | 内层提交不被外层回滚撤销 |
| S12 | 同一主键在两库 | 互不冲突 |
| S13 | 线程池任务 | 仍按 mapper 包名落模块库 |

运行方式（真实库默认跳过，避免污染 CI）：

```bash
cd mango
mvn -o -pl mango-infra/mango-infra-persistence/mango-infra-persistence-starter test \
  -Dmango.it.mysql=true -Dmango.it.mysql.password=*** \
  [-Dmango.it.mysql.host=127.0.0.1 -Dmango.it.mysql.port=3306 -Dmango.it.mysql.username=mango_dev]
```

测试自带建库建表（`mango_dev_ds_it_primary` / `_job` / `_notice`，`CREATE DATABASE IF NOT EXISTS` + `CREATE TABLE IF NOT EXISTS`），可重复执行。

不依赖真实库的常规回归：`mango-infra-persistence-starter` 138 tests（1 skipped，MySQL 场景默认跳过）、`mango-information-core` 27 tests（两个 H2 库验证真实模块 mapper 与注解覆盖）。

## 5. 范围（方案 C 一期）

一期只做 **factory 级**：模块拥有自己的 DataSource、SqlSessionFactory、事务管理器，物理隔离；
**不做**模块间的数据隔离（不新增租户/权限/数据范围维度），不做分布式事务，不做跨库 join。

## 6. TODO

### A. 框架层（`mango-infra-persistence-starter`）

- [x] 每库注册 `DataSource` / `<ds>SqlSessionFactory` / `<ds>SqlSessionTemplate` / `<ds>TransactionManager`
- [x] mapper 定义改写为 `MangoMapperFactoryBean`（按「注解 > 包 > 主库」选 template）
- [x] `MangoModuleTransactionManager`（`@Primary`）按服务包选事务管理器 + 跨库 WARN
- [x] `SchemaValidationRunner` 按库逐个校验
- [x] 删除 pigx 残留（`MangoRoutingDataSource`、`ModuleMapperDataSourceInterceptor`、`ModuleDataSourceAspect`）
- [ ] 归属来源收成一处：只认 `META-INF/mango/module.properties` 的 `module-name` / `persistence-datasource` / `persistence-package`，去掉 `mango.persistence.modules.*` 与 `packagedDefaults` 的双入口（或明确优先级并只留一条实现）
- [ ] 启动自检：声明了 `persistence-datasource` 但缺少 `mango.persistence.datasources.<name>` → 启动失败；数据源名写错同理
- [ ] `@PersistenceDataSource` 指向与 mapper 归属不同的库时，明确策略（拒绝 or WARN），不要静默串库
- [ ] Flyway 按模块库的测试（现依赖 `PersistenceFlywayAutoConfiguration` 的既有行为，无多库用例）
- [ ] 单库回归：无模块声明时不会替换任何 mapper 定义（现有 `MangoMapperDefinitionPostProcessorTest` 覆盖一例，需补端到端）

### B. 样板模块（`mango-information`）

- [ ] 确认 `META-INF/mango/module.properties` 的实际位置与内容（`persistence-package=io.mango.information.core`）
- [ ] 事务内跨模块调用改为「先落库、后补数据」：`InformationSubmissionService.submit` 里的 `DictApi.getOptions`、`IdentityInformationActorNameProvider`
- [ ] information 全流程在双库（H2 + 真实 MySQL）上跑通

### C. 应用与部署

- [ ] 应用配置：`mango.persistence.datasources.*` 走环境变量 `MANGO_PERSISTENCE_DATASOURCES_<NAME>_URL/_USERNAME/_PASSWORD`，只配了模块库就只连模块库
- [ ] `mango-ops`：注册表新增 `deploy.databases`（可选，缺省=单库）、`normalize-registry.sh` 默认值与唯一性校验
- [ ] `mango-ops`：`bin/mango-deploy` 建库、`mango-database-backup/restore` 覆盖全部库
- [x] 冷基线：资源基线改为按 `resource` 模块所在数据源组生成（`ResourceBaselineGroup`），表结构 bsql 本就按组生成；部署侧冷基线导入仍单库
- [ ] 本地开发：CLI 建第二个库并注入 datasource

### D. 交付

- [ ] 提交拆分：框架改动 / 独立后端 app / 前端微应用（框架先行）
- [ ] 文档：`mango-infra-persistence` README §6.3 补「模块独立库」用法与限制
