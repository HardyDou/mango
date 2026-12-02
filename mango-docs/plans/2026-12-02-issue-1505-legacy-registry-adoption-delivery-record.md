# 标准交付记录

> Issue [#1505](https://github.com/HardyDou/mango/issues/1505)：从 1.1.4 及更早版本升级到 1.16.1+ 时启动失败（`AUTH_ROLE` 声明在 Registry 无记录时返回 `PRESERVED`）。

## 1. 元数据

- 任务 ID：#1505
- 交付模式：STANDARD
- 需求影响：L2 - 存量实例升级路径中断，启动即失败，影响所有跨 1.16.1 引入点的老库
- 方案风险：L2 - 启动期资源同步链路新增 Registry 补建分支，写入 `resource_registry` / `resource_sync_log` / `resource_change_log`
- 最终风险：L2
- 工作区决策：CREATE（分支 `fix/legacy-registry-adopt`，worktree `/data/work/mango/mango-legacy-registry-adopt`）

## 2. 目标与范围

- 目标：声明引入点之前建库的存量实例（目标行已存在、`resource_registry` 无对应记录）在资源同步返回 `PRESERVED` / `SKIPPED` 时能正常启动，并把这次同步纳入 Registry 记录。
- 成功条件：启动不再抛 `新资源不能在未建立 Registry 记录时返回 PRESERVED`；Registry 行补建；目标数据不被改写。
- 处理范围：`ResourceRegistryService.saveActiveSyncResult` 的 `PRESERVED`/`SKIPPED` 分支、对应的 `mango-resource-core` 集成用例、1.16.2 升级指南的已知问题提示。
- 不处理范围：不改 `ResourceHandler` 契约与各 handler 的 `SYNC_ONCE` 语义；不新增 adoption CLI/开关；不新增 Flyway 迁移；不改 `AuthRoleResourceHandler` 的返回码。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 启动期资源同步 | 目标行已存在、`resource_registry` 无该 `resourceId`、handler 返回 `PRESERVED` | 补建 Registry 行并继续启动 | 无 | 启动成功；`resource_registry` 有该行；`resource_sync_log.result = PRESERVED`；`resource_change_log.change_type = ADOPT` |
| R2 | 启动期资源同步 | 同上，handler 返回 `SKIPPED` | 与 R1 一致 | 无 | 同上，`resource_sync_log.result = SKIPPED` |
| R3 | 启动期资源同步 | 目标行已存在、handler 返回 `PRESERVED`、Registry 行**已存在** | 行为不变：只写同步日志，不推进 `sourceHash` / `lastSyncTime` | 无 | 既有用例 `preservedResultDoesNotAdvanceSourceHashOrLastSyncTime` 继续通过 |
| R4 | 启动期资源同步 | Registry 无记录且 handler 返回 `APPLIED` | 行为不变：创建 Registry 行 | 无 | 既有 `syncCreatesInitOnlyResourceOnFirstSync` 等用例继续通过 |
| R6 | 启动期资源同步 | 另一个实例在本次同步快照之后、Registry 写入之前已补建同一 `resourceId` 的 Registry 行 | 不抛异常：重读已有行、按「已注册」记一条同步日志，不写 `ADOPT` 变更日志 | 无 | 启动成功；`resource_registry` 仍只有 1 行；无 `ADOPT` 变更日志 |
| R7 | 启动期资源同步 | 补建时唯一键冲突，且重读不到同一 `resourceId`（撞的是业务键唯一键：另一 `resourceId` 占用了同一 `resource_type + biz_key`） | 抛出 `RESOURCE_SYNC_FAILED`，消息里带占用方的 `resourceId` | 启动失败且可定位 | 异常消息包含占用方 `resourceId` |
| R5 | 升级操作者 | 从 `< 1.16.1` 升级到 `1.16.2`（修复发布前） | 升级指南明确该版本组合会启动失败并给出处置方式 | 文档可见 | `mango-1.16.1-to-1.16.2-upgrade.md` 含已知问题段 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1、R2 | 在 Registry 侧补建（`row == null` 时插入 Registry 行），而不是让 handler 返回 `APPLIED`。理由：`APPLIED` 会让 `upsertInTenant` 继续执行并覆盖 `roleName`/`roleType`/`status`，正是 PR #1446 要避免的「`SYNC_ONCE` 覆盖运行时配置」 | `ResourceRegistryService.saveActiveSyncResult` | 回退该提交，配合 D3 的临时处置 |
| D2 | R1、R2 | 新增审计语义 `change_type = ADOPT`，与 `CREATE`/`UPDATE` 区分，便于事后识别哪些 Registry 行是纳管补建的 | `resource_change_log` | 回退该提交 |
| D3 | R5 | 修复随下个补丁版本发布；在此之前 1.16.2 指南标注「`< 1.16.1` 建库的实例不要直接升级到 1.16.1/1.16.2」 | `mango-docs/guides/operations/mango-1.16.1-to-1.16.2-upgrade.md` | 文档回退 |
| D4 | 全部 | 不新增配置开关、不改 `ResourceRegistryProperties`、不加 Flyway 迁移：adoption 是确定性修复，留开关会让同一库在不同环境产生不同 Registry 状态 | 无 | 无需回滚 |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| I1 | D1、D2 | 1 | `mango/mango-platform/mango-resource/mango-resource-core/src/main/java/io/mango/resource/core/service/impl/ResourceRegistryService.java` | `PRESERVED`/`SKIPPED` + Registry 无记录时补建 Registry 行并写 `ADOPT` 日志；唯一键冲突时重读已有行并退化为「已注册」处理 |
| I2 | R1、R2、R3、R6、R7 | 2 | `mango/mango-platform/mango-resource/mango-resource-core/src/test/java/io/mango/resource/core/service/impl/ResourceRegistrySyncServiceIntegrationTest.java` | 新增 `preservedResultAdoptsResourceWhenRegistryRowIsMissing` 与 `preservedResultToleratesConcurrentAdoption` |
| I3 | D3 | 3 | `mango-docs/guides/operations/mango-1.16.1-to-1.16.2-upgrade.md` | 新增已知问题段，写明受影响/不受影响的版本边界与处置方式 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 命令或步骤 | 结果 | 证据 |
|---|---|---|---|---|
| R1、R3、R4 | 模块集成测试（H2 + MyBatis-Plus） | `mvn -B -pl mango-platform/mango-resource/mango-resource-core -am test -Dtest='io.mango.resource.core.**' -Dsurefire.failIfNoSpecifiedTests=false` | PASS（88 tests, 0 failures） | 本地 Maven 输出；新增用例断言 Registry 补建、`targetId = 91001`、目标行 `title` 未变、`change_type = ADOPT` |
| R7 | 模块集成测试 | 同一命令 | PASS | `preservedResultReportsBizKeyConflictWithOtherResourceId`：预置另一 `resourceId` 占用同一 `biz_key`，断言 `BizException` 消息含占用方 id |
| R6 | 模块集成测试 | 同一命令 | PASS | `preservedResultToleratesConcurrentAdoption` 手工在同步中途插入同 `resourceId` 的 Registry 行，断言启动不失败、无 `ADOPT` 记录 |
| R2 | 代码路径 | `saveActiveSyncResult` 的 `PRESERVED`/`SKIPPED` 共用同一分支 | 覆盖 | 同一 `if` 条件 |
| 全部 | 静态检查 | `mvn -B -pl mango-platform/mango-resource/mango-resource-core checkstyle:check` | PASS（0 violations） | 本地 Maven 输出 |
| R5 | 文档门禁 | `node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD` | PASS | PR 检查项 |

## 6.1 并发与审计口径

- 启动同步本身由分布式租约串行化：`ResourceRegistryService.syncWhileRunning` 先 `lock.tryLock(owner, lockTtlSeconds)` 再 `doSync`；拿不到租约的实例整体跳过同步（`RESOURCE_SYNC_LOCK_NOT_ACQUIRED`），不会并发写 Registry。租约实现为 `io.mango.infra.kv.core.capability.KvStoreLeaseLocker`（KV 存储 + TTL 续租），跨实例共享；`lockTtlSeconds` 默认 60。
- 兜底：`uk_resource_registry_resource_id (tenant_id, resource_id)` 与 `uk_resource_registry_type_biz_key (tenant_id, resource_type, biz_key)` 是唯一键；租约失效等极端场景下补建会命中唯一键，代码捕获 `DuplicateKeyException` 后重读行、按「已注册」记同步日志，不写 `ADOPT`。
- 撞键的两种含义必须区分：重读同一 `resourceId` 成功＝并发兜底（继续启动）；重读为 null＝撞的是业务键唯一键，另一 `resourceId` 已占用同一业务键，属配置真冲突 → `repository.findByTypeAndBizKey` 查出占用方并抛 `RESOURCE_SYNC_FAILED`，消息含双方 `resourceId`，不静默放行。
- `change_type` 是 `varchar(32)` 自由取值（既有 `CREATE`/`UPDATE`/`DELETE`/`DISABLE`/`SYNC_MODE`），**没有 Java 枚举、没有字典项**；管理端与前端没有按 `change_type` 的筛选或别名表（`mango-ui` 内无 `changeType` 引用），因此新增 `ADOPT` 无需同步枚举/下拉/文案。对账报告若按 `change_type` 分组会多出一个 `ADOPT` 类别，这是预期的可审计信号。
- ADOPT 行的字段口径：`resource_version = declaration.version`（补建时随本次声明的版本）、`source_hash = hasher.hash(declaration)`、`last_sync_time = 同步时刻`、`ownership = RESOURCE_MANAGED`、`sync_mode = declaration.syncMode`、`status = declaration.status`。即「视为该版本已被本次同步处理过」，后续同步不会因 hash 不同而重复处理；也不会覆盖目标行（handler 已返回 PRESERVED）。
- 排查「资源声明同步是否被判为已变更」时，排除 `resource_change_log.change_type = 'ADOPT'` 所对应的行与 `resource_registry.last_sync_time` 落在升级窗口的补建行，否则会把纳管补建误判为「声明变更」。

## 7. 例外与剩余风险

- 本机是冷 Maven 仓库（无兄弟模块 `1.0.0-SNAPSHOT` 制品），模块级命令不带 `-am` 会因依赖解析失败；`-am` 会连带扫描上游模块的既有 checkstyle 债务，因此 checkstyle 在 `-N install` 父 POM 后单模块执行。
- 未在真实「1.1.5 建库 → 1.16.2」库上重跑升级验证：本地只有 1.16.2 全新库；复现依赖消费方（`baohan-system`）提供的旧库。用例已按「目标行存在 + Registry 为空」构造等价条件。
- `ADOPT` 记录只说明 Registry 行是补建的，不改变后续同步语义；如果声明后续变更且 `sync_mode` 为 `SYNC_ALWAYS`，仍会按原逻辑覆盖目标行。
- 其他 handler（非 `AUTH_ROLE`）若在目标已存在时返回 `PRESERVED`，同样受益于本次修复；未逐一枚举验证。
