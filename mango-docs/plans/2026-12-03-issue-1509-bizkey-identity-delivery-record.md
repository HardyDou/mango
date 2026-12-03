# 标准交付记录

> Issue [#1509](https://github.com/HardyDou/mango/issues/1509)：登记身份改为 `biz_key`，存量漂移库不再"删旧行、插新行"。

## 1. 元数据

- 任务 ID：#1509（身份化修复，接续 A 部分 #1514）
- 交付模式：STANDARD
- 需求影响：L2 - 改动资源登记的身份判定与冲突判定，影响启动期回收与资源行归属
- 方案风险：L2 - 触及登记行匹配、冲突校验与回收守卫三处，均在启动同步链路
- 最终风险：L2
- 工作区决策：CREATE（分支 `fix/1509-bizkey-identity`，worktree `/data/work/mango/mango-1509-bizkey-identity`）

## 2. 目标与范围

- 目标：资源登记身份以 `biz_key` 为准。存量库的历史 `resource_id`（由旧输入写入、与当前 `stableResourceId` 不可复现）不再导致同一资源被反复"删旧插新"。
- 成功条件：存量行在同 `biz_key` 声明下被**原地更新**，`resource_id` 保持原值；FINALIZE 回收不再命中这些行；不同来源应用/服务抢占同一 `biz_key` 仍按冲突失败。
- 处理范围：`ResourceRegistryService` 的行查找（`syncOne` / `prepareActiveDeclaration` / `saveActiveSyncResult` / `syncContexts`）、`disableMissing` 守卫、`validateRegistryConflicts` 冲突判据。
- 不处理范围：不改 `resource_registry` 表结构、不新增列/迁移、不迁移存量 `resource_id`、不改 `stableResourceId` 配方、不新增唯一键、不改 `#1517` 的跨模块同路径行为。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 启动同步 / 远端同步 | 库里已有同 `biz_key` 行，其 `resource_id` 与现算值不同（存量漂移） | 视为同一资源：原地更新版本、hash、目标，`resource_id` 不变 | 无 | 行数不增；`resource_id` 仍为旧值；`resource_version` 更新 |
| R2 | FINALIZE 回收 | 漂移行在本次声明集合内 | 不被回收，保持 `ACTIVE`，无 `DISABLE` 同步日志 | 无 | `status = ACTIVE`；`disableLogCount = 0` |
| R3 | 冲突校验 | 同 `biz_key` 已被**不同** app/service 占用 | 仍按冲突失败（`RESOURCE_CONFLICT`），不静默接管 | fail-closed，不改数据 | 异常消息含两个 `resourceId` 与来源 |
| R4 | 回收守卫 | 行属于本轮 `RUNTIME_EVENTUAL` 声明（#1514 语义） | 行为不变：不回收 | 无 | 既有 `finalizeKeepsRuntimeEventualDeclarations` 通过 |
| R5 | 全部既有同步路径 | 任意 | 无回归 | 无 | `mango-resource-core` 93 个用例通过 |
| R6 | FINALIZE 回收 | 某模块声明数为 0，但本轮回收了该模块的行 | 语义不变（照旧回收），并打 WARN 留痕 | 无 | WARN 含 `module=`、`declared=0`、`reclaimed=`；`moduleWithEmptyDeclarationStillReclaimsExistingRows` 通过 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1 | 新增 `findDeclarationRow`：先按 `(resourceType, bizKey)` 查快照，查不到再回落到 `resourceId`。理由：`biz_key` 是读写两侧共享的可读键，且不受 hash 配方与输入漂移影响；回落保证干净库行为不变 | `ResourceRegistryService` 四处行查找 | 回退该提交 |
| D2 | R2 | 回收守卫由「`resource_id` 集合」改为「`(resourceType, bizKey)` 身份集合」（含 `seenBizKeys` 与运行时声明的 bizKey），`resource_id` 守卫保留作为兜底 | `disableMissing`、`doSync` | 回退该提交 |
| D3 | R3 | 冲突判据收紧为「同 `biz_key` 且**来源不同**」才失败；同来源同 `biz_key` 不同 id 视为历史漂移，走 D1 原地更新 | `validateRegistryConflicts` | 回退该提交 |
| D5 | R6 | 不改回收语义，只在「声明数为 0 且回收行数 > 0」时打 WARN。理由：「该模块确实没有资源」与「声明加载失败」在代码里同形，日志是事后唯一能分辨的线索；若改为跳过回收，等于废掉「模块声明清空后残留行被回收」的既有能力 | `ResourceRegistryService.disableMissing` | 回退该提交 |
| D4 | 全部 | 不迁移存量 `resource_id`：身份已改用 `biz_key`，id 退化为内部标识，迁移只会引入跨表引用风险（`resource_change_log` / `resource_sync_log` / 缓存）且零收益 | 无 | 无需回滚 |

## 5. 实施清单

- I1：`ResourceRegistryService` 新增 `findDeclarationRow`，替换 `syncOne`、`prepareActiveDeclaration`、`saveActiveSyncResult`、`syncContexts` 的行查找。
- I2：`doSync` 收集 `seenBizKeys`；`disableMissing` 增加 bizKey 守卫；`runtimeDeclaredResourceIds` 改为 `runtimeDeclaredBizKeys`（按 `(resourceType, bizKey)` 身份）。
- I3：`validateRegistryConflicts` 仅在来源不同时报冲突。
- I4：新增用例 `legacyResourceIdRowIsUpdatedInPlaceByBizKey`、`legacyResourceIdRowSurvivesFinalizeCleanup`。
- I5：`disableMissing` 增加 `declaredCountByModule` 入参与 `reclaimedByModule` 统计，声明为 0 且回收 > 0 时打 WARN；新增 `moduleWithEmptyDeclarationStillReclaimsExistingRows` 锁住「模块非空 + 声明为空 → 仍然回收」。

## 6. 验收映射与结果

| 要求 ID | 验证方式 |
|---|---|
| R1 | `legacyResourceIdRowIsUpdatedInPlaceByBizKey`：改写库中 `resource_id` 为 `867381291693832837` 后同步 v2，断言行数 1、`resource_id` 未变、`resource_version = 2`、目标表 title 更新 |
| R2 | `legacyResourceIdRowSurvivesFinalizeCleanup`：漂移行在 FINALIZE 声明集合内，断言 `status = ACTIVE` |
| R3 | 既有 `ResourceRegistrySyncServiceIntegrationTest` 冲突类用例通过（`validateRegistryConflicts` 来源判据未放宽） |
| R4 | 既有 `finalizeKeepsRuntimeEventualDeclarations` 通过 |
| R5 | `mvn -pl mango-platform/mango-resource/mango-resource-core test -Dtest='io.mango.resource.core.**'` → 93 tests, 0 failures；负向对照（回退主代码）→ 两个新用例失败 |
| R6 | `moduleWithEmptyDeclarationStillReclaimsExistingRows`：模块 `guarantee` 非空、声明为空、库中 1 行 → 断言 `status = REMOVED`、`disableLogCount = 1`；同次运行日志出现 `module=guarantee, declared=0, reclaimed=1` |

## 7. 例外与剩余风险

- 原第四条「声明集合为空时跳过回收」**已从定稿移除**（CTO 决策 A）：`ResourceRegistryRepository.listBySourceAndModules` 在模块域为空时已返回空列表，回收本就是 no-op；而「模块域非空 + 声明为空」是「该模块确实没有资源」的既有语义，改为跳过等于废掉「模块声明清空后残留行被回收」的能力。改为 D5 的 WARN 留痕。
- 剩余风险 1：`resource_id` 保持原值意味着它与现算值长期不一致；任何仍以 `resource_id` 做关联的外部系统会看到旧值（这是既定取舍，D4）。
- 剩余风险 2：`#1517` 的「跨模块同路径」选行仍由最小 id 决定，本单不改变该行为。
