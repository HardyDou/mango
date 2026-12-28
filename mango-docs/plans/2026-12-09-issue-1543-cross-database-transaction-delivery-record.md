# 标准交付记录

> Issue [#1543](https://github.com/HardyDou/mango/issues/1560)：多数据源配置写错时静默回落主库，改为启动期可见。

## 1. 元数据

- 任务 ID：#1543
- 交付模式：STANDARD
- 需求影响：L2 - 影响多数据源配置的可诊断性，不改变路由语义
- 方案风险：L2 - 新增一个启动期校验 bean，读既有配置与模块元数据，不注册数据源
- 最终风险：L2
- 工作区决策：CREATE（分支 `fix/1560-datasource-guard`，worktree `/data/work/mango/mango-1560-datasource-guard`）

## 2. 目标与范围

- 目标：跨库事务从「只有一条 WARN」变成可选拒绝 + 可定位的日志上下文。
- 成功条件：`mango.persistence.cross-database.fail-fast=false` 时保持内层独立提交并打带 `traceId`/`requestId`/`userId` 的 WARN；为 `true` 时内层事务开启前抛 `CROSS_DATABASE_TRANSACTION_REJECTED`，外层完整回滚、内层不落库；同库事务行为不变。
- 处理范围：`mango/mango-infra/mango-infra-persistence/mango-infra-persistence-starter`（事务管理器、异常、配置项、装配、单测）与模块 README。
- 不处理范围：分布式事务（XA/Seata/TCC，用户明确先不做）；指标与跨库对账脚本（`#1543` 候选 B/E）。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 应用运行 | `fail-fast=false`，事务内切到另一库的 TM | 内层独立提交，WARN 带 `traceId`/`requestId`/`userId`/线程 | — | 单测 `crossDatabaseTransactionCommitsIndependentlyWhenFailFastIsOff` |
| R2 | 应用运行 | `fail-fast=true`，事务内切到另一库的 TM | 内层事务开启前抛异常，业务码 `CROSS_DATABASE_TRANSACTION_REJECTED` | 抛 `CrossDatabaseTransactionRejectedException` | 单测 `crossDatabaseTransactionIsRejectedWhenFailFastIsOn` |
| R3 | 应用运行 | 同一库内嵌套事务 | 行为不变，不告警不拒绝 | — | 单测 `sameDatabaseTransactionIsAlwaysAllowed` |
| R4 | 运维排障 | 出现跨库事务 | 日志可在一次请求内定位到业务 | — | 日志字段 + README 说明 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R2 | 开关放 `mango.persistence.cross-database.fail-fast`（默认 false），保持既有语义为默认 | `PersistenceDataSourceProperties`、`MangoDataSourceInfrastructureAutoConfiguration` | 改回默认值 |
| D2 | R1、R2 | 拒绝发生在内层 `getTransaction` 之前，保证外层可完整回滚 | `MangoModuleTransactionManager` | 回退提交 |
| D3 | R1、R4 | 日志用 SLF4J MDC 取 `traceId`/`requestId`/`userId`，不引入新依赖 | 同上 | 同上 |
| D4 | 全量 | 不实现分布式事务与指标（避免新增 Micrometer 依赖） | — | — |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| I1 | D1 | 1 | `PersistenceDataSourceProperties.java` | 新增 `cross-database.fail-fast` |
| I2 | D2 | 2 | `CrossDatabaseTransactionRejectedException.java`、`MangoModuleTransactionManager.java` | 拒绝与 WARN 两条路径 |
| I3 | D1、D2 | 3 | `MangoDataSourceInfrastructureAutoConfiguration.java` | 装配注入开关 |
| I4 | R1–R3 | 4 | `MangoModuleTransactionManagerCrossDatabaseTest.java` | 3 例通过 |
| I5 | R4 | 5 | `mango-infra-persistence/README.md` | 「跨库事务边界（#1543）」小节 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 结果 |
|---|---|---|
| R1 | `mvn -o -pl mango-infra/mango-infra-persistence/mango-infra-persistence-starter test` | PASS |
| R2 | 同上 | PASS |
| R3 | 同上 | PASS |
| R4 | README + 日志字段实现 | PASS |

## 7. 例外与剩余风险

- 未实现跨库事务指标与对账脚本，跨库写入仍无法自动发现（只有日志）。
- 打开 `fail-fast` 后，历史依赖「内层独立提交」的业务路径会直接失败，升级时需要按业务确认。
