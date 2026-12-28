# 按钮权限不显示排障

> 出勤自助上岗/下岗影响说明（无影响）：本次新增自助接口使用 LOGIN 访问模式，管理员出勤接口复用 `system:user:query` / `system:user:edit`；未新增或修改按钮权限码与授权资源结构，本页按钮权限排查路径不变。

> 影响面说明：本次新增的信息采集微前端只增加一个运行时模块声明，不改变 RBAC 菜单、按钮权限与租户字典的接口、数据结构或排查路径，本页内容仍然适用。

> Infra 边界清理影响说明：本次移除 infra 纯库的模块注册元数据并迁移平台能力，不改变按钮权限码、API 权限判定和授权资源，本页排查路径不变。

> Issue #1632 / #1633 影响说明：realtime 与平台事件拆分只调整平台能力归属、`/system/events` 模块路由和实时传输宿主，不改变按钮权限码、API 权限、授权资源或排查路径，本页内容仍然适用。

## 1. 适用场景

用户能打开页面，但新增、编辑、删除、导出、审批等按钮不显示或点击后返回无权限。

> Issue #977 影响说明：数据权限 Grant 默认关闭（`mango.data-grant.enabled=false`，半成品未完成项 #1420），关闭态下详情接口完全按原有 `@ApiAccess` 判定，不产生 404/403 新分支；按钮权限码、API 权限与授权资源均未变化。

> Issue #1073 影响说明：信息表单提交只对绑定平台字典的字段做值域校验，静态 `options` 仅用于渲染建议项，不改变按钮权限、API 权限与授权资源判定。

> Issue #14 影响说明：本次只调整探针路径的 IP 白名单规则与 CIDR 写法校验，不改变按钮权限码、API 权限、授权资源或菜单缓存。

> Issue #1083 影响说明：页面菜单默认开启路由缓存，只影响页签切换后的页面状态；按钮权限码、API 权限和授权资源均未变化。

> Issue #983 影响说明：本次调整不改变按钮权限、API 权限或授权资源；文件上传超时错误仍沿用现有权限链路。

> Issue #977 影响说明：本次新增无状态数据权限 Grant（列表签发、详情校验），不改变按钮权限码、API 权限、授权资源与菜单缓存，也不改变启动日志中的权限装配顺序（新增的只是 Grant 姿态日志），跨域部署下 `mango.web.cors.allowed-headers` 需要包含 `X-Mango-Data-Grant`，否则浏览器不会回传该请求头。 多域页面可在一个请求里回传多个域令牌，服务端只采信与当前接口数据域一致的令牌、其余跳过，本页的菜单排查步骤不变。

> 部署形态提示：信息采集改成独立进程后（`mango-information-app`，`/information/**` 由网关分流），本页描述的接口与权限行为不变；单体的 `-Dwithout-information` 只影响哪些进程提供 `/information/**`，不影响权限码、资源注册或字典读取语义。见[信息采集独立部署](../operations/information-standalone-deployment.md)。

- 网关报 `503 访问策略服务暂不可用` 时，先确认 `GET /authorization/api-resources/access-decision` 在库内是 `PUBLIC`（该端点为匿名可查，只回访问模式，不回权限码）。

## 2. 阅读顺序

| 顺序 | 文档                                                                                     | 关注点                       |
| ---- | ---------------------------------------------------------------------------------------- | ---------------------------- |
| 1    | [Access 后端 README](../../../mango/mango-platform/mango-access/README.md)               | 接口权限、上下文、拦截边界   |
| 2    | [Authorization 后端 README](../../../mango/mango-platform/mango-authorization/README.md) | 权限资源、角色授权、菜单关系 |
| 3    | [@mango/rbac README](../../../mango-ui/packages/rbac/README.md)                          | 前端授权数据和管理页面       |
| 4    | [@mango/admin-shell README](../../../mango-ui/packages/admin-shell/README.md)            | 登录后权限集合和按钮指令     |

## 3. 接入检查点

| 环节         | 检查点                                                           |
| ------------ | ---------------------------------------------------------------- |
| 按钮资源     | 后端资源中存在按钮 permissionCode                                |
| 菜单关系     | 菜单资源与按钮权限存在父子关系                                   |
| 角色授权     | 角色管理「分配权限」弹框能看到按钮节点，且角色已绑定对应按钮权限 |
| 用户上下文   | 当前用户拥有该角色，且角色在当前租户和组织上下文内生效           |
| 登录态权限   | 登录后权限集合包含目标 permissionCode                            |
| 按钮展示规则 | 登录后 `buttonRules` 中目标按钮的 `displayRule` 执行结果为显示   |
| 前端判断     | 前端按钮使用的权限码与后端资源一致                               |
| 接口校验     | 接口层权限校验与前端按钮权限码一致或有清晰映射                   |

## 4. 最小闭环

1. 给测试角色授权目标菜单和按钮。
2. 用测试用户重新登录。
3. 打开页面确认按钮出现。
4. 点击按钮并确认接口返回业务成功或明确的业务校验错误。
5. 取消按钮授权后重新登录，按钮不可见或接口返回无权限。

## 5. 常见失败

| 现象                     | 优先检查                                                                                   |
| ------------------------ | ------------------------------------------------------------------------------------------ |
| 按钮完全不显示           | 前端 `v-auth` 或权限判断使用的 permissionCode                                              |
| 按钮显示但接口 403       | 接口权限注解、Access 上下文、后端授权集合                                                  |
| 管理员可见普通用户不可见 | 角色授权、用户角色绑定、组织/岗位限制                                                      |
| 菜单可见按钮不可见       | 菜单授权和按钮授权是否分开配置                                                             |
| 有按钮权限但按钮仍隐藏   | 按钮展示规则、`v-auth` 对象写法和页面传入的 `row` / `pageState` / `query` / `selectedRows` |
| 角色授权弹框看不到按钮   | 后端可分配菜单树是否返回按钮节点、按钮资源是否挂在页面菜单下                               |
| 重新授权后仍不生效       | 登录态权限缓存、前端刷新、token 重新获取                                                   |

## 6. 验证命令

```bash
mvn -f mango/pom.xml -pl mango-platform/mango-access,mango-platform/mango-authorization -am test
pnpm -F @mango/rbac build
pnpm -F @mango/admin-shell build
```

模块验证入口：

- [Access 验证方式](../../../mango/mango-platform/mango-access/README.md)
- [Authorization 验证方式](../../../mango/mango-platform/mango-authorization/README.md)
- [RBAC Frontend 验证方式](../../../mango-ui/packages/rbac/README.md)
- [Admin Shell 验证方式](../../../mango-ui/packages/admin-shell/README.md)

### 账户类型字典与菜单套餐清理的影响说明

`V6__purge_deprecated_account_type_dicts.sql`（`mango-system`）会物理删除 `auth_actor_type` 中已弃用的 `TENANT_USER`/`PARTNER_USER`/`FINANCIAL_USER`，以及随登录域下线而失效的 `auth_realm` 字典。该清理不改变本页描述的行为：账户类型只影响「终端应用允许哪些主体登录」与角色/权限过滤，不影响菜单渲染与按钮权限判定；若库中仍有角色或成员引用被删除的类型值，登录时按「允许类型不匹配」拒绝（`1425`），需在应用管理的登录上下文里改回 `INTERNAL_USER`/`CUSTOMER_USER`。

## 7. 关联规则

- [能力说明维护规范](../../../mango-pmo/rules/08-capability-docs.md)
- [AI 编码红线](../../../mango-pmo/rules/03-ai-coding-redlines.md)

## 8. 历史变更

详细版本影响见[按钮权限排障历史索引](../../changelog/business-integration/permission-button-troubleshooting.md)。

> Issue #1098 影响说明：资源声明的 `sync-mode` 收敛为 `SYNC_ALWAYS` / `SYNC_ONCE`（旧值 `AUTO`、`INIT_ONLY`、`MANUAL`、`LOCKED` 仍可读取并映射）。本场景涉及的数据初始化、租户边界、权限判定与页面行为不变。

> Issue #1098 影响说明：资源登记行新增 `ownership`，`MANUAL_TAKEOVER` 与 `UNKNOWN` 行不再被声明覆盖或停用；本场景的数据初始化、租户边界与权限判定结果不变。

> Issue #1122 影响说明：`PERMISSION` 接口的权限标识和资源编码默认同值，权限标识页面会将两者合并展示。Controller 扫描结果优先使用 `@Operation.summary` 作为中文接口说明；固定声明与扫描命中同一方法、路径时固定声明优先，按钮权限判定和角色授权流程不变。

> Issue #1110 影响说明：通用资源回收仅在完整成功的 `FINALIZE` 快照中处理缺失资源，并按来源和 ownership 保护人工接管记录。`API_RESOURCE` 目标删除及授权缓存刷新不会改变按钮权限码、菜单授权关系或当前租户权限判定；本 FAQ 的按钮排障步骤保持不变。

> Issue #1134 影响说明：Shell 验证码演示页仅调整验证码生成入口和展示文案，不改变按钮权限码、接口权限或授权资源；本 FAQ 的按钮排障步骤保持不变。

> Issue #1158 影响说明：授权租户型 Resource Handler 明确声明 `tenantId` 执行范围，历史 `tenant_id IS NULL` 登记行在 Resource Registry FINALIZE 时只告警跳过，不调用 Handler、不修改登记行；按钮权限码、接口权限、授权资源和当前租户权限判定排障步骤不变。

> Issue #971 影响说明：集成应用新增接口权限码 `integration:connector:list|add|edit|status`、`integration:credential:list|add|rotate`、`integration:instance:list|add|edit|status|test`、`integration:maintenance:cleanup`，并挂在菜单 `integration:definition` / `integration:application` 的 `apiCodes` 上。原有按钮权限码、接口权限和授权关系不变；按钮无权限时仍按本页步骤排查。

> Issue #1182 影响说明：`@mango/admin-shell` 顶部铃铛与站内信详情改为按「目标 → `fallbackTargetKey` → 消息中心」解析消息按钮跳转，解析不到时退到消息中心。本场景涉及的菜单、页面 key、按钮权限码、接口鉴权、租户隔离和权限判定结果不变。
>
> Issue #1445 影响说明：平台内建角色 `ROLE_ADMIN` 改由正式资源初始化；按钮权限码、接口权限与授权关系不变，本页排查步骤照旧。

> 微服务拓扑配置影响说明（`mango.microservice` / `mango.resource.sync.modules`）：本次只改变"服务地址、模块归属、网关业务前缀、内部调用令牌"的声明方式，**不改变**按钮权限相关的菜单、页面 key、按钮权限码、接口鉴权、租户隔离与权限判定结果；本页排查步骤照旧。

> 壳外观配置影响说明（`runtime-config.json` 的 `theme`/`layout`）：本次只新增「按部署换主色与布局开关」的配置入口，**不改变**菜单树、页面 key、按钮权限码、接口鉴权与权限判定结果；菜单/按钮看不到或点不动仍按本页步骤排查，与壳配色无关。

> Issue #1636 影响说明：用户管理页新增出勤记录维护入口，接口走 identity 内部访问模式，不新增按钮权限码；流程撤回按同租户用户权限控制，不新增独立按钮权限码，按钮无权限时仍按本页步骤排查。

> Issue #1650 影响说明：角色数据范围解析补齐 `includeChildren` 生效语义（`SELF_ORG` / `ORG` 可选包含下级组织），属于数据范围判定修复；不改变按钮权限码、接口权限、授权资源或当前租户权限判定步骤，按钮排障流程不变。
