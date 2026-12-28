# 租户字典配置为空排障

> 出勤自助上岗/下岗影响说明（无影响）：本次复用 `mango_user_attendance` 既有表，不改变租户、字典、系统配置或初始化数据，上岗状态读取不改变租户字典排障路径。

> 影响面说明：本次新增的信息采集微前端只增加一个运行时模块声明，不改变 RBAC 菜单、按钮权限与租户字典的接口、数据结构或排查路径，本页内容仍然适用。

> Infra 边界清理影响说明：本次移除 infra 纯库的模块注册元数据并迁移平台能力，不改变租户、字典、系统配置或初始化数据行为，本页排查路径不变。

## 1. 适用场景

业务页面中的字典、下拉、组织、用户、岗位、系统配置或初始化数据为空，且问题只在部分租户或部分账号出现。

> Issue #1083 影响说明：路由缓存开关不改变租户、字典、系统配置或初始化数据；字典为空仍按本页排查。

> Issue #983 影响说明：本次调整不改变租户、字典、系统配置或资源初始化；文件上传超时配置不影响本排障路径。

> Issue #1084 / #1158 影响说明：老库 `resource_registry.tenant_id` 为空时，Resource Registry 兼容同步和完整 FINALIZE 都不猜测租户。所有声明了租户执行字段的 Handler（至少 `IDENTITY_USER`、`AUTH_SUBJECT_ROLE`）在调用前统一跳过无法安全推导租户的历史缺失资源，只告警、保持 Registry 原状态、不阻断 Bootstrap，也不能被当作租户基础数据异常而删除。
> Issue #1087 影响说明：资源登记冲突（同一 `resourceType + bizKey` 的历史 `resourceId` 与当前声明不一致）仍然 fail-closed，本 FAQ 的租户数据结论不变；区别只是失败信息会一次列出全部冲突，按 `mango-resource/README.md` 14.1 清理后重试。清理是无损的：新登记行会复用原 `target_id` 指向的目标数据。若 `V3__normalize_resource_registry_unique_keys.sql` 因物理重复行失败，按同文件 14.2 恢复（清理重复行 + 删除 `success=0` 的历史行）；`fail-on-conflict=false` 不能用来绕过。

> Issue #1087 影响说明：本次只补全资源登记冲突的报错信息与排查说明（见 Resource README 14.1），不改变租户、字典、系统配置、资源初始化或权限判定行为。

> Issue #13 影响说明：模块被 `mango.persistence.flyway.modules.<module>.enabled=false` 关闭时，该模块的 Resource 声明（含指向字典/组织/系统配置的声明）会整体跳过，并输出 `Skipping portable resource declarations of disabled module` 告警；此时数据为空属模块未启用的预期结果，先确认该模块开关再按本页排查。

> Issue #1317 影响说明：字典、组织、岗位、打印模板与通知渠道的声明写入主键改为按业务键派生（见各模块 README 声明章节），只影响冷基线重放的主键稳定性；字典、组织、岗位为空或加载失败的排查结论不变，已存在的数据行主键也不迁移。

> Issue #1095 影响说明：`bootstrap finalize` 不再重复停用已 `REMOVED` 的历史资源，缺失资源停用失败只告警跳过、不阻断启动（见 Resource README 14.1）；租户、字典、系统配置、资源初始化与权限判定结果不变。

> 部署形态提示：信息采集改成独立进程后（`mango-information-app`，`/information/**` 由网关分流），本页描述的接口与权限行为不变；单体的 `-Dwithout-information` 只影响哪些进程提供 `/information/**`，不影响权限码、资源注册或字典读取语义。见[信息采集独立部署](../operations/information-standalone-deployment.md)。

## 2. 阅读顺序

| 顺序 | 文档                                                                                     | 关注点                                              |
| ---- | ---------------------------------------------------------------------------------------- | --------------------------------------------------- |
| 1    | [Identity 后端 README](../../../mango/mango-platform/mango-identity/README.md)           | 用户、账号、租户身份                                |
| 2    | [Org 后端 README](../../../mango/mango-platform/mango-org/README.md)                     | 组织、岗位、组织树                                  |
| 3    | [System 后端 README](../../../mango/mango-platform/mango-system/README.md)               | 系统配置、字典、参数                                |
| 4    | [Issue #184 数据治理设计](../../designs/2026-07-01-issue-184-data-governance-design.md)  | Flyway、Resource、demo、`INIT_ONLY` 和外部 SQL 边界 |
| 5    | [Resource 后端 README](../../../mango/mango-platform/mango-resource/README.md)           | 资源声明同步、demo 隔离和运行时保留策略             |
| 6    | [Access 后端 README](../../../mango/mango-platform/mango-access/README.md)               | 接口访问和数据权限上下文                            |
| 7    | [Authorization 后端 README](../../../mango/mango-platform/mango-authorization/README.md) | 菜单、角色和权限资源                                |
| 8    | [@mango/admin-shell README](../../../mango-ui/packages/admin-shell/README.md)            | 登录态、租户切换、上下文透传                        |

## 3. 接入检查点

| 环节       | 检查点                                                                                                                                                                                                 |
| ---------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 租户上下文 | 当前登录用户的 tenantId 与业务数据 tenantId 一致                                                                                                                                                       |
| 请求透传   | 请求头或上下文中租户信息已透传到后端                                                                                                                                                                   |
| 基础数据   | 目标租户已初始化所需字典、配置、组织或岗位数据                                                                                                                                                         |
| 数据过滤   | 查询接口没有被数据权限、组织范围或状态字段过滤掉                                                                                                                                                       |
| 前端参数   | 前端查询参数没有带错 appCode、dictCode、domainCode 或 status                                                                                                                                           |
| 初始化边界 | DDL 和大 SQL 由 Flyway 处理；正式小资源由 Resource `META-INF/mango/resources/` 处理；demo 资源由 `META-INF/mango/demo/` 且默认禁用；运行时可修改但升级要保留的数据使用 `INIT_ONLY` 或业务开通/导入流程 |

## 4. 最小闭环

1. 用目标租户账号登录。
2. 打开同一页面并记录请求中的 tenantId 或租户上下文。
3. 直接调用对应后端查询接口，确认返回数据和页面一致。
4. 补齐租户基础数据后重新登录验证。
5. 用另一个租户账号复测，确认数据隔离符合预期。

## 5. 常见失败

| 现象                         | 优先检查                                 |
| ---------------------------- | ---------------------------------------- |
| 平台租户有数据，业务租户为空 | 租户开通流程、业务导入任务、租户应用绑定 |
| 用户下拉为空                 | identity 用户状态、组织关系、租户上下文  |
| 组织树为空                   | org 初始化数据、组织状态、父子关系       |
| 字典项为空                   | system 字典编码、状态、租户维度          |
| 切换租户后仍显示旧数据       | 前端缓存、登录态刷新、请求头租户 ID      |

## 6. 验证命令

后端验证使用 Java 21。Org/System 的编译基线统一和 Resource 测试目录校准不改变公开 API、配置、菜单、权限、租户过滤、页面、启动或基础数据运行时语义；本场景仍按上文检查租户上下文及正式资源初始化，不通过测试 fixture 补生产数据。

```bash
mvn -f mango/pom.xml -pl mango-platform/mango-identity,mango-platform/mango-org,mango-platform/mango-system,mango-platform/mango-resource -am test
pnpm -F @mango/system build
pnpm -F @mango/admin-shell build
```

模块验证入口：

- [Identity 验证方式](../../../mango/mango-platform/mango-identity/README.md)
- [Org 验证方式](../../../mango/mango-platform/mango-org/README.md)
- [System 验证方式](../../../mango/mango-platform/mango-system/README.md)
- [Resource 同步规则](../../../mango/mango-platform/mango-resource/README.md#10-同步规则)
- [Access 验证方式](../../../mango/mango-platform/mango-access/README.md)
- [Authorization 验证方式](../../../mango/mango-platform/mango-authorization/README.md)
- [数据初始化与停机升级治理](../../designs/2026-07-01-issue-184-data-governance-design.md)

### 账户类型字典与菜单套餐清理的影响说明

`V6__purge_deprecated_account_type_dicts.sql`（`mango-system`）会物理删除 `auth_actor_type` 中已弃用的 `TENANT_USER`/`PARTNER_USER`/`FINANCIAL_USER`，以及随登录域下线而失效的 `auth_realm` 字典。该清理不改变本页描述的行为：账户类型只影响「终端应用允许哪些主体登录」与角色/权限过滤，不影响菜单渲染与按钮权限判定；若库中仍有角色或成员引用被删除的类型值，登录时按「允许类型不匹配」拒绝（`1425`），需在应用管理的登录上下文里改回 `INTERNAL_USER`/`CUSTOMER_USER`。

## 7. 关联规则

- [能力说明维护规范](../../../mango-pmo/rules/08-capability-docs.md)
- [AI 交付质量规则](../../../mango-pmo/rules/05-ai-delivery-quality.md)

## 8. 历史变更

详细版本影响见[租户基础数据排障历史索引](../../changelog/business-integration/tenant-dict-config-empty.md)。

> Issue #1098 影响说明：资源声明的 `sync-mode` 收敛为 `SYNC_ALWAYS` / `SYNC_ONCE`（旧值 `AUTO`、`INIT_ONLY`、`MANUAL`、`LOCKED` 仍可读取并映射）。本场景涉及的数据初始化、租户边界、权限判定与页面行为不变。

> Issue #1098 认领修正：来源（app/service/module）漂移的历史行现在按身份（`resourceId` + 类型 + `bizKey`）认领并恢复正常同步；无法证明归属的行保持原状，并在 finalize 汇总输出。租户、字典、系统配置与权限判定结果不变。

> Issue #1098 影响说明：资源登记行新增 `ownership`，`MANUAL_TAKEOVER` 与 `UNKNOWN` 行不再被声明覆盖或停用；本场景的数据初始化、租户边界与权限判定结果不变。

> Issue #1111 影响说明：`V5__normalize_legacy_resource_sync_modes.sql` 只把 `resource_registry.sync_mode` 的历史持久化值收敛为 `SYNC_ALWAYS` / `SYNC_ONCE`，不重放 Resource Handler，不修改字典、系统配置、租户数据、目标资源表或权限关系；本场景的数据初始化和租户边界不变。

> Issue #1110 影响说明：完整 `FINALIZE` 的缺失资源回收只作用于同一来源范围内可证明归属的 Resource 登记；`UNKNOWN`、`SYNC_ONCE` 和 `MANUAL_TAKEOVER` 仍受保护，不改变租户、字典、系统配置或数据隔离排障结论。

> Issue #1134 影响说明：Shell 验证码演示页仅调整验证码生成入口和展示文案，不改变租户上下文、字典、系统配置或基础数据；本 FAQ 的租户和字典排障步骤保持不变。

> Issue #1158 影响说明：Maven `1.1.5` 起，`resource_registry` 中 `tenant_id` 为空的历史行在同步与 `FINALIZE` 清理时只输出 `Mango resource missing disable skipped: tenant scope is unavailable` 告警并跳过，不猜测租户、不调用 Resource Handler、不修改该行，`fail-open=false` 下应用仍可完成启动。看到该告警不需要清库、补写 `tenant_id` 或改 Bootstrap 审计表；真实租户行的清理失败仍保持 fail-closed。本 FAQ 的租户、字典与基础数据排障步骤不变。

> Issue #971 影响说明：新增系统字典 `integration_connector_category`（支付/消息/身份/文件/其他），随 `system-common-dict.yml` 声明同步；`integration_connector` 与 `authorization_*` 表一致列入租户自动过滤排除表，`integration_credential`、`integration_instance` 等业务表仍带 `tenant_id` 并受租户隔离。字典为空或租户上下文缺失时仍按本页步骤排查。

> Issue #1182 影响说明：`@mango/admin-shell` 顶部铃铛与站内信详情改为按「目标 → `fallbackTargetKey` → 消息中心」解析消息按钮跳转，解析不到时退到消息中心。本场景涉及的菜单、页面 key、按钮权限码、接口鉴权、租户隔离和权限判定结果不变。

> 微服务拓扑配置影响说明（`mango.microservice` / `mango.resource.sync.modules`）：本次只改变"服务地址、模块归属、网关业务前缀、内部调用令牌"的声明方式，**不改变**租户字典相关的菜单、页面 key、按钮权限码、接口鉴权、租户隔离与权限判定结果；本页排查步骤照旧。

> 模块清单推导影响说明（`mango.persistence.flyway.allow-undeclared-modules`、`mango.microservice.strict`）：迁移模块与模块归属改为以 classpath / 拓扑推导，声明不一致时默认只打 WARN（严格模式需显式打开）。本页涉及的租户字典、基础数据同步与排查步骤不变；启动日志新增的 WARN 不影响字典数据本身。

> 壳外观配置影响说明（`runtime-config.json` 的 `theme`/`layout`）：本次只新增「按部署换主色与布局开关」的配置入口，**不改变**菜单树、页面 key、按钮权限码、接口鉴权与权限判定结果；菜单/按钮看不到或点不动仍按本页步骤排查，与壳配色无关。

> 文件服务独立部署影响说明（`mango-file-app`）：本次只把文件能力的部署入口从平台进程拆出，`/file/**` 的接口路径、菜单、按钮权限码、访问模式（`LOGIN`/`INTERNAL`）与租户隔离均不变；文件服务未起或未在网关声明路由时表现为 `/file/**` 不可达，与字典/租户数据无关。

## 显式无影响说明（模块寻址收敛）

模块寻址的编号归一化与路径拼接收敛到 `mango-infra-module-api` 的 `ModuleCodes` / `ModulePaths`，
只影响网关路由前缀生成与模块间调用的目标地址，**不改变**租户隔离、字典解析链路与
`tenant-dict-config-empty` 所述的任何配置项；本文档的排查步骤与结论保持有效。

## Issue #1636 影响说明

identity 新增 `user_attendance` 迁移和出勤维护接口，出勤记录按当前租户隔离；无记录不代表不在岗，默认正常上班，不修改租户、字典或系统配置初始化。工作流运行时派单开关读取系统参数失败时回退节点静态配置，不阻断现有字典和配置排查。

> Issue #1632 / #1633 影响说明：realtime 与平台事件拆分只调整平台能力归属、`/system/events` 模块路由和实时传输宿主；菜单、按钮权限、租户隔离、字典、系统配置初始化与排查路径保持不变。
