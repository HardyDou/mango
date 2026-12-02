# 标准交付记录

> Issue [#1509](https://github.com/HardyDou/mango/issues/1509) B 部分：`unmatched → LOGIN` 的 fail-open 默认值需要一个**默认关闭**的严格开关。

## 1. 元数据

- 任务 ID：#1509（B）
- 交付模式：STANDARD
- 需求影响：L2 - 未登记接口的默认访问模式决定"任意登录用户能否调用"，属授权边界
- 方案风险：L2 - 改动运行时授权决策的默认分支，影响所有未登记路径
- 最终风险：L2
- 工作区决策：CREATE（分支 `fix/1509-b-strict-unmatched`，worktree `/data/work/mango/mango-1509-b-strict-unmatched`）

## 2. 目标与范围

- 目标：给「未命中任何已登记 API 资源」的请求提供一条显式收紧通道，**默认保持既有 `LOGIN` 语义**，开关打开后按拒绝处理。
- 成功条件：默认配置下 `unmatched` 行为与 1.16.3 逐字节一致；`mango.access.deny-unmatched=true` 后同一请求被拒绝；已命中资源（含 `PUBLIC`/`LOGIN`/`PERMISSION`、含人工接管）的判定不受开关影响。
- 处理范围：`ApiResourceAccessProperties` 新增开关；`ApiResourceAuthorizationManager` 的默认分支改为读开关；对应单测。
- 不处理范围：不改登记路径（不自动补登记、不写库）、不改 `authorization_api_resource` 表、不给管理端点自身加鉴权（#1515）、不改 `@ApiAccess` 的运行时语义（注解仍不在运行时生效）。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 任意 HTTP 请求 | 未命中已登记资源，开关为默认 `false` | 与既有行为一致：匿名拒绝、已登录放行 | 无 | `denyUnmatched=false` 时匿名 `false`、已登录 `true` |
| R2 | 任意 HTTP 请求 | 未命中已登记资源，`mango.access.deny-unmatched=true` | 一律拒绝（按 `INTERNAL` 处理） | 拒绝即 403，不抛异常 | 开关为 `true` 时匿名与已登录均 `false` |
| R3 | 命中已登记资源的请求 | 任意开关取值 | 判定完全由资源行决定，不受开关影响 | 失败语义不变 | 既有 `PUBLIC`/`LOGIN`/`PERMISSION`/人工接管的用例全部保持通过 |
| R4 | 外部网关路径与内部控制路径 | 两条解析路径都未命中 | 与 R1/R2 同一判定 | 无 | 路径解析规则不变 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1、R2 | 新增布尔开关 `mango.access.deny-unmatched`（默认 `false`），而不是改默认值或改 `ApiResourceAccessMode` 枚举。理由：升级即改行为会打断存量部署；开关默认关、由使用方显式收紧 | `ApiResourceAccessProperties` | 删除开关字段与分支 |
| D2 | R3 | 判定依据是决策对象上的 `matched` 标志，而不是 `accessMode == null`。理由：远端 `resolveAccessDecision` 与本地 `unmatched(...)` 都会填 `LOGIN`，只看 `accessMode` 无法区分「未命中」与「命中了 LOGIN 行」 | `ApiResourceAuthorizationManager.resolveAccessMode` | 回退该提交 |
| D3 | 全部 | 开关只影响运行时决策，不影响登记、不影响缓存刷新、不引入新的数据库读写 | 无 | 无需回滚 |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| I1 | D1 | 1 | `mango/mango-platform/mango-authorization/mango-authorization-resource-access-starter/src/main/java/io/mango/authorization/resource/access/ApiResourceAccessProperties.java` | 新增 `denyUnmatched` 字段与访问器，默认 `false` |
| I2 | D2 | 2 | `mango/mango-platform/mango-authorization/mango-authorization-resource-access-starter/src/main/java/io/mango/authorization/resource/access/ApiResourceAuthorizationManager.java` | `check` 经 `resolveAccessMode(decision)` 取模式：`matched` 用资源行，未命中读开关 |
| I3 | R1、R2 | 3 | `mango/mango-platform/mango-authorization/mango-authorization-resource-access-starter/src/test/java/io/mango/authorization/resource/access/ApiResourceAuthorizationManagerTest.java` | 新增 `unmatchedRequestShouldFollowConfiguredDefault`，同时覆盖默认关与严格开 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 |
|---|---|
| R1、R2 | `ApiResourceAuthorizationManagerTest#unmatchedRequestShouldFollowConfiguredDefault`：`denyUnmatched=false` 时匿名 `false`/已登录 `true`；`true` 时两者均 `false` |
| R3 | 既有 `publicResourceShouldAllowAnonymousAccess`、`loginResourceShouldRequireAuthenticatedRequest`、`permissionResourceShouldRequireMatchingPermission`、`externalPathDecisionMatrixCoversAllResolutionRules` 全部通过 |
| R4 | `externalPathDecisionMatrixCoversAllResolutionRules` 中网关兜底与人工接管优先级不变 |

验证命令与结果：

- `mvn -B -pl mango-platform/mango-authorization/mango-authorization-resource-access-starter -am test -Dtest='io.mango.authorization.resource.access.**' -Dsurefire.failIfNoSpecifiedTests=false` → `Tests run: 9, Failures: 0, Errors: 0`
- `mvn -B -q -pl mango-platform/mango-authorization/mango-authorization-resource-access-starter checkstyle:check` → 无违规

## 7. 例外与剩余风险

- 开关默认关闭意味着**默认仍是 fail-open**；打开它的部署必须同时确认所有需要访问的接口都已登记，否则会立刻出现 403。该风险由使用方按部署矩阵评估，本文不改默认值。
- `@ApiAccess` 仍然只在扫描期生效，运行时不受本开关影响；管理端点自身缺运行时鉴权的问题在 #1515 单独修。
- 未处理：未登记接口的**自动登记**（属登记链路变更，另案）。
