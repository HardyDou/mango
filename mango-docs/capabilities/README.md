# Mango 能力地图

本文只做能力索引，不复制规范正文。它介绍 Mango 提供哪些能力模块，以及每个模块负责什么；它不是任务清单、接入教程或发布日志。

正式交付规则以 preflight 输出和 `mango-pmo/rules/**` 为准。模块的完整 API、配置、权限、租户边界、失败处理和验收入口，以对应模块 README 为准。

## 1. 能力分层

| 层级 | 能力范围 | 作用 |
|---|---|---|
| 基础设施 | Context、Persistence、Event、KV、Web、Feign、Fileproc、Sensitive、Module | 为上层模块提供上下文、数据、通信、文件处理和运行时基础。 |
| 平台模块 | Auth、Identity、Org、Authorization、Access、System、Platform Event、Resource、File、Workflow、Job、Notice、Realtime 等 | 提供可被业务项目复用的后端业务能力。 |
| 前端能力 | Admin Shell、Admin Pages、Common、Form、RBAC、File、Workflow、Job 等 | 提供管理端运行壳、页面注册、公共组件和领域页面。 |
| 业务项目能力 | Business Starter、Mango CLI、Business PMO | 创建业务项目、初始化环境、接入能力和执行交付流程。 |
| 文档与治理 | PMO rules、templates、designs、plans、evidence | 约束研发过程，记录设计决定和可复核交付事实。 |

## 2. 基础设施能力

后端编译与运行基线为 Java 21，Maven 使用 `--release 21`；Context、Crypto、Org、System 和应用宿主统一继承该基线。入口见 [Parent README](../../mango/mango-parent/README.md) 和 [App README](../../mango/mango-app/README.md)。

[Common README](../../mango/mango-common/README.md) 提供公共模型入口；`PageResult.of` 对 `size <= 0` 返回 `pages=0`，保留原始 page、size、total 值。Resource 和 Workflow 的初始化与契约说明仍以各自 README 为准，测试路径或历史升级 fixture 不作为生产初始化入口。

| 模块 | 能做什么 | 不负责什么 | 说明入口 |
|---|---|---|---|
| Context | 保存当前请求、用户、租户、应用和登录域上下文。 | 不负责登录、授权或业务数据。 | [Context README](../../mango/mango-infra/mango-infra-context/README.md) |
| Persistence | 提供数据源、租户隔离、Flyway、Mapper 和持久化基础。 | 不负责业务实体和业务规则。 | [Persistence README](../../mango/mango-infra/mango-infra-persistence/README.md) |
| Event | 提供领域事件契约、进程内发布订阅和本地 Outbox；跨服务 transport 由平台事件模块显式启用。 | 不决定业务状态机和订阅方幂等语义。 | [Event README](../../mango/mango-infra/mango-infra-event/README.md) |
| KV | 提供 Memory、Redis、JDBC 等键值、锁和临时状态存储。 | 不替代业务数据库。 | [KV README](../../mango/mango-infra/mango-infra-kv/README.md) |
| Web | 提供 HTTP、请求上下文、错误响应和 Web 安全基础。 | 不定义具体业务 API。 | [Web README](../../mango/mango-infra/mango-infra-web/README.md) |
| Feign | 提供服务间 HTTP 调用和远程 API 适配。 | 不负责业务重试策略和数据权限。 | [Feign README](../../mango/mango-infra/mango-infra-feign/README.md) |
| Fileproc | 提供 Office、PDF、图片和文档转换处理。PDF 压缩使用 Ghostscript 重写结构并降采样图像，保留矢量文字。 | 不保存文件记录或决定文件权限。 | [Fileproc README](../../mango/mango-infra/mango-infra-fileproc/README.md) |
| Realtime | 提供 WebSocket、SSE 和跨实例实时消息传递；平台服务显式启用 server，业务服务使用 remote client。 | 不负责消息业务模板和接收人规则。 | [Realtime README](../../mango/mango-platform/mango-realtime/README.md) |
| Sensitive | 提供敏感字段处理和安全边界。 | 不拥有业务密钥或租户权限模型。 | [Sensitive README](../../mango/mango-infra/mango-infra-sensitive/README.md) |
| Module | 提供模块元数据、装配和运行态诊断。 | 不替代模块自身健康检查。 | [Module README](../../mango/mango-infra/mango-infra-module/README.md) |

## 3. 平台后端能力

### 3.1 身份、访问和授权

| 模块 | 能做什么 | 说明入口 |
|---|---|---|
| Auth | 提供登录、认证 Provider、登录回调和登录态接入。 | [Auth README](../../mango/mango-platform/mango-auth/README.md) |
| Identity | 管理用户、租户成员、身份标识和成员生命周期。 | [Identity README](../../mango/mango-platform/mango-identity/README.md) |
| Org | 管理组织、部门、岗位、组织树和成员组织关系。 | [Org README](../../mango/mango-platform/mango-org/README.md) |
| Integration | 提供连接器定义、集成凭证与连接实例的定义与声明（配置规范、认证规范、能力清单、凭证加密与轮换），并附带出站认证、令牌缓存、回调验签与解密工具类；不提供运行时调用。 | [Integration README](../../mango/mango-platform/mango-integration/README.md) |
| Authorization | 管理菜单、API 资源、权限标识、角色、角色数据范围、成员角色批量绑定和授权关系；角色授权可同时授予页面与按钮权限，按钮权限需随父页面一同授权，未同时授权的按钮请求按无权限处理；同时提供终端应用管理，以及“连接器定义 + 凭证 + 连接实例”的集成应用声明模型（配置按规范校验、凭证加密可轮换、能力按清单授权；只负责定义与声明，运行由业务域实现）；当前 Mango 部署按单租户能力运行，不宣称多租户运行时隔离，也不提供接口级授权、行级数据权限和调用审计。固定 API 资源声明与 Controller 扫描按方法和路径自动去重；人工接管优先于固定声明、Gateway 显式声明和 Controller 扫描，固定声明优先于 Controller 扫描。集成应用的入站认证本期只有 CLIENT_SECRET 具备运行时校验，其余方式和接口级授权不在本期能力范围内。 | [Authorization README](../../mango/mango-platform/mango-authorization/README.md) |
| Access | 提供权限检查、访问拦截和统一访问控制基础。 | [Access README](../../mango/mango-platform/mango-access/README.md) |
| Captcha | 提供验证码生成、校验和认证流程配套能力。 | [Captcha README](../../mango/mango-platform/mango-captcha/README.md) |

### 3.2 系统和资源

| 模块 | 能做什么 | 说明入口 |
|---|---|---|
| System | 管理系统字典、系统参数、国际化消息和系统基础数据。 | [System README](../../mango/mango-platform/mango-system/README.md) |
| Platform Event | 提供平台系统事件查询/详情/重消费接口以及跨服务事件 transport 的显式装配，仅平台服务声明 `/system/events` 模块。 | [Platform Event README](../../mango/mango-platform/mango-platform-event/README.md) |
| Resource Registry | 收集资源声明，按 Handler 同步菜单、字典、流程定义、文件配置等初始化资源；消息模板等运营可改数据使用 `SYNC_ONCE`。 | [Resource README](../../mango/mango-platform/mango-resource/README.md) |
| Domain | 管理业务域及其基础配置。 | [Domain README](../../mango/mango-platform/mango-domain/README.md) |
| Calendar | 管理日历、工作日和时间规则。 | [Calendar README](../../mango/mango-platform/mango-calendar/README.md) |
| Template | 管理打印模板、模板渲染和模板资源。 | [Template README](../../mango/mango-platform/mango-template/README.md) |

### 3.3 文件、流程和作业

| 模块 | 能做什么 | 说明入口 |
|---|---|---|
| File | 管理文件记录、存储配置、上传、下载、访问、信息编辑、内容替换和归档。 | [File README](../../mango/mango-platform/mango-file/README.md) |
| File Preview | 管理文档预览入口、转换状态和预览产物。 | [File Preview README](../../mango/mango-platform/mango-file-preview/README.md) |
| Workflow | 管理流程定义、业务申请、审批任务、办理人和审批进度；退回可指定目标办理人；角色/岗位/组织审批人在节点进入时按 `approvalMode` 展开为每人一条任务（或签一人办结、会签按比例、依次按序），成员变化对下一次提交生效；自动派单支持轮询、任务量最少（批量统计）、累计有效工作量 `TOTAL_TASKS`、流程亲和和节点亲和，并支持业务通过 `WorkflowAutoAssignmentStrategyProvider` SPI 扩展自定义策略（失败回落轮询，亲和命中不推进轮询游标）；按业务类型查询全部任务（业务主键可选，含在途、已办理、已终止，范围 `SELF`/`ALL`）；申请关键字 `applyKeyword` 模糊匹配申请编号、申请标题和申请摘要（摘要推荐 `名称：值，名称：值` 结构承载可检索业务字段）；申请可筛属性 `filterAttributes` 支持不少于 20 个业务自定义键值、多值字段和 `applyAttributeFilters` 精确筛选（条件间且、条件内或），可按 `applyTime` 排序并用 `applyTimeBegin/End` 过滤，同一批属性进入事件载荷 `applyAttributes` 和通知变量 `applyAttribute_<key>`；按业务键读取审批流转记录（发起/认领/通过/退回/驳回，多实例扁平返回，无行级数据权限）；默认通知可用 `mango.workflow.notice.enabled` 关闭，查看目标支持在申请快照 `customConfig` 中声明 `viewPath`、`viewQuery`、`viewActionLabel`（对待办提醒和终态通知都生效），`viewActionEnabled=false` 时不注入默认按钮。 | [Workflow README](../../mango/mango-platform/mango-workflow/README.md) |
| Job | 管理定时任务、任务执行、调度状态和执行记录。 | [Job README](../../mango/mango-platform/mango-job/README.md) |
| Notice | 管理站内消息、公告、通知渠道、消息模板和投递记录。 | [Notice README](../../mango/mango-platform/mango-notice/README.md) |
| Numgen | 管理编号规则和业务编号生成。 | [Numgen README](../../mango/mango-platform/mango-numgen/README.md) |

### 3.4 业务扩展模块

| 模块 | 能做什么 | 说明入口 |
|---|---|---|
| CMS | 提供内容、栏目和内容运营管理能力。 | [CMS README](../../mango/mango-platform/mango-cms/README.md) |
| Information | 提供表单定义、托管表单、公开提交、文件上传和采集记录处理能力。 | [Information README](../../mango/mango-platform/mango-information/README.md) |
| Home | 提供用户首页、首页模板和工作台能力。 | [Home README](../../mango/mango-platform/mango-home/README.md) |
| Link | 提供网址导航、链接分类和个人收藏。 | [Link README](../../mango/mango-platform/mango-link/README.md) |
| Payment | 提供支付订单、渠道、签名和回调处理。 | [Payment README](../../mango/mango-platform/mango-payment/README.md) |
| Grid Layout | 提供可配置的页面栅格布局能力。 | [Grid Layout README](../../mango/mango-platform/mango-grid-layout/README.md) |

## 4. 前端能力

| 包 | 能做什么 | 说明入口 |
|---|---|---|
| Admin Shell | 提供管理端运行壳、菜单装配、登录后初始化、页面承载，以及开发中心示例的右侧文档导航和代码展示基础组件。 | [Admin Shell README](../../mango-ui/packages/admin-shell/README.md) |
| Admin Pages | 提供管理页面注册表和页面插件接入。 | [Admin Pages README](../../mango-ui/packages/admin-pages/README.md) |
| Common | 提供公共组件、主题变量、API 契约和前端工具。 | [Common README](../../mango-ui/packages/common/README.md) |
| `@mango/form` | 提供配置驱动表单组件 `MangoForm`，用于中后台弹窗、抽屉和内嵌表单。 | [Form Frontend README](../../mango-ui/packages/form/README.md) |
| RBAC | 提供菜单、角色、权限、权限标识、数据范围、终端应用和集成应用管理页面。 | [RBAC README](../../mango-ui/packages/rbac/README.md) |
| `@mango/file` | 提供上传、附件列表、文件预览和文件管理页面。上传 API 支持可选实例级 `HttpClient`；未传入时保留原有默认请求路径，上传总超时和无进度超时独立配置。`downloadUrl(id, options)` 与 `download(id, options)` 支持 `compression` 与 `perFileTargetSizeBytes`，可由文件服务直接返回压缩内容。 | [File Frontend README](../../mango-ui/packages/file/README.md) |
| `@mango/workflow` | 提供流程管理页面、审批组件和 Workflow API。 | [Workflow Frontend README](../../mango-ui/packages/workflow/README.md) |
| `@mango/information` | 提供表单管理、表单设计、托管表单、公开提交、文件上传和采集记录页面及类型化 API。 | [Information Frontend README](../../mango-ui/packages/information/README.md) |
| `@mango/job` | 提供任务管理和调度页面。 | [Job Frontend README](../../mango-ui/packages/job/README.md) |
| `@mango/notice` | 提供消息中心、通知管理和通知展示组件。消息详情与顶部铃铛按「静态目标 → 菜单/已注册路由 → `fallbackTargetKey` → 消息中心」解析跳转，目标不可解析时退到消息中心而不是死路。 | [Notice Frontend README](../../mango-ui/packages/notice/README.md) |
| Mango CLI | 提供项目创建、workspace、开发、PMO 和交付命令；本地 Mango 应用启动支持空库 cold bootstrap 与已有 stable generation 的 rolling apply/finalize。 | [CLI README](../../mango-ui/packages/mango-cli/README.md) |

## 5. 业务项目和治理能力

| 能力 | 能做什么 | 说明入口 |
|---|---|---|
| Business Starter | 提供业务项目目录、后端/前端拓扑和初始化模板。 | [Business Starter](../../mango-business-starter/README.md) |
| Business PMO | 为业务仓提供版本化规则、模板、Agent 和检查工具。 | [Business PMO](../../mango-business-starter/business-pmo/README.md) |
| PMO Rules | 定义研发流程、开发规范、测试、交付和文档门禁。 | [PMO 总流程](../../mango-pmo/rules/00-dev-flow.md) |
| PMO Templates | 提供 BRD、SRS、TDD、Plan、验收和交付记录模板。 | [模板选择页](../../mango-pmo/templates/README.md) |

## 6. 模块协作关系

### 登录到菜单闭环

登录后菜单和页面入口由多个模块协作完成：

1. **Identity** 说明账号和租户成员是谁。
2. **Auth** 负责认证、登录回调和登录上下文。
3. **Authorization** 负责菜单、按钮、API 资源、角色和权限事实。
4. **Access** 负责访问检查和拦截；**Admin Shell** 负责把可用菜单装配为页面入口。

完整责任、权限校验和失败边界仍以各模块 README 为准；前端显示菜单不是最终授权决定。

## 7. 排障入口

运行时失败先看对应模块 README 的配置、权限、租户和失败边界；页面问题再看对应前端包 README；跨模块问题进入[业务接入场景手册](../guides/business-integration/README.md)。

## 8. 如何使用本页

1. 先按模块名称和职责判断能力归属。
2. 进入对应 README，查看完整 API、配置、权限、租户和失败边界。
3. 需要多个模块协同时，再查看[业务接入场景手册](../guides/business-integration/README.md)。
4. 需要长期约束时查看 `mango-pmo/rules/**`；需要历史原因时查看 `mango-docs/designs/**`、`plans/**` 和 `evidence/**`。

能力地图不复制模块 README 的详细内容，也不承载 Issue、Release 或交付历史。
