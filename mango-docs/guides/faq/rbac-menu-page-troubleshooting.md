# 菜单页面打不开排障

> 出勤自助上岗/下岗影响说明（无影响）：本次仅新增身份出勤自助接口与用户管理上岗日志弹框，不改变 RBAC 菜单、按钮权限、租户字典或页面 key，本页菜单排查路径不变。

> 影响面说明：本次新增的信息采集微前端只增加一个运行时模块声明，不改变 RBAC 菜单、按钮权限与租户字典的接口、数据结构或排查路径，本页内容仍然适用。

> Infra 边界清理影响说明：本次移除 infra 纯库的模块注册元数据并迁移平台能力，不改变 RBAC 菜单、页面、接口与数据结构，本页排查路径不变。

> Issue #1632 / #1633 影响说明：realtime 与平台事件拆分只调整平台能力归属、`/system/events` 模块路由和实时传输宿主，不改变菜单、页面 key、权限码、角色授权或排查路径，本页内容仍然适用。

## 1. 适用场景

用户登录后能看到菜单，但点击菜单出现空白页、404、组件加载失败或接口无权限。

> Issue #1083 影响说明：页面菜单默认开启路由缓存（`keep_alive=1`），不改变菜单可见性、页面 key 或授权资源；菜单打不开时仍按本页逐项排查。

> Issue #983 影响说明：本次调整不改变菜单、页面注册或权限资源；文件上传超时能力不会改变 RBAC 排障步骤。

> Issue #1073 影响说明：信息表单提交只对绑定平台字典的字段做值域校验，静态 `options` 仅用于渲染建议项；不改变菜单、页面 key、角色授权与租户绑定。

> Issue #977 影响说明：本次新增无状态数据权限 Grant（默认关闭、半成品，未完成项 #1420；关闭态不产生新的 404/403 分支），只影响详情接口的记录可见性判定，不改变角色、菜单、页面与授权资源数据，仅是新增一行启动期姿态日志；跨域部署时 Grant 回传依赖 CORS 允许该请求头。 多域页面可在一个请求里回传多个域令牌，服务端只采信与当前接口数据域一致的令牌、其余跳过，本页的菜单排查步骤不变。

- 登录请求经网关返回 `503` 时，根因通常在访问策略查询端点 `GET /authorization/api-resources/access-decision` 未被登记为 `PUBLIC`，与角色/菜单数据无关。

## 2. 阅读顺序

| 顺序 | 文档                                                                                     | 关注点                         |
| ---- | ---------------------------------------------------------------------------------------- | ------------------------------ |
| 1    | [Authorization 后端 README](../../../mango/mango-platform/mango-authorization/README.md) | 菜单、权限、资源同步、授权关系 |
| 2    | [@mango/rbac README](../../../mango-ui/packages/rbac/README.md)                          | RBAC 前端包和 API              |
| 3    | [RBAC Views README](../../../mango-ui/packages/rbac/src/views/README.md)                 | 页面 key 和组件映射            |
| 4    | [@mango/admin-shell README](../../../mango-ui/packages/admin-shell/README.md)            | 页面注册、菜单渲染、登录后装配 |

## 3. 接入检查点

| 环节       | 检查点                                                                   |
| ---------- | ------------------------------------------------------------------------ |
| 菜单数据   | `/authorization/menus/user?fmt=tree&appCode=internal-admin` 返回目标菜单 |
| 页面 key   | 菜单 `component` 字段能匹配前端页面 key                                  |
| 前端注册   | 前端包已引入并完成页面注册或路由映射                                     |
| 角色授权   | 当前用户角色已绑定目标菜单                                               |
| 租户绑定   | 当前租户已绑定目标应用和菜单包                                           |
| 运行态请求 | 浏览器 network 中页面依赖和业务接口没有未解释的 401/403/404              |

## 4. 最小闭环

1. 用目标用户登录。
2. 打开菜单接口，确认返回目标菜单和 component key。
3. 在前端页面 key 文档中确认 component key 存在。
4. 点击菜单，页面组件正常加载。
5. 浏览器 network 中页面资源、菜单接口和业务接口没有未解释的 401/403/404。

## 5. 可选运行态诊断

`mango module doctor mango-link` 是默认关闭、只读的本机诊断入口，可交叉检查 starter、Flyway、Resource 声明、Authorization 菜单/API 物化和页面 loader/chunk。它不修改授权数据，也不能替代本指南的用户级菜单、角色、页面注册和浏览器 Network 检查；其它模块或证据不可观察时应按 UNKNOWN 处理。

## 6. 页面 key 对照

| 能力     | 常见页面 key 文档                                                                          |
| -------- | ------------------------------------------------------------------------------------------ |
| Auth     | [Auth Views README](../../../mango-ui/packages/auth/src/views/README.md)                   |
| File     | [File Components README](../../../mango-ui/packages/file/src/components/README.md)         |
| Job      | [Job Views README](../../../mango-ui/packages/job/src/views/README.md)                     |
| RBAC     | [RBAC Views README](../../../mango-ui/packages/rbac/src/views/README.md)                   |
| System   | [System Components README](../../../mango-ui/packages/system/src/components/README.md)     |
| Workflow | [Workflow Components README](../../../mango-ui/packages/workflow/src/components/README.md) |

## 7. 常见失败

| 现象               | 优先检查                                            |
| ------------------ | --------------------------------------------------- |
| 菜单存在但点击空白 | component key 与前端注册表不一致                    |
| 菜单不存在         | resource manifest、迁移 SQL、角色授权和租户应用绑定 |
| 页面加载但接口 403 | Access、Authorization 和当前用户权限集合            |
| 刷新后页面丢失     | 前端路由 fallback、admin-shell 注册时机             |
| 只有某租户异常     | 租户应用绑定、菜单包绑定、租户初始化数据            |

## 8. 验证命令

```bash
mvn -f mango/pom.xml -pl mango-platform/mango-authorization -am test
pnpm -F @mango/rbac build
pnpm -F @mango/admin-shell build
```

模块验证入口：

- [Authorization 验证方式](../../../mango/mango-platform/mango-authorization/README.md)
- [RBAC Frontend 验证方式](../../../mango-ui/packages/rbac/README.md)
- [Admin Shell 验证方式](../../../mango-ui/packages/admin-shell/README.md)

### 账户类型字典与菜单套餐清理的影响说明

`V6__purge_deprecated_account_type_dicts.sql`（`mango-system`）会物理删除 `auth_actor_type` 中已弃用的 `TENANT_USER`/`PARTNER_USER`/`FINANCIAL_USER`，以及随登录域下线而失效的 `auth_realm` 字典。该清理不改变本页描述的行为：账户类型只影响「终端应用允许哪些主体登录」与角色/权限过滤，不影响菜单渲染与按钮权限判定；若库中仍有角色或成员引用被删除的类型值，登录时按「允许类型不匹配」拒绝（`1425`），需在应用管理的登录上下文里改回 `INTERNAL_USER`/`CUSTOMER_USER`。

## 9. 关联规则

- [能力说明维护规范](../../../mango-pmo/rules/08-capability-docs.md)
- [AI 交付质量规则](../../../mango-pmo/rules/05-ai-delivery-quality.md)

## 10. 历史变更

详细版本影响见[菜单页面排障历史索引](../../changelog/business-integration/rbac-menu-page-troubleshooting.md)。

## 11. Issue #1055 影响说明

信息采集新增 `information/forms/index`、`information/submissions/index` 与 `information/hosted/index` 三个页面 key，并新增一个免登录公开路由 `/information/hosted`。菜单页面排障流程、既有页面 key 对照关系和后端菜单同步机制均不变；排查信息采集页面时，请确认宿主应用已注册 `registerMangoInformationAdminPages` 且样式包已加载。

> Issue #1098 影响说明：资源声明的 `sync-mode` 收敛为 `SYNC_ALWAYS` / `SYNC_ONCE`（旧值 `AUTO`、`INIT_ONLY`、`MANUAL`、`LOCKED` 仍可读取并映射）。本场景涉及的数据初始化、租户边界、权限判定与页面行为不变。

> Issue #1098 影响说明：资源登记行新增 `ownership`，`MANUAL_TAKEOVER` 与 `UNKNOWN` 行不再被声明覆盖或停用；本场景的数据初始化、租户边界与权限判定结果不变。

> Issue #1122 影响说明：新增“系统管理 / 权限管理 / 权限标识”页面，页面 key 为 `system/api-resource/index`，接口权限码为 `system:api-resource:list`。原有菜单、页面 key、角色授权和租户绑定流程不变；同一 API 只保留一条有效登记，固定声明优先于 Controller 扫描。

> Issue #1110 影响说明：资源 `FINALIZE` 缺失回收和 `API_RESOURCE` 物理删除只处理已证明来源的过期登记及其目标行，不改变菜单页面 key、角色授权、租户绑定或接口访问排障步骤。

> Issue #1134 影响说明：Shell 验证码演示页仅调整验证码生成入口和展示文案，不改变菜单、页面 key、角色授权、租户绑定或菜单页面排障步骤。

> Issue #1158 影响说明：授权租户型 Resource Handler 明确声明 `tenantId` 执行范围，历史 `tenant_id IS NULL` 登记行在 Resource Registry FINALIZE 时只告警跳过，不调用 Handler、不修改登记行；菜单、页面 key、角色授权和租户绑定排障步骤不变。

> Issue #971 影响说明：新增“平台能力 / 集成管理 / 应用定义（`integration/definition`）”与“平台能力 / 集成管理 / 集成应用（`integration/application`）”两个菜单页面，微应用总览（该总览已在后续清理中移除，`authorization_frontend_app_registry` 表同步删除）；菜单权限码为 `integration:definition` 与 `integration:application`。原有菜单、页面 key、角色授权和租户绑定流程不变；菜单打不开时仍按本页步骤排查。

> Issue #1182 影响说明：`@mango/admin-shell` 顶部铃铛与站内信详情改为按「目标 → `fallbackTargetKey` → 消息中心」解析消息按钮跳转，解析不到时退到消息中心。本场景涉及的菜单、页面 key、按钮权限码、接口鉴权、租户隔离和权限判定结果不变。
>
> Issue #1445 影响说明：平台内建角色 `ROLE_ADMIN` 改由正式资源初始化，不再依赖 demo 开关；菜单、页面 key、按钮权限码与角色授权关系不变，本页排查步骤照旧。

> 微服务拓扑配置影响说明（`mango.microservice` / `mango.resource.sync.modules`）：本次只改变"服务地址、模块归属、网关业务前缀、内部调用令牌"的声明方式，**不改变**菜单权限相关的菜单、页面 key、按钮权限码、接口鉴权、租户隔离与权限判定结果；本页排查步骤照旧。

> 壳外观配置影响说明（`runtime-config.json` 的 `theme`/`layout`）：本次只新增「按部署换主色与布局开关」的配置入口，**不改变**菜单树、页面 key、按钮权限码、接口鉴权与权限判定结果；菜单/按钮看不到或点不动仍按本页步骤排查，与壳配色无关。

> Issue #1636 影响说明：用户管理页新增出勤状态列和出勤记录弹窗，复用现有用户管理页面 key 与 identity 内部访问接口，不改变菜单、页面 key、授权资源和租户隔离，菜单打不开时仍按本页步骤排查。

> Issue #1650 影响说明：角色数据范围解析补齐 `includeChildren` 生效语义（`SELF_ORG` / `ORG` 可选包含下级组织），并同步角色管理页数据范围编辑与回显；不改变菜单、页面 key、权限码、角色授权资源或租户绑定，菜单页面排障步骤不变。
