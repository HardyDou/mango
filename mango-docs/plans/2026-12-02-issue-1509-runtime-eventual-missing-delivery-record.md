# 标准交付记录

> Issue [#1509](https://github.com/HardyDou/mango/issues/1509) A 部分：`RUNTIME_EVENTUAL` 声明被缺失回收误判并反复软删。

## 1. 元数据

- 任务 ID：#1509（A）
- 交付模式：STANDARD
- 需求影响：L2 - 运行时扫描入库的接口资源在每次启动被回收，接口鉴权登记反复丢失
- 方案风险：L2 - 改动启动期资源回收链路的判定条件，涉及 `resource_registry` 行的启用/禁用
- 最终风险：L2
- 工作区决策：CREATE（分支 `fix/1509-runtime-eventual-missing`，worktree `/data/work/mango/mango-1509-runtime-eventual`）

## 2. 目标与范围

- 目标：缺失回收只回收「bootstrap 快照不再声明」的资源；仍由运行时提供者（控制器扫描）持续提供的 `RUNTIME_EVENTUAL` 资源不得被当作缺失软删。
- 成功条件：一次 FINALIZE 同步后，运行时声明对应的 `resource_registry` 行仍为 `ACTIVE`，且不产生 `DISABLE` 同步日志；bootstrap 快照里被移除的资源仍照旧回收。
- 处理范围：`ResourceRegistryService.disableMissing` 的判定条件与其运行时声明查询；`ResourceDeclarationCollector` 增加运行时提供者收集；对应集成用例。
- 不处理范围：不改 `unmatched → LOGIN` 的 fail-open 默认（#1509 B，独立 PR 且默认关闭）；不改 `resource_registry` 表结构；不新增 Flyway 迁移；不改扫描声明的 module code 与 `providerModuleCode` 默认值。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 启动期 FINALIZE 同步 | 某资源仅由非 bootstrap 提供者以 `RUNTIME_EVENTUAL` 声明提供，已登记且 `ACTIVE`，bootstrap 快照不含它 | 不回收：行保持 `ACTIVE`，目标数据不变 | 无 | `resource_registry.status = ACTIVE`；无 `DISABLE` 同步日志 |
| R2 | 启动期 FINALIZE 同步 | 某资源曾登记，但当前任何提供者都不再提供它 | 行为不变：按既有语义回收（handler 禁用或墓碑） | 失败语义不变（`failOnCleanupError` 时冒泡） | 既有用例 `syncDisablesMissingAutoResource` 等继续通过 |
| R3 | 启动期 FINALIZE 同步 | 运行时提供者 `provide()` 抛异常 | 不阻断启动：本次回落为原语义（只按 bootstrap 快照回收），记录 WARN | 启动继续 | WARN 日志含原因；同步完成 |
| R4 | 同一 `resourceId` 同时出现在 bootstrap 与运行时声明 | 既有去重语义 | 行为不变：bootstrap 覆盖运行时 | 无 | 既有用例 `bootstrapDeclarationWinsWhenRuntimeEventualSharesSameResourceId` 继续通过 |
| R5 | 普通启动同步（本地 `sync()`）与远端 `syncRemote` | 任意 | 回收域判定与 R1/R2 一致 | 无 | 全部既有 `mango-resource-core` 用例通过 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1 | 在回收判定里排除「当前仍由非 bootstrap 提供者提供的 `RUNTIME_EVENTUAL` 资源」，而不是给 `resource_registry` 加 `execution_phase` 列。理由：加列需要迁移且历史行没有 phase，无法回填，首次升级仍会误删一次；按当前提供者判定对存量库立即生效 | `ResourceRegistryService.disableMissing` | 回退该提交 |
| D2 | R1 | 运行时声明通过 `ResourceDeclarationCollector.collectRuntime()` 获取（新增方法，只取 `participatesInBootstrap() == false` 的提供者），避免把 bootstrap 提供者重复调用一遍 | `ResourceDeclarationCollector`、`ResourceRegistryService` | 回退该提交 |
| D3 | R3 | 运行时声明收集失败只记 WARN 并回落原语义，不阻断启动；代价是极少数情况下该次同步仍会误回收一次 | `ResourceRegistryService.runtimeDeclaredResourceIds` | 回退该提交 |
| D4 | 全部 | 不改表结构、不加开关、不改 `providerModuleCode` 默认值：module 域与 bootstrap 共享是既有设计，本次只在回收侧收口 | 无 | 无需回滚 |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| I1 | D2 | 1 | `mango/mango-platform/mango-resource/mango-resource-support/src/main/java/io/mango/resource/support/declaration/ResourceDeclarationCollector.java` | 新增 `collectRuntime()`，只收集非 bootstrap 提供者 |
| I2 | D1、D3 | 2 | `mango/mango-platform/mango-resource/mango-resource-core/src/main/java/io/mango/resource/core/service/impl/ResourceRegistryService.java` | `disableMissing` 跳过运行时声明中的资源；收集失败 WARN 回落 |
| I3 | R1-R5 | 3 | `mango/mango-platform/mango-resource/mango-resource-core/src/test/java/io/mango/resource/core/service/impl/ResourceRegistrySyncServiceIntegrationTest.java` | 新增 `finalizeKeepsRuntimeEventualDeclarations` 与 `RuntimeOnlyResourceProvider` |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 命令或步骤 | 结果 | 证据 |
|---|---|---|---|---|
| R1 | 模块集成测试（H2 + MyBatis-Plus） | `mvn -B -pl mango-platform/mango-resource/mango-resource-core -am test -Dtest='io.mango.resource.core.**' -Dsurefire.failIfNoSpecifiedTests=false` | PASS（90 tests, 0 failures） | `finalizeKeepsRuntimeEventualDeclarations`：运行时声明登记后执行 FINALIZE（bootstrap 快照不含它），断言 `ACTIVE` 且无 `DISABLE` 日志 |
| R1（缺陷复现） | 反向验证 | `git stash push -- ResourceRegistryService.java` 后单跑上述用例 | 失败（行被回收为 `REMOVED`） | 证明修复前该场景确实被误判缺失 |
| R2、R4、R5 | 既有用例回归 | 同一命令 | PASS | `syncDisablesMissingAutoResource`、`bootstrapDeclarationWinsWhenRuntimeEventualSharesSameResourceId` 等 |
| R3 | 代码路径 | `runtimeDeclaredResourceIds()` 的 `try/catch` 只记 WARN 并返回空集合 | 覆盖 | 与 `disableMissing` 的 `failOnCleanupError` 语义独立 |
| 全部 | 静态检查 | `mvn -B -pl mango-platform/mango-resource/mango-resource-core,mango-platform/mango-resource/mango-resource-support checkstyle:check` | PASS（0 violations） | 本地 Maven 输出 |

## 7. 例外与剩余风险

- 未做端到端验证（真实 MySQL + 真实控制器扫描）：本修复只影响回收判定，端到端等价路径由模块集成测试覆盖；生产等价性需在下次发布后按 `#1509` 的复验口径确认。
- 未改动 `#1509` B（`unmatched` 默认 `LOGIN`）：按 CTO 决定拆分为独立 PR，且开关默认关闭。
- `ADOPT`/回收日志的 `operator_id` 仍恒为 0（见 #1512），本次不涉及。
