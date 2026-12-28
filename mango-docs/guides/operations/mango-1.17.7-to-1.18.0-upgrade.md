<!-- mango-release-upgrade-guide: generated -->
# Mango 1.17.7 → 1.18.0 升级指南

**适用对象：使用 Mango Maven 1.17.7 或更早版本的业务项目。** 本页由 Mango 发布计划自动生成；人按章节执行，Agent 按第 8 节逐项执行。

发布批次：`v2026.12.28-maven-1.18.0-release`。发布状态、完整制品校验和与不可变 Tag 以对应 GitHub Release 为准。

## 1. 本次升级范围

### Maven

- Maven / docs bundle：`1.17.7` → `1.18.0`
- 目标版本包含当前发布计划的全部 Maven 非应用坐标；不要只替换单个 starter。

### npm

`@mango/form@0.2.1`、`@mango/common@2.4.4`、`@mango/admin-extension@1.1.14`、`@mango/ai@1.2.15`、`@mango/auth@1.1.3`、`@mango/file@1.5.0`、`@mango/detail@1.1.20`、`@mango/grid-layout@1.0.40`、`@mango/grid-widgets@1.0.46`、`@mango/home@1.0.39`、`@mango/information@1.2.5`、`@mango/pmo@1.7.4`、`@mango/rbac@1.4.1`、`@mango/site-shell@2.0.12`、`@mango/system@1.2.0`、`@mango/admin-pages@1.3.12`、`@mango/calendar@1.0.69`、`@mango/cms@1.1.14`、`@mango/job@1.0.62`、`@mango/link@1.0.55`、`@mango/notice@1.0.75`、`@mango/numgen@1.0.70`、`@mango/payment@1.0.61`、`@mango/template@1.0.70`、`@mango/workflow@1.5.1`、`@mango/admin-shell@1.2.5`、`@mango/workflow-business-example@1.0.80`、`@mango/admin@2.0.21`、`@mango/cli@1.5.8`

| 包 | 升级前 | 升级后 |
|---|---:|---:|
| `@mango/form` | `0.2.0` | `0.2.1` |
| `@mango/common` | `2.4.3` | `2.4.4` |
| `@mango/admin-extension` | `1.1.13` | `1.1.14` |
| `@mango/ai` | `1.2.14` | `1.2.15` |
| `@mango/auth` | `1.1.2` | `1.1.3` |
| `@mango/file` | `1.4.4` | `1.5.0` |
| `@mango/detail` | `1.1.19` | `1.1.20` |
| `@mango/grid-layout` | `1.0.39` | `1.0.40` |
| `@mango/grid-widgets` | `1.0.45` | `1.0.46` |
| `@mango/home` | `1.0.38` | `1.0.39` |
| `@mango/information` | `1.2.4` | `1.2.5` |
| `@mango/pmo` | `1.7.3` | `1.7.4` |
| `@mango/rbac` | `1.4.0` | `1.4.1` |
| `@mango/site-shell` | `2.0.11` | `2.0.12` |
| `@mango/system` | `1.1.13` | `1.2.0` |
| `@mango/admin-pages` | `1.3.11` | `1.3.12` |
| `@mango/calendar` | `1.0.68` | `1.0.69` |
| `@mango/cms` | `1.1.13` | `1.1.14` |
| `@mango/job` | `1.0.61` | `1.0.62` |
| `@mango/link` | `1.0.54` | `1.0.55` |
| `@mango/notice` | `1.0.74` | `1.0.75` |
| `@mango/numgen` | `1.0.69` | `1.0.70` |
| `@mango/payment` | `1.0.60` | `1.0.61` |
| `@mango/template` | `1.0.69` | `1.0.70` |
| `@mango/workflow` | `1.5.0` | `1.5.1` |
| `@mango/admin-shell` | `1.2.4` | `1.2.5` |
| `@mango/workflow-business-example` | `1.0.79` | `1.0.80` |
| `@mango/admin` | `2.0.20` | `2.0.21` |
| `@mango/cli` | `1.5.7` | `1.5.8` |

## 2. 发布变更摘要

以下内容来自本批次发布说明；模块 README 是运行时事实源，若与本页冲突，以当前模块 README 为准。

### Fixed

- 修复平台应用同时声明文件/文件预览模块导致的重复模块告警和路由归属不稳定；网关模块声明冲突改为确定性归属，刷新失败时保留上一份可用路由快照。
- 修复模块路径 metadata 多路径声明在字段预算裁剪和网关显式配置下的校验缺口，新增 `check-module-metadata-paths.mjs` 纳入 PMO/Java 门禁。
- 修复文件预览引擎绝对公网 URL 被重复拼接预览前缀的问题。
- 修复角色数据范围 `includeChildren` 未传递到查询和服务层的问题。
- 修复工作流自动派单亲和游标和候选过滤错误，补充工作量派单策略及 SPI 扩展。
- 统一表单校验语义、错误信息与公共搜索面板状态行为，修复校验工具边界问题。

### Added

- 新增平台事件核心/起步依赖 `mango-platform-event-core`、`mango-platform-event-starter`、`ISystemEventService` / `SystemEventService` 与系统事件 API，并补充事件发布、订阅和自动配置测试。
- 新增实时能力 remote/server 拆分与条件自动配置，业务服务可仅依赖 remote starter，平台/单体应用负责提供实时服务端。
- 新增 `MangoPdfStampLocator` PDF 签章拖拽定位组件及文件预览令牌 API（内容、进度、产物）。
- 新增身份模块用户自助上岗/下岗、每日上岗日志、出勤 API/Feign 客户端与 `V9__user_attendance_open_unique.sql` 迁移。
- 新增工作流工作量自动派单策略（`TOTAL_TASKS`、`COMPLETED_TASK`、`COMPLETED_PROCESS`）、范围/破平枚举与 SPI 扩展点，并同步设计器节点配置。
- 新增个人出勤管理端页面入口与 RBAC 用户管理出勤展示；CLI 应用模板新增微服务拓扑和内部调用配置。

### Changed

- Maven 坐标由 `1.17.7` 升级到 `1.18.0`，发布全部 206 个非应用坐标（含新的平台事件与实时拆分模块、文件预览引擎和 PMO/文档制品）。
- npm 依赖闭包按 Changeset 升版并发布 29 个包：直接变更 `@mango/form`、`@mango/common`、`@mango/file`、`@mango/pmo`、`@mango/rbac`、`@mango/system`、`@mango/workflow`、`@mango/cli`，其余为依赖闭包同步升级。
- 网关 `mango.gateway.module-paths` 显式路径配置与模块元数据校验成为升级检查项；平台应用改用文件/预览 remote starter，避免重复模块所有权。
- 工作流契约新增 `WorkflowAutoAssignmentStrategy`、`WorkflowWorkloadDefinition`、`WorkflowWorkloadScope`、`WorkflowWorkloadTieBreaker` 兼容枚举值；`workflow-contract-fingerprint` 记录在 CHANGELOG 本批次章节。
- `@mango/pmo` 由 `1.7.3` 升级到 `1.7.4`，同步模块路径校验工具、POM 继承测试和业务 PMO baseline；`@mango/cli` 由 `1.5.7` 升级到 `1.5.8`，锁定 Maven `1.18.0` 与 PMO `1.7.4`。
- 用户出勤迁移为追加式约束，不删除或重命名已有表/列；既有审批策略和角色派单流程保持兼容。

## 3. 升级前检查

1. 确认数据库备份可恢复，尤其是 Resource Registry、Flyway history、Bootstrap receipt 和业务目标表。
2. 阅读当前版本对应的模块 README、能力地图和本文引用的专项指南。
3. 检查业务项目是否引用本批次删除或收紧的 API、配置、枚举、菜单或前端导出。
4. 记录当前 Maven、npm、CLI、PMO 版本以及构建锁文件；不要混用不同发布批次。
5. 先在预发布数据库执行只读检查，再进入维护窗口。

## 4. 依赖升级

### Maven

将业务项目 `backend/pom.xml` 的 Mango 版本锁定为：

```xml
<mango.version>1.18.0</mango.version>
```

同时确认 `io.mango:mango-docs-bundle:1.18.0` 可从 consume registry 解析。

### npm / CLI

按发布计划整体升级 npm 闭包，不要只升级聚合包：


`@mango/form@0.2.1`、`@mango/common@2.4.4`、`@mango/admin-extension@1.1.14`、`@mango/ai@1.2.15`、`@mango/auth@1.1.3`、`@mango/file@1.5.0`、`@mango/detail@1.1.20`、`@mango/grid-layout@1.0.40`、`@mango/grid-widgets@1.0.46`、`@mango/home@1.0.39`、`@mango/information@1.2.5`、`@mango/pmo@1.7.4`、`@mango/rbac@1.4.1`、`@mango/site-shell@2.0.12`、`@mango/system@1.2.0`、`@mango/admin-pages@1.3.12`、`@mango/calendar@1.0.69`、`@mango/cms@1.1.14`、`@mango/job@1.0.62`、`@mango/link@1.0.55`、`@mango/notice@1.0.75`、`@mango/numgen@1.0.70`、`@mango/payment@1.0.61`、`@mango/template@1.0.70`、`@mango/workflow@1.5.1`、`@mango/admin-shell@1.2.5`、`@mango/workflow-business-example@1.0.80`、`@mango/admin@2.0.21`、`@mango/cli@1.5.8`

```bash
pnpm install
pnpm exec mango pmo check --locked
pnpm exec mango docs pull
```

CLI 生成项目使用本批次的 `@mango/cli`；不要用旧的全局 CLI 覆盖项目内锁定版本。

## 5. 数据库与启动验证

1. 备份后启动一次升级候选，等待 Flyway 与 Resource Bootstrap 完成。
2. 确认所有新增迁移成功，Bootstrap receipt 最终为 `FINALIZED`。
3. 对 Resource Registry 检查唯一键、同步模式、归属字段和冲突诊断。
4. 对业务模块执行本文第 2 节涉及的专项验证；迁移失败或身份冲突时停止，不要通过手工修改 Flyway history 绕过。

## 6. 业务回归

- 后端 API、配置、权限、菜单、初始化数据和租户边界。
- 前端构建、路由、页面注册、公开站点和已变更的 npm 导出。
- CLI 生成项目、PMO baseline、docs bundle 和 clean consumer。
- 对本批次 release notes 的 `Fixed`、`Added`、`Changed` 项逐项保留验证证据。

## 7. 回滚边界

- 已发布的 Maven/npm 坐标不可覆盖，只能发布新版本或回退消费者依赖。
- 数据库迁移是否可逆以对应模块 README 为准；不可逆数据操作需要在升级前完成归档或备份。
- 代码回退不等于数据回滚；保留升级前数据库快照、Bootstrap receipt、迁移日志和前端构建产物。

## 8. Agent 执行清单

| 步骤 | 动作 | 通过判据 | 停止条件 |
|---|---|---|---|
| 1 | 读取能力地图、模块 README、本文和专项升级指南 | 当前事实源与目标版本一致 | 文档冲突，先报告，不套用历史路径 |
| 2 | 盘点 API、配置、枚举、前端导出和数据库迁移影响 | 形成命中清单 | 发现破坏性引用未给出迁移方案 |
| 3 | 备份数据库和构建锁文件 | 可恢复证据已保存 | 无可验证备份 |
| 4 | 升级 Maven/npm/CLI 全闭包 | 依赖解析、构建与锁文件通过 | peer 冲突、坐标解析失败或混批次 |
| 5 | 执行迁移并启动 Bootstrap | Flyway 成功，receipt=FINALIZED | 迁移失败、冲突、ownership 未证明项未处理 |
| 6 | 执行 API、前端、CLI 和业务回归 | release notes 变更项均有证据 | 任一关键回归失败 |
| 7 | 保存升级证据并决定放行 | 命令、版本、日志、结果齐全 | 缺证据不要宣告完成 |

## 9. 关联记录

- GitHub Release：<https://github.com/HardyDou/mango/releases/tag/v2026.12.28-maven-1.18.0-release>
- 发布说明：仓库根目录 `CHANGELOG.md` 的本批次章节。
- 计划文件：
  - Release plan：`mango-ui/.changeset/release-plan.json`
  - Catalog：`mango-catalog/catalog.lock.json`
- 版本事实源：`mango-ui/packages/mango-cli/release-versions.json`
