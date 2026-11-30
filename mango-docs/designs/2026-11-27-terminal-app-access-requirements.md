# 终端应用统一接入与账户类型准入 需求说明

> 状态：DRAFT v3（瘦身版：只保留「能登录、能被拦住、出事能查」）
> 风险等级：L2（需求 L2 / 方案 L2，取较高值）
> 适用交付模式：STANDARD（单一交付记录，不拆 BRD/SRS/TDD/Plan）
> 关联议题：应用登录准入、账户类型词表、统一登录入口、客户主体登录

## 0. 先读

- **一句话目标**：未配置的账户类型必然登不进；停用应用后新登录与 refresh 续期同时失效；每次拒绝都能在 `sys_login_log` 里按 `appCode` + 拒绝码查到。
- **真实场景**：客户（`CUSTOMER_USER`）在官网登录，内部员工（`INTERNAL_USER`）用管理后台登录。今天前者做不到——建不出客户账号、登录不校验应用准入、且强绑机构成员。
- **输入/输出**：输入 = `appCode` + `method` + 账号口令/验证码；输出 = 通过则签发 token（claims 含 `appCode`/`actorType`），不通过则返回对外统一码 + 审计明细码。
- **边界**：内部后台行为逐项不变（前端显式带 `appCode=internal-admin`）；`appCode` 必填，缺失即拒；准入配置缺失一律 fail closed；上下文缺失分三态（有值严格匹配 / 已认证缺头拒绝 / 匿名走显式匿名查询），不得静默退化为全量；客户登录后能看见什么由**终端应用自己**决定，平台只负责签发 token 与识别主体。
- **明确不做**：一人多账户类型；真实短信/邮件/微信通道；服务端签名体系；OAuth2 授权码；跨服务部署改造；指标与告警栈；`authorization_app` 死列清理；三组弃用字典（`TENANT_USER`/`PARTNER_USER`/`FINANCIAL_USER`）的物理删除（独立数据变更）；官网 demo 站点。
- **阅读顺序**：§1 目标与范围 → §2 现状 → §3 概念模型（含判定顺序）→ §4 需求 → §5 拒绝码 → §6 数据 → §7 界面 → §8 上下文语义 → §9 分期与验收 → §10 风险 → §11 追踪矩阵 → §12 证据 → §13 评审处置。

### 0.1 已裁决事项

| 编号 | 议题 | 结论 |
|---|---|---|
| D-01 | `authorization_app_login_context.default_flag` | **保留**；由后端派生写入，`AuthorizationAppService.java:328-348` 每次保存强制恰好一个默认，前端不提交 |
| D-02 | `TENANT_USER`/`PARTNER_USER`/`FINANCIAL_USER` 三组字典 | **只弃用不删除**；改由资源声明 `sync-mode: SYNC_ONCE` 落地，作为独立的一次纯数据变更，不进本需求 |
| D-03 | 表结构变更范围 | **本期加 `sys_login_log` 审计列**，并删除 `realm` 三列、重建账号唯一键；`authorization_app.actor_type/default_flag` 不动 |
| D-04 | 令牌与应用的关系 | **令牌不绑定单个应用**：claim 去掉 `appCode`，改放可用应用列表 `apps`；请求头 `X-Mango-App-Code` 声明当前应用，服务端只校验 `∈ apps`。详见 `2026-11-30-cross-app-token-design.md` |

| D-05 | 交付记录（本地 commit，未 push） | `45c94609a` M1 准入 · `a1513f289` 删除 realm · `dc16ffb6a` M2 客户登录与自助注册 · `050e4e5c4` 跨应用令牌 · `3bd1ade5d` 机构无关账号自用链路（VAL-05、VAL-09、VAL-15 已在 `mango_024` 环境实机通过） |
| D-06 | 客户端凭证形态 | **不做 `client_secret`**：客户端凭证收敛为「`client_id` 静态标识 + `public_origin` 白名单 + `emergency_disabled` 应急开关」；原计划的 `client_secret`/OAuth 客户端模式推迟到 M4（外部系统调用本平台的输入协议） |

## 1. 目标与范围

| # | 目标 | 可观察结果 |
|---|---|---|
| G-1 | 账户类型成为唯一词表，业务可自行扩展且不改代码 | 业务新增一条 `*_USER` 字典项后，重启不被同步禁用，可在账号/应用两处选用 |
| G-2 | 应用登录准入在服务端强制生效，覆盖全部签发路径 | 未配置的账户类型在密码、企微、外部身份、refresh、改密重签五条路径上均被拒 |
| G-3 | 登录入口协议统一，`actorType` 只取库值 | 全部终端应用共用 `POST /auth/login`；伪造入参被拒，JWT claims 恒为库值 |
| G-4 | 客户可登录、拒绝可审计 | 客户手机号 + 验证码登录后访问资料页；每次拒绝可按 `appCode`/拒绝码统计，且不泄露账号存在性 |

### 1.1 范围

**本期做**：账户类型词表收敛口径（弃用改为 `SYNC_ONCE` 声明）、账号创建补账户类型、准入唯一出口五路径覆盖、统一登录入口与库值派生、无 member 主体模型（CUSTOMER）、`sys_login_log` 审计列。

**本期不做**：§0「明确不做」全部项；**客户登录后可见范围由终端应用自行决定**，平台不为其新增数据范围机制——`RoleService.java:94,127,266,278,345,449,699` 只写 `subject_type='TENANT_MEMBER'`、`AuthorizationQuery.java:15` 的 `"user"` 无写入方，故本期不做主体授权改造；平台只保证客户能登录、能识别主体、拒绝可审计。

## 2. 现状与问题

| # | 现状（证据） | 问题 |
|---|---|---|
| P-1 | 字典 `auth_actor_type`（`auth_realm` 已随 v4 下线）权威定义在 `mango/mango-platform/mango-auth/mango-auth-starter/src/main/resources/META-INF/mango/resources/auth-common-dict.yml:11-105`；同步只软禁用（`SystemDictResourceHandler.java:174-184`，查询不带租户条件） | 业务自建项会被同步禁用，与 G-1 冲突 |
| P-2 | 新建账号表单无账户类型控件，`actorType` 硬编码 `INTERNAL_USER`（`mango-ui/packages/rbac/src/views/user/index.vue:1552`），原 `realm` 硬编码已随 v4 删除 | 建不出 `CUSTOMER_USER`；后端已支持（`CreateIdentityUserCommand.java:31,35`），只差 UI |
| P-3 | 登录不校验应用准入（`AuthService.java:132-166`，模块仅依赖 `mango-authorization-api`） | 准入只是"看得见哪些应用"，拦不住"进得来" |
| P-4 | `actorType` 可被入参覆盖（`AuthService.java:653,707-708` 的 `firstText(command.getX(), user.getX())`） | 前者影响定位（伪造查不到人），后者**全程不与库值比对**并直接进 JWT 与授权查询（`:486,494`） |
| P-5 | 上下文头：网关写且清伪造（`AuthGlobalFilter.java:78-79,127-128`）、`MangoContextWebFilter.java:46-51` 只回填 5 个字段，空值放行在 `AuthorizationAppService.java:231-233`、`:246-250` | 已认证但缺头时"静默全量" |
| P-6 | 登录/刷新/信息四处硬门槛：`AuthService.java:741`（`INSTITUTION_REQUIRED`）、`:751`（`INSTITUTION_MEMBER_REQUIRED`）、`:719`（refresh 要求 tenantId claim）、`:427`（`/auth/info`）；`AuthorizationContextService.java:27-29` 在 `memberId == null` 时返回 null | CUSTOMER 账号即使拿到 token 也只是"空壳" |
| P-7 | 五个签发入口：`doLogin:132-166`、`loginExternalUser:195-219`、`loginByWecom:257-296`、`changeRequiredPassword:222`、refresh `:356-390`；审计取入参（`:576,581`）、无 `appCode`/拒绝码，`sys_login_log.tenant_id NOT NULL DEFAULT 'default'`（`system/V1__init_system.sql:84`） | 准入只插一处即被旁路；审计可被污染，无法按应用统计拦截 |

## 3. 概念模型

### 3.1 术语表（全文统一）

| 术语 | 定义 | 代码对应 |
|---|---|---|
| 账户类型 | 一类主体人群，`INTERNAL_USER`/`CUSTOMER_USER`/业务自定义 | 字典 `auth_actor_type` |
| 终端应用 / 登录上下文 | 面向用户的 Web/H5/小程序应用；其下每行允许一类账户 | `authorization_app` / `authorization_app_login_context` |
| 角色 | 应用内权限集合 | `authorization_role` |

### 3.2 四个对象与职责

字典决定系统里存在哪些人群；账号（`identity_user`，`(actor_type, username)` 唯一 + 单值 `actor_type`）决定这个人属于哪一类；终端应用（`authorization_app` + `login_context`，每行一个允许的账户类型）决定接受哪些人；角色（`app_code` + 账户类型 + 权限集合）决定进来之后有什么权限。

### 3.3 账户类型是唯一身份维度（v4 决策：删除 realm）

- **`realm` 概念已整体删除**：账号只保留 `actor_type`（`INTERNAL_USER`/`CUSTOMER_USER`/字典可扩展），
  账号唯一键改为 `(actor_type, username)`，`identity_user.realm`、`authorization_role.realm`、
  `authorization_app_login_context.realm` 三列在迁移中删除，字典 `auth_realm` 下线，跨服务上下文头
  `X-Mango-Realm` 删除。
- **判定依据**：`realm` 与 `actor_type` 长期 1:1（`INTERNAL→INTERNAL_USER`、`CUSTOMER→CUSTOMER_USER`），
  且最终用户侧没有任何设置入口，只有管理员在配置页被迫面对两个下拉。真正的"同一人群需要多套账号"诉求
  本质是按业务维度（渠道/租户）分流，应由业务字段承担唯一键的第三维，而不是抽象的"域"。
- **取值规则**：`actor_type` **只取账号库值**，客户端入参一律不生效；入参存在且与库值不一致时返回
  `AUTH_REQUEST_INVALID`。
- **登录定位规则（解决 `(actor_type, username)` 唯一键）**：
  1. 候选账户类型**只来自该应用 `authorization_app_login_context` 中 `status=1` 的行**，按 `sort` 排序，保证顺序稳定；
  2. 入参中的账户类型**任何情况下不得扩大或替换候选集**；
  3. 逐个候选账户类型精确查询账号；
  4. 多个候选各自验密成功 → 按通用失败处理，不暴露命中哪个；
  5. 候选集为空 → 直接通用失败（fail closed），不新增拒绝码。

### 3.4 主体类型与 CUSTOMER 模型

| 主体 | tenantId | memberId | 授权主体类型 | 数据范围 |
|---|---|---|---|---|
| 内部/机构成员 | 必填 | 必填 | `TENANT_MEMBER` | 现有逻辑 |
| 客户（无机构） | 空 | 空 | `USER` | 由终端应用决定（平台只保证主体识别与 token 正确） |

- 客户主体的查询必须用**带 `appCode` + 应用所属 `tenantId`** 的构造器；不得用无范围构造器——`AuthorizationQuery.java:71-72` 的 `user(userId)` 不带 tenantId/appCode，而 `SubjectAuthorityService.java:149-192` 对 null 不加过滤，等于放开全租户。
- 租户过滤条件在 `tenantId` 为空时**必须显式失败或走匿名/应用级构造器**，禁止用 `.eq(hasText(x), ...)` 静默省略。
- 客户主体的授权快照必须能通过**远程（Feign）形态**取到；`AuthorizationRemoteAutoConfiguration.java:36-40` 目前对非 `TENANT_MEMBER` 主体返回空快照，等于没有权限。
- 客户账号的"租户归属" = 其登录所用应用的所属租户（用于日志与资源归属），不写入 `tenant_member`；`sys_login_log` 亦按此写 `tenant_id`，不落 `default`。

### 3.5 准入判定顺序（唯一，按序短路）

| 步 | 判定 | 失败返回（对外） | 审计明细码 |
|---|---|---|---|
| 1 | 应用存在，且存在至少一条启用登录上下文 | `AUTH_APP_NOT_FOUND` / `AUTH_APP_NOT_CONFIGURED` | 同 |
| 2 | 应用启用 | `AUTH_APP_DISABLED` | 同 |
| 3 | 账号定位 + 凭证校验 + 锁定检查 | `AUTH_ACCOUNT_OR_PASSWORD_INVALID` | `ACCOUNT_NOT_FOUND`/`PASSWORD_ERROR`/`ACCOUNT_LOCKED` |
| 4 | 账户类型在该应用准入集合内（含多候选歧义） | `AUTH_ACCOUNT_OR_PASSWORD_INVALID` | `SUBJECT_TYPE_NOT_ALLOWED`/`REALM_AMBIGUOUS` |
| 5 | 租户已开通该应用（有租户主体时） | `AUTH_ACCOUNT_OR_PASSWORD_INVALID` | `TENANT_APP_NOT_OPENED` |
| 6 | 签发 token | — | — |

- R-1：第 1–2 步为纯配置判定，可在账号查询前完成；第 4、5 步**必须在第 3 步通过之后**，对外复用凭证失败码。第 3–5 步的 HTTP 状态、业务码、文案、限流桶必须一致，明细码只进审计（避免账号枚举）。
- R-2：`appCode` **必填**，缺失或为空直接返回 `AUTH_REQUEST_INVALID`（400）且不查任何库，不暴露应用是否存在。禁止任何按 `DEFAULT_APP_CODE` 兜底的路径——现有 6 处兜底（`AuthService.java:206,263,313,656,715,735`）全部删除；`/auth/login`、企微扫码、强制改密重签、refresh 续期四条链路都从请求或 token claim 显式取值。
- R-3：锁定检查（`IdentityUserSecurityService.java:38-46` 抛 `LOGIN_LOCKED`）当前被 `AuthService.java:145` 在验密前调用，构成"账号是否存在"的 oracle。**该调用点必须挪到验密成功之后**，或锁定态统一按通用失败返回。
- R-4：refresh 的准入校验**必须在调用 `tokenService.refresh` 之前完成**，依据待续期 token 的 claim 判定。现实现 `AuthService.java:356-390` 先 refresh，而 `JjwtTokenProvider.java:160-190` 在其中已把旧 jti 拉黑并重签——顺序反了会把可用 token 换掉。
- R-5：锁定键 `loginAttemptKey` 使用**库值派生**或规范化后的 `(appCode, username)`，不得使用入参账户类型（防护"改类型重置锁定"）。

## 4. 需求清单

### 4.1 A 组：账户类型词表

| ID | 需求 | 评审来源 |
|---|---|---|
| FR-A-01 | 三组弃用字典（`TENANT_USER`/`PARTNER_USER`/`FINANCIAL_USER`）的物理删除 → **独立的一次纯数据变更（M-next）**，不进本需求 M1 | D-02 |
| FR-A-04 | 后端不得硬编码账户类型枚举；仅 `INTERNAL`/`INTERNAL_USER` 作兜底 | R1-12 |
| FR-A-05 | 前端删除 `app/index.vue:256-262,433-437` 的 `actorTypeByRealm` 五组硬编码，改按字典 + 后缀派生 | R2-08 |

FR-A-02 同属该变更（把已置 `status=0` 的项物理删除）；资源声明改用既有 `sync-mode: SYNC_ONCE`（`ResourceSyncMode.java:13`、`ResourceRegistryService.java:1356-1360`：`SYNC_ONCE` 只保证资源存在，之后不覆盖、不因声明消失而停用），**不新增任何字典豁免机制**；因此"字典新增 `*_USER` 类型不需要改代码"这一结论本身成立。

### 4.2 B 组：账号归属

| ID | 需求 | 评审来源 |
|---|---|---|
| FR-B-01 | 新建/编辑账号（含机构成员）新增"账户类型"下拉，数据源为字典；仅换控件，后端字段已具备 | R2-09 |
| FR-B-02 | 提交时只提交 `actorType`，后端落库；不再存在 `realm` | R1-13 |
| FR-B-03 | 一个账号只有一个账户类型；多身份走多机构成员 | — |
| FR-B-04 | 存量 `actor_type IS NULL` 或历史遗留值按映射表回填；无法映射的行导出清单并**告警，不阻断升级** | R1-11/R2-12 |

### 4.3 C 组：应用登录准入

| ID | 需求 | 评审来源 |
|---|---|---|
| FR-C-01 | 准入收敛为唯一出口 `LoginAdmissionService.assert(context)`，被 `doLogin`/`loginExternalUser`/`loginByWecom`/`changeRequiredPassword`/刷新续期五条路径**全部**调用 | R3-02 |
| FR-C-02 | 判定顺序固定为 §3.5 六步，对外码与审计明细码分离 | R1-05/R3-01 |
| FR-C-03 | 准入配置缺失（应用零启用上下文）时 fail closed，返回 `AUTH_APP_NOT_CONFIGURED`；`appCode` 为空在进入准入前即被 R-2 拒绝，不构成例外 | R1-04 |
| FR-C-06 | `matchesLoginContext` 空值语义改为三态：有值严格匹配；已认证缺 claim 回落 `identity_user` 库值；仍为空则拒绝，不再放行 | P-5/R2-11 |
| FR-C-07 | 停用应用/撤除上下文后，已有 refresh token 续期必须被拒；准入校验先于 `tokenService.refresh`（R-4） | R3-02 |
| FR-C-08 | 客户主体（无 tenant/member）必须能通过准入与授权：`/auth/info`、`/authorization/apps/runtime`、权限查询三处均正常；查询范围按 §3.4 硬规则 | R1-02/R2-02 |
| FR-C-09 | 客户账号的租户归属 = 应用所属租户；`isTenantOpened` 对无租户主体按该规则判定，不因 `tenantId==null` 直接 false | R2-10 |

### 4.4 D 组：统一登录入口

| ID | 需求 | 评审来源 |
|---|---|---|
| FR-D-01 | 统一入口 `POST /auth/login`，请求含 `appCode` + `method`，两者均必填；前端 `mango-ui/packages/auth/src/api/sys.ts:19,38` 的 `appCode?:` 改为必填 | — |
| FR-D-02 | `actorType` 不接受客户端入参；入参不一致 → `AUTH_REQUEST_INVALID` | R1-06/R2-03 |
| FR-D-04 | 客户类账户登录、`/auth/info`、refresh 三处均不要求 tenant/member；refresh 不带 tenant 时按账号库值重建上下文（三态语义见 §8） | R1-02/R2-02 |

### 4.5 E 组：角色域

角色页登录域改造整组移入 M2。**本期不改角色页**：存量"脏角色"（`INTERNAL` + `CUSTOMER_USER`）不影响登录判定——准入只看应用 `login_context` 与账号库值。

### 4.6 F 组：数据变更（expand）

| ID | 需求 | 评审来源 |
|---|---|---|
| FR-F-01 | 本期唯一表结构变更：`sys_login_log` 新增 `app_code`、`reject_code`、`detail_msg` 三列（**不加 `actor_type`**）；`authorization_app` 与 `login_context` 不改 | D-03/R3-05 |
| FR-F-02 | 事实说明（无需回填）：`authorization-common-bootstrap.yml:20-25` 已声明 `internal-admin` 的 `(INTERNAL, INTERNAL_USER)` 上下文，`AuthAppResourceHandler.java:49-50,97` 把 `loginContexts` 设为必填字段，故正常环境的 `internal-admin` 不会缺失；验收只断言"启动后该应用至少 1 条上下文" | R1-04 |
| FR-F-03 | DDL 写成 `information_schema` 守卫的幂等块（范式 `workflow/V2__add_workflow_audit_columns.sql:5-16`）；MySQL DDL 隐式提交，**不得声称"单事务"**；cold baseline 由构建期生成，PR 不手工改 `B*__baseline.sql` | R3-05/R2-06 |
| FR-F-05 | `authorization_app.actor_type/default_flag` 为未映射死列，保留现状；本需求不含读写或删除动作（清理另立） |
| FR-F-06 | 迁移落在 `mango-system` 模块的下一个可用版本号；authorization 侧本期无迁移（V7 已占用、不再新增 V8） | R2-06 |

### 4.7 G 组：审计

FR-G-01：`sys_login_log` 增列 `app_code`、`reject_code`、`detail_msg`，`login_type` 改为库值派生、不取请求入参。FR-G-02：判定顺序第 1–3 步的拒绝（含匿名探测）必落审计，无租户主体按应用所属租户落 `tenant_id`。

指标与告警本期不做：`sys_login_log` 有 `app_code` + 拒绝码，`GROUP BY` 即可出结论，不引入监控栈。

### 4.8 H 组：demo 与硬隔离

demo 开关、限流、日志脱敏随官网 demo 同批进入 M2，本期不做。

## 5. 拒绝码

| 对外码 | 含义 | 出现步 | 是否暴露账号存在性 |
|---|---|---|---|
| `AUTH_APP_NOT_FOUND` / `AUTH_APP_NOT_CONFIGURED` | 应用未登记 / 无任何启用登录上下文 | 1 | 否 |
| `AUTH_APP_DISABLED` | 应用停用 | 2 | 否 |
| `AUTH_ACCOUNT_OR_PASSWORD_INVALID` | 凭证失败（含账号不存在/锁定/类型不允许/多候选歧义/租户未开通） | 3–5 | 否 |
| `AUTH_REQUEST_INVALID` | 必填项缺失（`appCode`/`method`）或入参与库值冲突（actorType 被伪造） | 前置 | 否 |

审计明细码（仅日志）：`ACCOUNT_NOT_FOUND`、`PASSWORD_ERROR`、`ACCOUNT_LOCKED`、`SUBJECT_TYPE_NOT_ALLOWED`、`REALM_AMBIGUOUS`、`TENANT_APP_NOT_OPENED`。

## 6. 数据与配置变更（本期）

| 对象 | 变更 | 迁移 |
|---|---|---|
| `sys_login_log` | 加 `app_code varchar(64)`、`reject_code varchar(64)`、`detail_msg varchar(512)` | system 模块下一可用版本号 |
| `authorization_app_login_context` | 删 `realm` 列，重建唯一键 `(app_code, actor_type)` |
| `authorization_app` | 不改（不加列、不加约束） |
| 字典资源 | 三组弃用的声明改用 `sync-mode: SYNC_ONCE`，属独立数据变更（M-next） | 资源清单 |

## 7. 界面需求

| # | 页面 | 变更 |
|---|---|---|
| UI-2 / UI-3 | 用户管理 → 新建账号；应用管理 → 登录上下文 | 账号加"账户类型"下拉（字典源）；上下文类型下拉改字典源，默认项只读 |

## 8. 上下文语义（三态）

| 场景 | `actorType` | 行为 |
|---|---|---|
| 已认证且 claim 完整 | 有值 | 严格匹配，不匹配即过滤为空 |
| 已认证但 claim 缺失 | 空 | 先回落 `identity_user` 库值；仍为空 → 拒绝，返回既有通用码 `CommonCode.UNAUTHORIZED`（401），`AuthCode` 无专用常量、**不新增拒绝码**。`AuthorizationContextService.java:27-29` 的 `memberId == null` 短路属于本行，**不得当作匿名** |
| 匿名/系统链路（登录页、字典、资源同步、定时任务） | 空 | 走显式匿名/应用级构造器（`AuthorizationQuery.anonymous()`），禁止复用 member 构造器；直连端口伪造 `X-Mango-*` 按网关同规则丢弃 |

## 9. 分期与验收

| M1（内核） | M2 | M-next |
|---|---|---|
| FR-C-01、C-02、C-03、C-06、C-07、C-08、C-09；FR-D-01、D-02、D-04；FR-B-01、B-02；FR-G-01、G-02；FR-F-01（仅 `sys_login_log` 加列）。UI-2、UI-3 | 角色页登录域改造（E 组）、官网 demo 与硬隔离（H 组）、公开配置与防枚举改造 | 三组字典弃用 + `realm` 转展示（独立的一次纯数据变更） |

**M3（客户端通信安全）已交付**：`client_id` 必填且与应用登记一致、`public_origin` Origin 白名单、`emergency_disabled` 应急关闭；`client_secret` 按 D-06 不做。详见 §14.1。

| ID | 验收（真实入口） |
|---|---|
| VAL-02 | 新建账号选"客户用户"，落库 `actor_type=CUSTOMER_USER` |
| VAL-03 | 应用未配置该类型：登录返回 `AUTH_ACCOUNT_OR_PASSWORD_INVALID`（明细 `SUBJECT_TYPE_NOT_ALLOWED`）且不签发 token；应用零启用上下文时 fail closed（`AUTH_APP_NOT_CONFIGURED`）；缺 `appCode` 返回 `AUTH_REQUEST_INVALID`（不查库） |
| VAL-04 | 应用停用后：新登录 `AUTH_APP_DISABLED`，**已有 refresh 续期被拒且旧 token 未被换掉** |
| VAL-05 | 内部后台回归八项：显式 `appCode=internal-admin` 登录、`admin` 四类拒绝码、`ROLE_ADMIN` 菜单条数与权限码抽样相等、refresh 续期、连续失败锁定（改 `actorType`m` 参数不得重置）、强制改密重签、企微扫码登录、数据范围查询 |
| VAL-07 | 伪造 `actorType` 入参返回 `AUTH_REQUEST_INVALID`，JWT claims 仍为库值 |
| VAL-08 | 同一用户名同时存在于 `INTERNAL` 与 `CUSTOMER` 时按 §3.3 逐个候选精确查询；多个候选都验密成功 → 统一失败码，不暴露命中哪个 |
| VAL-09 | 客户账号：登录 → `/auth/info` → `/authorization/apps/runtime` → 权限查询 → 资料页全部成功（无 `INSTITUTION_*` 错误） |
| VAL-10 | 客户账号 refresh 续期成功，不要求 tenant（远程形态同样取到快照） |
| VAL-15 | 迁移在已有数据环境可重入（连续执行两次无错）；迁移后启动，`internal-admin` 至少 1 条启用上下文 |
| VAL-16 | 审计：拒绝事件落 `sys_login_log`（含 `app_code`/`reject_code`），`login_type` 不随入参变化 |

## 10. 风险与开放问题

| ID | 风险 | 处置 |
|---|---|---|
| R-01 | 准入插入登录主链，影响既有登录 | 四条登录链路都显式带 `appCode`（前端改必填），M1 先补 VAL-05 八项回归（auth 模块 88 个 `@Test`、22 个测试类） |
| R-02 | 运营环境未绑定 `frontend_tenant_app_binding` 导致 fail closed 后集体登不进；弃用字典仍被存量数据引用 | 启动自检告警（VAL-15、VAL-03 覆盖）；字典引用清点随 M-next 独立数据变更人工执行，本期不引入门禁 |
| R-03 | 上下文三态改造打倒匿名链路 | VAL-05 + 匿名链路专项回归（菜单、字典、健康检查） |

## 11. 追踪矩阵

| 目标 | 需求 | 验收 |
|---|---|---|
| G-1 | FR-A-04、FR-A-05 | VAL-02 |
| G-2 | FR-C-01~C-03、FR-C-06~C-09、FR-B-04 | VAL-03、VAL-04 |
| G-3 | FR-D-01、FR-D-02、FR-D-04、FR-B-01、FR-B-02 | VAL-07、VAL-08、VAL-09、VAL-10 |
| G-4 | FR-G-01、FR-G-02、FR-F-01 | VAL-05、VAL-15、VAL-16 |

## 12. 证据索引

- 字典与同步：`mango/mango-platform/mango-auth/mango-auth-starter/src/main/resources/META-INF/mango/resources/auth-common-dict.yml:11-105`；软禁用 `mango/mango-platform/mango-system/mango-system-core/src/main/java/io/mango/system/core/resource/SystemDictResourceHandler.java:174-184`；`SYNC_ONCE` 语义 `mango/mango-platform/mango-resource/mango-resource-api/src/main/java/io/mango/resource/api/enums/ResourceSyncMode.java:13`、`ResourceRegistryService.java:1356-1360`
- 登录主流程/五个入口/入参覆盖/审计取入参：`mango/mango-platform/mango-auth/mango-auth-core/src/main/java/io/mango/auth/core/service/impl/AuthService.java:132-166,145,195-219,222,257-296,562-587,653,707-708`
- refresh 顺序与旧 token 拉黑：`AuthService.java:356-390`、`mango/mango-platform/mango-authorization/mango-authorization-support/src/main/java/io/mango/authorization/support/token/JjwtTokenProvider.java:160-190`
- 应用与上下文 + 唯一约束：`mango/mango-platform/mango-authorization/mango-authorization-core/src/main/java/io/mango/authorization/core/service/impl/AuthorizationAppService.java:231-233,246-250,328-348`、`V1__init_authorization.sql:76`
- 上下文语义：`AuthService.java:427,490,719,741,751`、`AuthorizationContextService.java:27-29`
- 查询构造器/过滤/远程形态：`AuthorizationQuery.java:15,71-72`、`SubjectAuthorityService.java:149-192`、`mango/mango-platform/mango-authorization/mango-authorization-starter-remote/src/main/java/io/mango/authorization/starter/remote/AuthorizationRemoteAutoConfiguration.java:36-40`
- 角色写入主体类型：`RoleService.java:94,127,266,278,345,449,699`
- 锁定检查与账号查询形态：`mango/mango-platform/mango-identity/mango-identity-core/src/main/java/io/mango/identity/core/service/impl/IdentityUserSecurityService.java:38-46`、`IdentityUserService.java:592-596`
- `internal-admin` 上下文声明与必填：`mango/mango-platform/mango-authorization/mango-authorization-starter/src/main/resources/META-INF/mango/resources/authorization-common-bootstrap.yml:20-25`、`AuthAppResourceHandler.java:49-50,97`
- 迁移幂等范式与登录日志表：`mango/mango-platform/mango-workflow/mango-workflow-core/src/main/resources/db/migration/workflow/V2__add_workflow_audit_columns.sql:5-16`、`mango/mango-platform/mango-system/mango-system-core/src/main/resources/db/migration/system/V1__init_system.sql:84`
- 前端：`mango-ui/packages/rbac/src/views/user/index.vue:1112,1300,1552`、`mango-ui/packages/rbac/src/views/app/index.vue:256-262,433-437`

## 13. 评审处置记录

| 轮次 | 视角 | 条数 | 处置 |
|---|---|---|---|
| R1/R2 | 产品 + 技术/证据 | 32 | 已并入统一入口、定位规则、拒绝码、分期与术语表；入参双改、证据校正、`default_flag` 保留、baseline 生成机制 |
| R3 | 安全/运维 | 12 | 六步判定顺序、唯一出口、CUSTOMER 模型、三态上下文、审计列 |
| v3 | 产品负责人瘦身 | — | **删除**：不可达的缺省上下文报错、已有唯一约束的重复声明、登录方式字段与限制、登录页呈现模式与外跳地址、可扩展字典豁免与命名校验、指标与告警、多候选消歧拒绝码、引用清点 SQL 门禁。**降级**：公开配置接口与防枚举改造、角色页登录域改造、demo 隔离、三组字典弃用与 `realm` 转展示均移出 M1；无法映射改为告警不阻断；`internal-admin` 回填改为事实说明。**修正**：定位只取启用上下文、refresh 准入前置、三态复用通用码、客户查询带范围、锁定检查后置、客户快照需远程可取、`appCode` 必填（删 6 处 `DEFAULT_APP_CODE` 兜底）、客户可见范围由终端应用决定 |

## 14. M2 实现记录（客户免机构登录 + 官网演示）

**已实现（动代码，非仅文档）**

| 能力 | 实现位置 | 说明 |
|---|---|---|
| 无机构账户类型判定 | `mango/mango-platform/mango-auth/mango-auth-core/src/main/java/io/mango/auth/core/service/impl/AuthService.java` | `isInstitutionless(actorType)` 识别 `CUSTOMER_USER`，登录与续期都跳过机构/成员解析 |
| 客户登录 | 同上 `resolveIdentityContext` 两个重载 | 令牌不带 `tenantId`/`memberId`，只带 `actorType`/`partyType`/`appCode` |
| 客户自助注册 | `POST /auth/register` | 命令 `RegisterCustomerCommand`；验证码演示期固定 `123456`；创建账号时 `withTenantMember=false`、`passwordResetRequired=false` |
| 身份创建可跳过成员 | `CreateIdentityUserCommand.withTenantMember`、`passwordResetRequired` | 默认行为不变（仍然建成员、仍按安全策略要求改密） |
| 官网演示页 | `mango-ui/apps/mango-site-demo-app/src/CustomerAccount.vue` + `customerAuth.ts` | 导航「客户登录」→ 注册/登录表单，展示账户类型、令牌预览；请求走同源 `/api`，由 vite 代理转发后端 |

**演示应用配置**：逻辑应用 `customer-portal`（`CUSTOMER_USER` 账户类型，`default_flag=1`）。演示期以 SQL 写入，未进入资源清单；正式接入时应改为 `AUTHORIZATION_APP` 资源声明。

**已验证**：注册 → 令牌 `{actorType: CUSTOMER_USER, partyType: CUSTOMER, appCode: customer-portal}`，无 `tenantId`/`memberId`；客户账号登录内部应用返回 `1400`；审计记录 `app_code=customer-portal`。

## 14.1 实现记录（M3：客户端通信安全）

交付提交：`338a33d18`（客户端接入三列与准入校验）、`0ce742be9`（管理页「客户端接入」分组）。

| 需求 | 实现位置 | 已验证行为 |
| --- | --- | --- |
| `client_id` 必填 | `AuthService.requireClientId`、`LoginCommand`/`RegisterCustomerCommand.clientId` | 缺 `clientId` → `400 客户端标识不能为空` |
| `client_id` 必须匹配 | `LoginAdmissionService.requireClientId(appCode, clientId)` | 与应用登记的 `client_id` 不一致 → `400 客户端标识与应用不匹配` |
| Origin 白名单 | `LoginAdmissionService.assertPublicOrigin(appCode, origin)`、`AuthController.currentOrigin()` | 配置 `https://a.example.com` 后：无 Origin 或错 Origin → `1430 当前来源不允许登录该应用`，正确 Origin 放行 |
| 应急关闭 | `LoginAdmissionService.assertEmergencyEnabled` + `authorization_app.emergency_disabled` | 置 1 后该应用所有登录/注册立即 `1423 登录应用已停用` |
| 管理页配置 | `mango-ui/packages/rbac/src/views/app/index.vue`「客户端接入」分组 | 四字段可读可写，清空后回落「不限制」 |

数据迁移：`authorization/V10__add_app_client_access_columns.sql`（`client_id varchar(64)`、`public_origin varchar(255)`、`emergency_disabled tinyint`，均带 `information_schema` 守卫）。

资源清单：`AUTH_APP` 支持 `clientId`/`publicOrigin`/`emergencyDisabled` 注入；`customer-portal` 已声明 `clientId=customer-portal-web`、`publicOrigin=https://demo.mango.io`。

**刻意未做**：`client_secret`（公开前端无法保密；机器对机器调用属 M4 输入协议，见 D-06）。原「来源白名单」`origin_allowlist` 已被 `public_origin` 取代并删除，避免两套语义并存。

**已知边界**：`client_id` 是公开标识，落在浏览器里可被抓包复制——它只用于区分入口与便于排查，不构成秘密；防冒用依赖 Origin 白名单与登录方式白名单叠加，以及应急开关的兜底。
