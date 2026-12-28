# Mango Resource

> **场景 / 路径：** `声明文件 -> Registry -> ResourceHandler -> 目标表`；适用于菜单、字典和流程定义等系统资源。
>
> **边界 / 源码：** Resource 不保存业务运行数据、不替代 Owner Service、不执行 Flyway SQL；入口为 [`ResourceRegistryCoreConfiguration.java`](mango-resource-core/src/main/java/io/mango/resource/core/config/ResourceRegistryCoreConfiguration.java)。先看“1.1”，再看“4. 接入方式”和“14. 问题排查”。

## 1. 概览

`mango-resource` 是 Mango 的资源注册中心，只负责资源声明采集、注册、同步、覆盖控制、审计和变更追踪。

它不保存目标资源内容。字典、系统参数、消息模板、工作流配置、编号规则、打印模板、文件配置等真实数据仍由各目标模块自己的表维护。

## 1.1 数据治理快速判断

业务 Agent 和 Mango 框架开发 Agent 处理初始化数据时，先按下面判断：

| 场景 | 入口 | 关键配置 |
|------|------|----------|
| 正式内置资源，例如菜单、字典、流程定义、预置文件、系统配置 | `META-INF/mango/resources/` | 默认 `BOOTSTRAP_REQUIRED`，由 Bootstrap 在 Runtime 前同步。 |
| 演示站点、演示角色、演示流程、演示日历、sample job | `META-INF/mango/demo/` | 只有 `mango.resource.registry.demo-enabled=true` 才扫描。 |
| 首次初始化后用户或业务运行时会改的数据 | Resource 声明 | 使用 `sync-mode: SYNC_ONCE`（旧值 `INIT_ONLY`）。 |
| 表结构、索引、约束、大 SQL、停机升级 SQL | Flyway | 见 `mango-infra-persistence` README。 |
| 用户创建的业务单据、流程实例、任务实例、日历事件、用户改的角色授权 | 业务 Owner Service | 不进入 Resource 声明。 |

Resource 不执行 SQL 文件。DDL、大 SQL、磁盘 SQL 和远程 URL SQL 统一走 `mango-infra-persistence`；结构化资源、流程定义以及 `FILE_ASSET` 二进制制品由 Bootstrap Resource 步骤按稳定身份幂等物化。

### 1.2 Bootstrap 与 Runtime

Resource 声明的 `execution-phase` 与 `sync-mode` 正交：

| `execution-phase` | 执行位置 | 语义 |
|-------------------|----------|------|
| `BOOTSTRAP_REQUIRED` | `bootstrap apply` | Runtime 前必须完成；未声明时的兼容默认值。 |
| `RUNTIME_EVENTUAL` | Runtime 后台 worker | 不阻断流量，只有权威 generation 可持续对账。 |
| `MANUAL` | 管理员显式入口 | 只进入计划，不自动物化。 |

`bootstrap apply --strategy=rolling` 的 expand 只新增或更新，不因本代 manifest 缺失而回收旧资源。`bootstrap finalize` 才基于完整模块快照处理缺失资源和显式删除。所有远程注册命令携带 environment、generation、manifest fingerprint 和 fencing token；旧实例无法覆盖新代资源。

历史 Flyway 中如果保留旧字典、旧菜单或旧 demo seed，只能作为历史库兼容证据，不能作为新增资源声明模板。新增或调整字典、菜单、角色、工作流等小资源时，先看当前 handler 是否开放，再按本 README 的 Resource 声明和 `sync-mode` 处理。

### 1.3 业务 Flyway 资源迁移

资源数据迁移同时面对历史版本、当前版本和运行期数据时，按业务身份幂等处理：

| 规则 | 要求 |
|---|---|
| 源数据 | 只取当前激活、未删除版本，并按稳定业务身份去重。 |
| `variant_key` | 仅为生成细节时不参与存在判断；有业务含义时纳入唯一条件。 |
| 运行期数据 | 目标已存在时跳过，不覆盖或删除。 |
| 重试 | 使用 `NOT EXISTS` 或明确的 `ON DUPLICATE KEY UPDATE`；禁止 `INSERT IGNORE`。 |
| 测试 | 覆盖当前源、历史与当前共存、运行期数据、部分失败重试、重复执行。 |

后台 `SYNC_ONCE` 记录优先于系统声明；删除写 tombstone，系统同步不重建。旧值 `MANUAL`/`INIT_ONLY`/`LOCKED` 兼容读取并映射为 `SYNC_ONCE`。

### 1.4 后台数据与指纹

`manifestFingerprint`、`moduleHash`、`sourceHash`、`generation` 和 `fencingToken` 均来自声明内容或发布代次。后台 CRUD 只改 registry 和目标表，不改变这些值，也不会单独触发栅栏失败。

| 操作 | 做法 |
|---|---|
| 增 | 使用 `SYNC_ONCE`（旧值 `MANUAL`/`INIT_ONLY`），不要使用 `SYNC_ALWAYS`。 |
| 改 | 可被后台修改的声明使用 `SYNC_ONCE`，Handler 返回 `PRESERVED`。 |
| 删 | 调用 `DELETE /resource/registries` 写 tombstone；不要直删表。 |
| 变更声明 | 按升级流程递增 `version` 和 generation，不改历史清单。 |

资源迁移遵循 1.3；同 `bizKey` 冲突时托管记录优先，系统声明跳过并记录诊断。

## 2. 模块结构

| 模块 | 职责 |
|------|------|
| `mango-resource-api` | 严格 HTTP 契约，包含注册、管理、目标执行 API 及 Command/Query/VO/错误码；不承载本地动态 SPI。 |
| `mango-resource-support` | Resource 专属 common，包含 `ResourceProvider`、`ResourceHandler`、声明文件加载、采集、配置绑定、同步状态契约和纯 Java 目标执行器；不访问数据库、不暴露 HTTP。 |
| `mango-resource-core` | 本地注册中心核心逻辑，负责同步编排、hash 比对、锁、注册表、同步日志和变更日志。 |
| `mango-resource-starter` | 本地资源注册中心 starter，装配 core、Mapper 和 `/resource/**` 管理接口。 |
| `mango-resource-sync-starter` | 装配 Bootstrap Resource contributor、Runtime eventual worker 和 `/resource/targets/**` 目标执行入口；汇总文件声明和 Java Provider 后调用 `ResourceDeclarationApi`。 |
| `mango-resource-starter-remote` | 微服务远程客户端适配，提供注册上报 Feign 实现和动态目标地址客户端。 |

## 3. 功能清单

- 采集 classpath JSON/YAML 资源声明和 Java `ResourceProvider` 声明。
- 将声明写入 `resource_registry`，并记录同步日志和变更日志。
- 按资源类型调用目标模块 `ResourceHandler` 完成创建、更新、禁用和删除。
- 支持 `SYNC_ALWAYS`、`SYNC_ONCE` 同步模式和强制同步；`AUTO`、`INIT_ONLY`、`MANUAL`、`LOCKED` 为兼容读取的旧值。
- 支持 `BOOTSTRAP_REQUIRED`、`RUNTIME_EVENTUAL`、`MANUAL` 执行阶段和 generation fencing。
- 支持正式资源和 demo 资源目录隔离，demo 默认不扫描。
- 支持本地单体注册中心和微服务远程上报两种拓扑。
- 支持构建期生成模块完整 manifest 和内容寻址文件包；部署时优先消费该不可变 manifest。
- 按环境持久化模块 receipt；相同模块 hash 在内部声明解析前整模块跳过。
- 提供后台管理接口查询注册资源、同步日志、变更日志和处理器字段契约。
- 为模块运行态诊断记录本 JVM 本次声明 fingerprint 与物化结果；历史 SUCCESS 不能单独证明当前可用。

## 4. 接入方式

实现本地 `ResourceProvider`、`ResourceHandler` 或构造资源声明的模块依赖 support：

```xml
<dependency>
    <groupId>io.mango.platform.resource</groupId>
    <artifactId>mango-resource-support</artifactId>
</dependency>
```

只有调用严格 HTTP 契约或使用 Command/Query/VO 的模块才直接依赖 `mango-resource-api`。

本地提供资源注册中心的应用依赖：

官方单体聚合入口 `mango-admin-starter` 已包含以下本地 Resource Registry runtime；只有自定义单体聚合或平台服务入口需要显式声明。

```xml
<dependency>
    <groupId>io.mango.platform.resource</groupId>
    <artifactId>mango-resource-starter</artifactId>
</dependency>
<dependency>
    <groupId>io.mango.platform.resource</groupId>
    <artifactId>mango-resource-sync-starter</artifactId>
</dependency>
```

微服务中只上报资源声明的业务应用依赖：

```xml
<dependency>
    <groupId>io.mango.platform.resource</groupId>
    <artifactId>mango-resource-starter-remote</artifactId>
</dependency>
<dependency>
    <groupId>io.mango.platform.resource</groupId>
    <artifactId>mango-resource-sync-starter</artifactId>
</dependency>
```

普通业务模块和公共能力模块不得依赖 `mango-resource-core` 或部署 starter；它们通过 `mango-resource-support` 声明 Provider/Handler，最终应用按拓扑选择 starter。

### 4.1 业务部署拓扑

| 部署方式 | 依赖选择 | 说明 |
|----------|----------|------|
| 官方单体 | `mango-admin-starter` | 已包含本地 Resource Registry runtime 和声明同步入口。 |
| 自定义单体 | `mango-resource-starter` + `mango-resource-sync-starter` | 同一 JVM 内采集声明、写 registry、调用本地 handler。 |
| Resource 能力服务 | `mango-resource-starter` + `mango-resource-starter-remote` | 作为远程注册中心，并通过动态目标客户端向其它能力服务分发。 |
| 普通微服务或能力 app | `mango-resource-starter-remote` + `mango-resource-sync-starter` | 采集本服务声明并远程上报，同时为本服务 Handler 提供目标执行入口。 |
| 仅目标资源服务 | 本模块业务 starter + `mango-resource-sync-starter` | 消费跨服务分发的目标资源批次；可通过配置关闭声明上报。 |

业务 `core`、`support`、普通 starter 模块只声明资源或实现 handler，不直接选择部署拓扑。是否本地同步或远程上报由最终 app 决定。

## 5. 配置说明

`mango-resource` 配置前缀为 `mango.resource.registry`。

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `enabled` | `true` | 是否启用资源注册和资源声明同步。 |
| `fail-on-conflict` | `true` | 资源 ID 或 `resourceType + bizKey` 冲突时是否启动失败。 |
| `instance-id` | 空 | 同步锁持有者标识，为空时使用当前 JVM 进程名。 |
| `lock-ttl-seconds` | `300` | 多实例同步锁 TTL。 |
| `shutdown-wait-seconds` | `25` | 停服时等待在途同步释放 lease 的最长时间；默认低于 Spring Boot 单 shutdown phase 的 30 秒预算。若调大，必须同步调大 `spring.lifecycle.timeout-per-shutdown-phase` 与 CLI `stopTimeoutMs`。 |
| `locations` | `classpath*:META-INF/mango/resources/*.{json,yml,yaml}` | 声明文件扫描路径。 |
| `demo-enabled` | `false` | 是否额外扫描 demo 资源声明。 |
| `demo-locations` | `classpath*:META-INF/mango/demo/*.{json,yml,yaml}` | demo 资源声明扫描路径。 |
| `artifact-output-directory` | 空 | 仅供构建专用入口使用的输出目录；正式 POM 传 `${project.build.outputDirectory}`，普通 Runtime 不因该值启动生成器。 |
| `remote.enabled` | `true` | `mango-resource-sync-starter` 是否向注册中心上报声明。 |
| `remote.app-code` | 空 | 远程上报应用编码，空时取 `spring.application.name`。 |
| `remote.service-code` | 空 | 远程上报服务编码，空时取 `spring.application.name`。 |
| `remote.retry-interval` | `10s` | 瞬态失败的首次重试间隔。 |
| `remote.retry-max-interval` | `1m` | 指数退避和抖动后的最大重试间隔。 |

声明文件的 `mango.resource.moduleCode` 同时是模块归属：当该模块被 `mango.persistence.flyway.modules.<module>.enabled=false` 显式关闭时，声明文件整体跳过（含 `moduleDependencies` 与打包产物中的模块清单），避免访问未初始化的模块表；启动日志输出 `Skipping portable resource declarations of disabled module: module=..., declarations=..., reason=..., source=...`，`reason` 取自闭模块的 `skip-reason`。未在 `modules` 中配置的模块视为启用，行为不变。

本地注册中心应用必须提供 `mango-infra-kv` 的 `ILeaseLocker`。Mango 单体和平台服务默认通过 `mango-infra-kv-starter` 提供 JDBC、Redis 或 Memory lease；自定义 KV 没有原子 lease 能力时启动失败。

微服务允许 Bootstrap 执行器、Resource 注册中心和被依赖资源所属服务乱序启动。远程失败、父资源尚未注册或注册中心锁竞争时，`bootstrap apply` 返回未完成并由发布编排重试；注册中心不得在未取得锁、实际未处理声明时返回成功。Runtime 只接管 `RUNTIME_EVENTUAL` 声明，后台 worker 在持有当前 generation write authority 时周期性对账，失败不阻断流量并在下一周期重试。

`BOOTSTRAP_REQUIRED` Resource 与 System 租户基础数据都由 Bootstrap 明确步骤执行；Runtime readiness 只校验同一 environment、generation、manifest fingerprint 的成功回执，不再通过启动期 `ResourceSyncRunner` 扫描和阻断流量。Actuator 的 `resourceStartupHealthIndicator` 继续汇总 Runtime 可用性参与者；liveness 不受 eventual 对账错误影响。

## 6. API 与扩展

核心扩展点：

| 类型 | 用途 |
|------|------|
| `ResourceProvider` | Java 代码提供资源声明。 |
| `ResourceHandler` | 目标模块消费资源声明并落库。 |
| `ResourceTargetExecutor` | 在当前 JVM 中按资源类型调度 `ResourceHandler`；自身不访问数据库。 |
| `ResourceDeclarationApi` | 本地或远程注册资源声明。 |
| `ResourceHandlerSpec` | 暴露资源处理器字段契约，供后台和文档查看。 |
| `ResourceSynchronizationStatus` | 暴露 Runtime 可用性参与者的当前状态。 |
| `ResourceSynchronizationCompletedEvent` | 初次失败后的重试首次成功时发布，驱动同 JVM 下游幂等对账。 |

租户型 `ResourceHandler` 必须通过 `executionTenantField()` 声明资源声明中的租户字段，通常为 `tenantId`。完整 FINALIZE 回收缺失资源时，Resource Registry 会先检查该字段；历史 Registry 行缺少租户范围时只告警跳过，不调用 Handler、不修改 Registry 行，也不猜测租户。有效租户行和其它真实清理失败仍保持原有处理与 fail-closed 语义。

### 6.1 稳定引用与幂等处理

跨模块 Resource 关系推荐使用固定 `resourceId`、领域 `code` / `bizCode` 或 `resourceType + bizKey` 表达。目标
Handler 按这些稳定身份幂等查询和写入，而不是把运行时生成的目标表主键或执行先后写入声明合同。完整约束见
[模块分层规范](../../../mango-pmo/rules/backend/05-module.md)。

例如子菜单引用父菜单时保存稳定 `parentCode`，Handler 按 code 幂等解析目标；重复调用得到相同结果。稳定身份暂未
解析到目标时，Handler 不写入不稳定外键并保持同步可重入，使后续 Bootstrap、EVENTUAL reconciliation 或显式同步
能够重试收敛；格式非法、类型不匹配等不可能满足的引用则明确失败。

已发布声明的 `id` 视为冻结。修改 `id` 等于新增一个资源，并让旧资源变成清单缺席；需要调整身份时必须同时显式退役旧资源，
不得直接复用或改写已发布 `id`。同一 `resourceType + bizKey` 只应有一个声明来源，重复声明会让升级在资源同步阶段中断。

### 6.2 兼容性排序提示（不建议使用）

以下能力继续兼容已有声明，但不得作为新 Resource 业务关系的正确性前提：

- `ResourceHandler.dependsOnResourceTypes()`：只对本次变化批次中确实需要写入的资源类型做拓扑排序，不会因前置类型变化而重放 hash 未变化的 Resource。
- `ResourceProvider.moduleDependencies()`：构建 manifest 的模块级协调顺序，只用于少量稳定的平台初始化边界。
- 声明文件 `moduleDependencies` / `module-dependencies`：模块固定前置关系。

`dependsOnResourceTypes()` 的依赖类型未进入变化批次时不强制失败，目标关系仍由 Handler 使用稳定身份解析和校验；
依赖图成环时则在调用 Handler 前失败并输出循环路径。

`moduleDependencies()` 仍用于构建 manifest 的模块拓扑排序，依赖缺失或成环时 fail closed。classpath 声明文件可在
`mango.resource` envelope 中使用 `moduleDependencies`（YAML 也可写作 `module-dependencies`）；同一模块的多个声明
文件重复提供该字段时，依赖列表保持一致。

现有声明继续按原规则校验缺失依赖和循环依赖。新增或重构 Resource 推荐改用稳定身份与幂等 Handler；关于正确性
前提的规范性约束以[模块分层规范](../../../mango-pmo/rules/backend/05-module.md)为准。

资源声明来源支持：


| 来源 | 说明 |
|------|------|
| JSON | classpath 下声明文件，适合菜单树等数据量较大的结构化资源。 |
| YAML | 与 JSON 相同结构，适合字典、模板、编号规则等少量显式配置。 |
| Java Provider | 实现 `ResourceProvider`，直接返回资源声明。 |
| 自定义扫描 Provider | 适合接口权限、菜单、运行时路由等不适合写成配置文件的资源。 |

默认扫描路径：

```text
classpath*:META-INF/mango/resources/*.json
classpath*:META-INF/mango/resources/*.yml
classpath*:META-INF/mango/resources/*.yaml
```

demo 资源默认扫描路径：

```text
classpath*:META-INF/mango/demo/*.json
classpath*:META-INF/mango/demo/*.yml
classpath*:META-INF/mango/demo/*.yaml
```

demo 路径只有 `mango.resource.registry.demo-enabled=true` 时才会追加扫描。默认启动只读取正式资源目录。demo 数据跟随所属模块发布，但不进入默认包扫描结果，也不要求单独 demo starter。

推荐命名：

```text
META-INF/mango/resources/{module}-common-{resource}.{json,yml,yaml}
META-INF/mango/demo/{module}-demo-{resource}.{json,yml,yaml}
```

示例：

```text
workflow-common-menu.json
payment-common-domain.yml
payment-common-numgen.yml
job-common-message.yml
template-common-dict.yml
```

菜单树等大资源优先使用 JSON，减少重复缩进和视觉噪音；少量配置可使用 YAML。

大 SQL、全国行政区划、年度日历等大数据不要写成 Resource YAML/JSON。它们应使用 `mango-infra-persistence` 的 `filesystem:` 或 `http(s)` Flyway locations，或由模块 Owner Service 提供批量导入。

声明文件必须包含 `schemaVersion`、`moduleCode`、`moduleName` 和 `declarations`。loader 会校验 schema 版本和结构完整性；错误信息包含来源路径，方便定位坏文件。

新增菜单使用 `AUTH_MENU`，例如：

```text
src/main/resources/META-INF/mango/resources/system-common-menu.json
```

新增字典、系统参数、消息模板、编号规则、打印模板、文件配置等资源使用对应目标模块 README 中列出的资源类型和字段契约。

### 6.1 当前已开放资源类型

Resource Registry 能否同步某个资源类型，以运行时是否装配对应目标模块的 `ResourceHandler` 为准。`ResourceTypes` 中的常量不等于已经开放使用。

当前代码中已有 handler 的资源类型如下：

| 目标模块 | 已开放资源类型 |
|----------|----------------|
| `mango-system` | `SYSTEM_DICT`、`SYSTEM_CONFIG`、`SYSTEM_TENANT`、`SYSTEM_AREA`、`I18N_MESSAGE` |
| `mango-domain` | `BUSINESS_DOMAIN` |
| `mango-authorization` | `AUTH_MENU`、`AUTH_ROLE`、`AUTH_ROLE_DATA_SCOPE`、`AUTH_SUBJECT_ROLE`、`API_RESOURCE` |
| `mango-org` | `ORG_UNIT`、`ORG_POST` |
| `mango-identity` | `IDENTITY_USER`、`ORG_MEMBER_BINDING` |
| `mango-notice` | `MESSAGE_CHANNEL`、`MESSAGE_TEMPLATE` |
| `mango-workflow` | `WORKFLOW_CATEGORY`、`WORKFLOW_TEMPLATE_CATEGORY`、`WORKFLOW_NODE_DEFINITION`、`WORKFLOW_DEFINITION` |
| `mango-numgen` | `SEQUENCE_RULE` |
| `mango-template` | `PRINT_TEMPLATE` |
| `mango-job` | `JOB_DEFINITION` |
| `mango-file` | `FILE_STORAGE_CONFIG`、`FILE_SETTINGS` |
| `mango-ai` | `AI_PROVIDER_CONNECTION`、`AI_MODEL`、`AI_PROMPT`、`AI_SKILL`、`AI_SERVICE` |
| `mango-cms` | `CMS_SITE`、`CMS_SITE_SETTING`、`CMS_SITE_CATEGORY`、`CMS_CONTENT_CATEGORY`、`CMS_CONTENT`、`CMS_CONTENT_PUBLISH`、`CMS_NAVIGATION`、`CMS_ADVERTISEMENT`、`CMS_AD_DELIVERY` |

声明新资源前先确认：

- 目标应用已经依赖对应目标模块 starter 或 core，并能装配该类型的 `ResourceHandler`。
- CMS 内容分类等资源必须使用目标模块提供的 `ResourceHandler`，不能把 Resource 声明误当作 Flyway 或运行时业务 CRUD。
- 字段名和字段类型以目标 handler 暴露的 `ResourceHandlerSpec` 为准，可通过 `/resource/handler-specs` 查看当前应用实际装配结果。
- 资源声明只能证明 Resource Registry 调用了目标 handler；是否覆盖目标模块业务语义，要由目标模块自己的 README、集成测试或验收用例说明。

以下资源类型目前只是保留常量或设计预留，不能作为已支持能力使用：

| 资源类型 | 当前状态 | 现阶段使用方式 |
|----------|----------|----------------|
| `MESSAGE_EVENT` | 无目标表字段契约和 `ResourceHandler`。 | 通知资源当前使用 `MESSAGE_CHANNEL` 和 `MESSAGE_TEMPLATE`。事件、路由或触发规则需要等 notice 模块补齐 handler 后再开放。 |

## 7. 声明文件示例

```yaml
mango:
  resource:
    schema-version: 1
    module-code: payment
    module-name: 支付
    declarations:
      SEQUENCE_RULE:
        - id: "2026061800600000002"
          version: 1
          biz-key: payment.numgen.pay-order-no
          name: 支付订单号
          target-module: numgen
          sync-mode: SYNC_ALWAYS
          status: ACTIVE
          fields:
            generatorId: { type: LONG, value: 900000000002 }
            genKey: { type: STRING, value: PAY_ORDER_NO }
            genName: { type: STRING, value: 支付订单号 }
            domainCode: { type: STRING, value: PAYMENT }
```

## 8. 通用字段

| 字段 | 类型 | 必填 | 含义 |
|------|------|------|------|
| `id` | `STRING` | 是 | 资源稳定 ID，使用雪花算法生成并永久保持稳定。 |
| `version` | `INT` | 是 | 资源声明版本，声明内容升级时递增。 |
| `resource-type` | `STRING` | 由分组决定 | 资源类型，例如 `SYSTEM_DICT`、`SEQUENCE_RULE`。 |
| `module-code` | `STRING` | 是 | 声明来源模块。 |
| `module-name` | `STRING` | 否 | 声明来源模块名称。 |
| `biz-key` | `STRING` | 是 | 资源业务稳定键，推荐 `业务域.对象.动作`。 |
| `name` | `STRING` | 否 | 资源显示名。 |
| `target-module` | `STRING` | 是 | 消费资源的目标模块。 |
| `sync-mode` | `ENUM` | 否 | `SYNC_ALWAYS`、`SYNC_ONCE`，默认 `SYNC_ALWAYS`；旧值 `AUTO`、`INIT_ONLY`、`MANUAL`、`LOCKED` 兼容读取。 |
| `status` | `ENUM` | 否 | `ACTIVE`、`DISABLED`、`DEPRECATED`、`REMOVED`，默认 `ACTIVE`。 |
| `fields` | `MAP` | 是 | 目标模块定义的字段。 |

`sync-mode` 语义：

| 模式 | 行为 | 适用场景 |
|------|------|----------|
| `SYNC_ALWAYS` | 声明版本或内容变化时调用目标 handler 覆盖目标数据；声明从清单消失时停用目标。 | 后续升级应由模块持续维护的数据（菜单、按钮权限、接口资源、字典）。 |
| `SYNC_ONCE` | 首次同步创建目标数据；目标已存在后只更新 registry 声明元数据，不覆盖目标业务表，也不因声明消失而停用。 | 用户、组织、岗位、成员绑定、表单、提示词、行政区划、支付渠道等铺底/业务数据。 |

升级约束：`ResourceSyncMode` 的旧常量在编译期被各模块处理器直接引用，升级必须把 `mango-resource-*` 与引用它的 starter 整批发布；只升级 `mango-resource-api`/`mango-resource-core` 会在运行期抛 `NoSuchFieldError`（本地真实库验证复现）。

声明文件中 `sync-mode` 支持 `SYNC_ONCE`、`sync-once`、`sync_once` 写法；旧值 `INIT_ONLY`、`MANUAL`、`LOCKED` 读取时映射为 `SYNC_ONCE` 并输出弃用告警，`AUTO` 映射为 `SYNC_ALWAYS`。新声明只写新值。

已执行过 1.1.0 或 1.1.1 的老库，由 `V5__normalize_legacy_resource_sync_modes.sql` 将 `resource_registry.sync_mode` 中的旧持久化值一次性归一为 `SYNC_ALWAYS` 或 `SYNC_ONCE`。该迁移只修改 Registry 元数据，不调用 Resource Handler，不修改目标资源表、ownership、版本或 Hash；升级后旧值查询应返回 0 行。

### 9.x 资源归属（ownership）

`resource_registry.ownership` 记录这条登记行归谁所有，决定声明能否覆盖或停用它：

| 归属 | 含义 | 声明能否覆盖 | 声明缺失能否停用 |
|---|---|---|---|
| `RESOURCE_MANAGED` | 由 Resource 声明创建或更新，未被人工接管 | 能 | 能 |
| `MANUAL_TAKEOVER` | 运行时被人工接管（后台新增资源、后台切换同步模式、后台删除） | 不能 | 不能 |
| `UNKNOWN` | 历史数据无法证明来源 | 不能，除非声明能证明归属 | 仅完整 FINALIZE 且来源范围一致时允许接管回收 |

- 新登记行写入 `RESOURCE_MANAGED`；升级前已存在的行默认 `UNKNOWN`（`V4__add_resource_registry_ownership.sql`）。
- `UNKNOWN` 行在声明能证明归属（同来源 `app_code` / `service_code` / `module_code`）时自动升级为 `RESOURCE_MANAGED`，之后恢复正常同步；缺失资源只有在完整成功的 `FINALIZE` 快照中，且来源范围一致、`sync_mode = SYNC_ALWAYS` 时才允许接管并回收。
- `MANUAL_TAKEOVER` 行始终受保护；要交还声明管理，用 `PUT /resource/registries/sync-mode` 切回 `SYNC_ALWAYS`，归属回到 `RESOURCE_MANAGED`。
- `EXPAND`、部分扫描和 `SYNC_ONCE` 不表达删除语义。无法证明来源的 `UNKNOWN` 行在普通同步中只告警并保持原状态。

- 归属认领只要求身份一致（同 `resourceId` + `resourceType` + `bizKey`）；来源 `app_code` / `service_code` / `module_code` 漂移时会输出 `WARN` 并完成认领，不再静默跳过。
- 每次 `FINALIZE` 会输出一行 `Mango resource ownership unproven`，汇总被人工接管或来源无法证明、因此保持原状的缺失资源条数与类型分布。回收成功后保留 `resource_registry` 的 `REMOVED` 墓碑，稳定 ID、`source_hash` 和审计历史不变。

字段类型支持：

| 类型 | 说明 |
|------|------|
| `STRING` | 字符串。 |
| `INT` | 32 位整数。 |
| `LONG` | 64 位整数。 |
| `DECIMAL` | 十进制数。 |
| `BOOLEAN` | 布尔值。 |
| `DATE` | 日期。 |
| `DATETIME` | 日期时间。 |
| `JSON` | JSON 内容。 |
| `OBJECT` | 对象。 |
| `LIST` | 列表。 |
| `FILE` | 文件引用，支持 `classpath:` 地址。 |

## 9. 数据与初始化

Flyway 路径：`mango-resource-core/src/main/resources/db/migration/resource`。

| 表 | 作用 |
|----|------|
| `resource_registry` | 记录资源 ID、类型、bizKey、目标表、目标 ID、`source_hash`、`last_sync_time`、同步模式和状态。 |
| `resource_sync_log` | 记录每次同步、跳过、禁用、删除的结果。 |
| `resource_change_log` | 记录注册资源内容变化。 |
| `resource_module_receipt` | 记录 environment/app/service/module 最后成功安装的 hash、generation、manifest fingerprint 和 `EXPANDED`/`FINALIZED` 状态。 |

资源注册中心只保存声明索引和同步审计数据。字典、系统参数、消息模板、编号规则、工作流配置等目标资源仍由目标模块自己的 migration 和资源处理器维护。

`resource_registry` 的资源 ID 和 `resourceType + bizKey` 是全局唯一身份，不按可空 `tenant_id` 分区。历史版本曾将 `tenant_id` 放入唯一键，MySQL 对 `NULL` 允许重复；`V3__normalize_resource_registry_unique_keys.sql` 会在同一老库增量升级时移除该歧义。历史 `NULL tenant_id` 记录在缺失资源禁用阶段不能安全推导租户上下文时只告警并跳过，不阻断 Bootstrap。

`V5__normalize_legacy_resource_sync_modes.sql` 只收敛历史 `sync_mode` 存储值：`AUTO` 变为 `SYNC_ALWAYS`，`INIT_ONLY`、`MANUAL`、`LOCKED` 变为 `SYNC_ONCE`。迁移不会重放目标 Handler；执行后可用以下查询确认旧值已清零：

```sql
SELECT sync_mode, COUNT(*)
FROM resource_registry
WHERE sync_mode IN ('AUTO', 'INIT_ONLY', 'MANUAL', 'LOCKED')
GROUP BY sync_mode;
```

Runtime 前由 `ResourceBootstrapStepContributor` 扫描并幂等同步 `BOOTSTRAP_REQUIRED` 声明；Runtime 中由 `ResourceEventualReconciliationWorker` 只对账 `RUNTIME_EVENTUAL` 声明。本地注册中心由 `ResourceRegistryService` 完成目标资源 upsert、disable 和 delete。

Runtime eventual worker 每轮仍重新收集声明，并使用独立 canonical mapper 计算包含当前 Bootstrap authority、来源服务、受管模块和声明内容的 fingerprint。fingerprint 与本进程最近一次成功提交相同时跳过远程全量注册并只记录 DEBUG；声明或 authority 变化时重新提交，远程失败不会推进成功 fingerprint，下一轮继续重试。该状态不持久化，应用重启后的首次轮次会重新提交。

声明 identity 与 Bootstrap 步骤 fingerprint 使用独立、确定性的 canonical JSON mapper，按稳定属性/Map key 顺序序列化，不继承宿主应用的 HTTP/Web Jackson module。相同 typed declaration 在非 Web Bootstrap 与 Web Runtime 中生成相同 hash，包括值类型为 `LONG` 且 Runtime 把 HTTP `Long` 输出为字符串的场景。DEBUG 诊断只记录模块、声明数量和逐步骤 hash，不打印完整声明内容。

### 9.1 构建 manifest 与模块 receipt

最终应用可以在 Maven `process-classes` 阶段调用 `ResourceManifestBuildApplication`，输出：

```text
META-INF/mango/resource-bootstrap-manifest.json
META-INF/mango/files-manifest.json
META-INF/mango/files.bundle/objects/<sha256>
```

构建入口使用不含 component scan 和 Spring Boot auto-configuration 的最小 Spring context，只加载声明文件、`FileResourceProvider` 以及 `artifact-context-sources` 显式列出的确定性 Provider 配置，不创建 DataSource、Flyway 或普通 Bootstrap。`asset:` 文件在构建时校验 SHA-256 并改写为 bundle 内的内容寻址 classpath 位置；部署端继续复用 `FILE_ASSET` Handler 和当前 `FileStorage` 路由物化 Local/S3/MinIO 等目标后端。

Spring Boot 可执行 JAR 将上述 `META-INF` 条目保留在 JAR 根目录。Bootstrap 发现 `resource-bootstrap-manifest.json` 时优先读取外层模块 envelope；未提供构建 manifest 的旧应用继续走运行时 Provider/声明扫描兼容路径。

每个模块 hash 继续覆盖模块 code、兼容性依赖提示和完整规范化声明。服务端先读取 `resource_module_receipt`：

| receipt 条件 | 行为 |
|--------------|------|
| hash 相同且状态满足 EXPAND | 不解析模块内部声明，不调用 Handler，不写 registry、sync log 或 change log。 |
| hash 相同且状态满足 FINALIZE | 仍解析并校验完整模块快照，只执行缺失资源对账；不会因旧 receipt 隐藏历史残留。 |
| hash 变化 | 解析并校验该模块完整声明，按模块协调；成功后才写 receipt。 |
| EXPAND 成功 | receipt 进入 `EXPANDED`；不回收缺失资源。 |
| FINALIZE 成功 | 所有模块同步成功后才回收缺失的 `SYNC_ALWAYS` 资源；目标支持时物理删除，Registry 保留 `REMOVED` 墓碑并进入 `FINALIZED`。 |
| 协调、回收失败或 generation fence 失效 | 不推进本次成功 receipt；目标已完成的动作必须可重试且幂等。 |

构建 POM、Boot JAR 检查以及与 cold baseline、sealed release manifest 的关系见[业务 API 构建期 cold baseline](../../../mango-docs/guides/operations/build-time-cold-baseline.md)。

### 9.2 Resource 数据库 baseline

最终业务应用可以在 `mango:baseline-generate` 中配置 `resourceApplicationClass`。生成器完成 Flyway 双回放后，在两套临时库分别执行正式 `bootstrap apply`，并把可移植目标状态和 `resource_registry.source_hash` 合入模块 BSQL。

`ResourceHandler.baselinePolicy()` 决定 Handler 是否在构建期执行：

| 策略 | 行为 |
|---|---|
| `PORTABLE` | 默认值；只写本地、可移植数据库状态，可进入 BSQL。 |
| `ENVIRONMENT_REQUIRED` | 依赖凭据、对象存储、主机路径、外部服务或部署环境状态；构建期跳过，恢复后处理。 |

没有本地 Handler 的远程目标同样延迟，构建期不调用 `ResourceTargetDispatcher`。构建专用 Bootstrap 只保留显式 opt-in 的 Resource contributor，普通业务、租户和其它运行期 contributor 默认排除，恢复后仍按正常 Bootstrap 执行。生成器会删除构建期模块 receipt、Resource 审计和 Bootstrap 运行记录，但保留目标数据与逐 Resource hash；因此空库恢复后仍建立本环境 receipt，便携 Handler 因 hash 相同不再执行。当前 Resource baseline 只支持单 datasource group。

## 10. 同步规则

| 场景 | 行为 |
|------|------|
| 新资源 | 写入 `resource_registry`，调用目标模块 `ResourceHandler.upsert`。 |
| hash 或 version 变化 | `SYNC_ALWAYS` 允许覆盖目标资源；`SYNC_ONCE` 已存在时只更新 registry 元数据。 |
| version 回退 | 拒绝同步，避免旧声明覆盖新资源。 |
| 声明状态为 `DISABLED` | 调用目标模块 `disable`，目标模块负责逻辑禁用。 |
| 声明状态为 `DEPRECATED` | 只更新注册中心声明状态和审计，目标资源继续可读，不调用 `upsert` 或 `disable`。 |
| 声明状态为 `REMOVED` | 调用目标模块 `delete`；目标模块不支持物理删除时降级为 `disable`。 |
| `SYNC_ALWAYS` 声明在完整 FINALIZE 中缺失 | Registry 只用持久化的 `targetId/targetTable` 重建删除输入；目标 Handler 按稳定目标身份执行 `delete`，不要求已经从 classpath 消失的原声明字段；物理删除不支持时由 Handler 降级为 `disable`。 |
| 强制同步 | 后台 `/resource/sync/force` 触发，跳过 hash 未变化限制。 |

同一批 active 声明如果包含跨类型依赖，Resource Registry 仍兼容按目标 `ResourceHandler.dependsOnResourceTypes()`
声明的依赖图排序后再调用各 handler。该依赖能力只为存量兼容保留，不建议新 Resource 使用；新关系应通过固定 `resourceId`、`code`、`bizCode` 或 `resourceType + bizKey` 幂等解析。声明文件顺序、文件扫描顺序、jar 加载顺序和模块执行顺序不作为正确性语义。
如果依赖图存在环，例如 `A -> B -> A`，同步会失败并提示 `Resource type dependency cycle detected`。
执行顺序的完整约束见[模块分层规范](../../../mango-pmo/rules/backend/05-module.md)。

### 10.1 Resource 级增量与运行时修改退避

模块 receipt 是第一层跳过：模块 hash 未变化时不解析模块内部声明。模块发生变化后，Registry 再按每个声明的 canonical hash 与 `resource_registry.source_hash` 比较；正常增量只把新增、内容变化、状态变化的 Resource 交给 Handler，hash 未变化的 Resource 不因依赖变化而重放。后台强制同步是显式例外。

新批处理契约 `upsertBatchWithContext(changedDeclarations, completeBatch, syncContexts)` 将待写声明和完整上下文分开：Handler 的写入集合是 `changedDeclarations`，`completeBatch` 提供稳定关系的只读解析上下文。平台内需要完整上下文的 `AUTH_MENU`、`API_RESOURCE` 已按该契约改为 changed-only 写入。旧 Handler 的 `requiresCompleteBatch()` 默认行为为兼容保留；外部 Handler 迁移到新批处理契约后获得严格 changed-only 行为。

Handler 可以按 Resource 显式启用运行时修改退避：

1. Registry 传入上次 `last_sync_time` 和本次固定同步时间。
2. Handler 锁定自己的目标行，并比较可靠的目标 `updated_at` 与上次 `last_sync_time`。
3. 两者相等时，Handler 使用本次固定时间写目标 `updated_at` 并返回 `APPLIED`；Registry 用同一时间推进 `source_hash` 和 `last_sync_time`。
4. 两者不相等时，Handler 不写目标并返回 `PRESERVED`；Registry 只记同步日志，不推进 `source_hash` 或 `last_sync_time`，后续模块变化仍会重新判断。

该能力不是对所有表猜测更新时间。当前只有 `SYSTEM_CONFIG` 使用单行 `sys_config.updated_at` 启用退避；`AUTH_MENU`、`API_RESOURCE` 只保证未变化 Resource 不写，不声明通用的后台修改保护。一个 Resource 管理多表/多行，或目标表没有可靠 `updated_at` 时，由具体 Handler 提供自己的受管状态判断；未显式实现时沿用既有覆盖语义，不新增 `revision` 字段或通用状态表。

多实例启动时通过 `ILeaseLocker` 抢占 `mango-resource-sync` lease。每次获取使用唯一 token，约在 TTL 三分之一周期续租；旧 session 不能续租或释放后来实例的 lease，失租后会在下一批次或持久化副作用前中止。停服先拒绝新同步并等待在途操作释放，再允许 Spring 销毁 DataSource。

远程同步会携带来源 `appCode`、`serviceCode` 和 `moduleCodes`。缺失声明禁用只在同一来源服务和模块范围内计算，避免多个服务共用 `moduleCode` 时互相误禁用。批量 dispatch 会按 `targetModule` 分桶，不能把不同目标模块的同类资源发给同一个目标服务。

## 11. 模块地址解析

消费方只引入 `mango-resource-starter-remote` 时，会自动装配 `RemoteModuleInfoResolver`（`@Primary` 覆盖 `mango-infra-module` 的本进程清单），`@FeignClient(name = "mango-system")` 因此不需要再手工写地址：

1. 先查本进程模块清单（本服务 classpath 里的 `module.properties` 与 `mango.module.module-service.modules.*`）；
2. 未命中时按 TTL 调 `GET /resource/module-deployments`，带 `X-Internal-Call` 令牌；
3. 中心不可用、超时或未登记时回落第 1 步结果，不抛错——资源服务故障不放大成全局调用失败。

配置项（都有默认值）：

| 配置 | 默认 | 说明 |
|------|------|------|
| `mango.module.remote-resolution.enabled` | `true` | 关闭后只按本进程清单解析。 |
| `mango.module.remote-resolution.ttl` | `60s` | 中心查询结果的缓存时间，含「未登记」结果。 |
| `mango.module.remote-resolution.service-name` | `mango-resource` | 注册中心所在服务；本进程能解析 `mango-resource` 时优先用解析出的地址。 |

模块换宿主（单体 ↔ 平台 app ↔ 能力 app）时只改部署，消费方配置不用动。

## 12. 管理入口

`mango-resource-starter` 提供 `/resource/**` 接口：

| 接口 | 用途 |
|------|------|
| `POST /resource/declarations/register` | 远程服务上报资源声明。 |
| `GET /resource/module-deployments` | 按模块编码返回承载该模块的服务编码，供消费方解析跨进程调用地址；`INTERNAL`，需内部调用令牌。 |
| `GET /resource/registries/page` | 查询注册资源。 |
| `POST /resource/sync/force` | 强制重新同步。 |
| `POST /resource/registries` | 新增托管资源；默认 `syncMode=SYNC_ONCE`，`fields` 使用与声明一致的 JSON 对象。 |
| `PUT /resource/registries/sync-mode` | 显式切换资源 `syncMode`（`SYNC_ALWAYS`/`SYNC_ONCE`），用于接管或交还系统同步；旧值入参兼容并归一。 |
| `DELETE /resource/registries` | 删除注册资源，支持逻辑删除和物理删除。 |
| `GET /resource/sync-logs/page` | 查询同步日志。 |
| `GET /resource/change-logs/page` | 查询变更日志。 |
| `GET /resource/handler-specs` | 查询当前应用已装配的资源处理器字段契约。 |

`GET /resource/module-deployments?moduleCodes=system,information` 返回 `[{"moduleCode":"system","serviceCode":"mango-platform-app"}]`。数据来源是 `resource_module_receipt`（只取 `state='FINALIZED'`，同一模块优先用完成同步的那一行），没有回执时回落到 `resource_registry.service_code`。两侧模块名先去掉 `mango-` 前缀再比较：声明里的 `module-code` 是短名（`information`），`module.properties` 的 `module-name` 带前缀（`mango-information`）。

管理接口通过 `@ApiAccess` 声明权限码，权限包括 `system:resource:registry:list`、`system:resource:registry:add`、`system:resource:registry:edit`、`system:resource:sync:force`、`system:resource:registry:delete`、`system:resource:sync-log:list`、`system:resource:change-log:list` 和 `system:resource:handler:list`。对应菜单、租户授权和页面 component key 由授权资源注册链路消费。

`POST /resource/registries` 的 `fields` 是声明格式的 JSON 字符串，例如：`{"configKey":{"type":"STRING","value":"demo.key"},"configValue":{"type":"STRING","value":"demo"},"configName":{"type":"STRING","value":"Demo"}}`。后台新增后建议保持 `MANUAL` 或 `INIT_ONLY`；删除后 registry 保留 `REMOVED/MANUAL` tombstone。

## 13. 快速开始

1. 在提供注册中心的应用中加入 `mango-resource-starter` 和 `mango-resource-sync-starter`。
2. 在声明来源模块中加入 `mango-resource-api`，并提供 JSON/YAML 声明或 `ResourceProvider`。
3. 在目标模块中实现对应资源类型的 `ResourceHandler`。
4. 启动应用后查看 `/resource/registries/page`、`/resource/sync-logs/page` 和目标模块数据。
5. 声明内容变更后递增 `version`，再重启应用或调用 `/resource/sync/force`。

发布或升级前至少确认：

```text
resource_registry                 有当前模块声明
resource_sync_log                 当前批次 SUCCESS
目标模块表                         有 handler 写入结果
authorization_menu                AUTH_MENU 菜单无孤儿
authorization_api_resource         API_RESOURCE 访问模式正确
```

业务库从 Flyway 菜单初始化升级到 Resource Registry 菜单初始化时，需要备份并使用干净库重建验证。不要用手工 SQL 修复菜单、角色菜单或前端运行配置。

## 14. 已接入资源类型

| 资源类型 | 消费模块 | 字段契约 |
|----------|----------|----------|
| `SYSTEM_DICT` | `mango-system` | 见 `mango-system` README。 |
| `SYSTEM_CONFIG` | `mango-system` | 见 `mango-system` README。 |
| `BUSINESS_DOMAIN` | `mango-domain` | 见 `mango-domain` README。 |
| `AUTH_MENU` | `mango-authorization` | 菜单、按钮权限、菜单运行时配置和默认角色授权注入。 |
| `API_RESOURCE` | `mango-authorization` | 由接口权限 Provider 扫描生成，见 `mango-authorization` README。 |
| `AUTH_ROLE` | `mango-authorization` | 按租户和应用声明角色基线。 |
| `AUTH_ROLE_DATA_SCOPE` | `mango-authorization` | 按角色声明数据权限基线。 |
| `AUTH_SUBJECT_ROLE` | `mango-authorization` | 按 `subjectId`、`subjectCode`、`memberNo` 或 `username` 声明成员角色绑定基线。 |
| `ORG_UNIT` | `mango-org` | 按组织编码声明租户内组织基线。 |
| `ORG_POST` | `mango-org` | 按岗位编码声明租户内岗位基线。 |
| `ORG_MEMBER_BINDING` | `mango-identity` | 声明租户成员和组织、岗位的绑定关系。 |
| `IDENTITY_USER` | `mango-identity` | 声明 demo/bootstrap 用户和租户成员；正式可移植基线使用 `encodedPassword`，demo 或运行时初始化可使用由 handler 加密的 `password`，两者不能同时声明。 |
| `MESSAGE_CHANNEL` | `mango-notice` | 见 `mango-notice` README。 |
| `MESSAGE_TEMPLATE` | `mango-notice` | 见 `mango-notice` README。 |
| `I18N_MESSAGE` | `mango-system` | 见 `mango-system` README。 |
| `WORKFLOW_CATEGORY` | `mango-workflow` | 见 `mango-workflow` README。 |
| `WORKFLOW_TEMPLATE_CATEGORY` | `mango-workflow` | 见 `mango-workflow` README。 |
| `WORKFLOW_NODE_DEFINITION` | `mango-workflow` | 见 `mango-workflow` README。 |
| `WORKFLOW_DEFINITION` | `mango-workflow` | 见 `mango-workflow` README。 |
| `SEQUENCE_RULE` | `mango-numgen` | 见 `mango-numgen` README。 |
| `PRINT_TEMPLATE` | `mango-template` | 见 `mango-template` README。 |
| `JOB_DEFINITION` | `mango-job` | 见 `mango-job` README。 |
| `FILE_STORAGE_CONFIG` | `mango-file` | 见 `mango-file` README。 |
| `FILE_SETTINGS` | `mango-file` | 见 `mango-file` README。 |
| `FILE_ASSET` | `mango-file` | 把 Jar 内 `META-INF/mango/assets/` 二进制发布到文件存储并写入稳定 `fileId`。 |

## 15. 问题排查

| 现象 | 处理方式 |
|------|----------|
| 启动时报资源冲突 | 检查声明文件中的 `id` 和 `resourceType + bizKey` 是否重复。 |
| 启动时报 `Resource bizKey already registered by another id` | 同一 `resourceType + bizKey` 已存在不同 `resourceId` 的历史登记行，按 15.1 处理。 |
| 资源未覆盖目标数据 | 检查注册表中的 `sync_mode` 是否为 `SYNC_ALWAYS`，以及声明 `version` 或内容 hash 是否变化。 |
| 多实例重复同步 | 检查 `mango-infra-kv` 是否提供 `ILeaseLocker`、续租是否成功，以及 `lock-ttl-seconds` 是否覆盖一次批次。 |
| 同一错误持续刷屏或启动已 UP 但资源未完成 | 查看 `resourceStartupHealthIndicator` 的 participant 状态；`PERMANENT_FAILED` 需修正声明 snapshot，`TRANSIENT_WAIT` 查看下次退避重试和底层连接。 |
| 微服务未上报资源 | 检查业务服务是否引入 `mango-resource-starter-remote` 和 `mango-resource-sync-starter`，并确认注册中心接口可访问。 |
| 声明文件未加载 | 检查文件是否位于 `META-INF/mango/resources/`，扩展名是否为 `.json`、`.yml` 或 `.yaml`。 |
| 模块诊断的 Resource 条件不是 PASS | 只有本 JVM 本次同步后的声明 fingerprint、registry sourceHash/status/target 与当前声明全部一致才通过；未拿到锁、旧 PASS 刷新失败或仅有历史 SUCCESS 都返回 UNKNOWN/FAIL。 |

### 15.1 同一 bizKey 已由另一个 resourceId 注册

同步或 `bootstrap apply` 抛出：

```text
Resource bizKey already registered by another id: API_RESOURCE:<bizKey>;
existing={resourceId=<旧ID>, appCode=<旧来源>, serviceCode=<旧服务>, syncMode=SYNC_ALWAYS};
declared={resourceId=<新ID>, appCode=<当前来源>, serviceCode=<当前服务>}
```

含义：`resource_registry` 中同一 `resourceType + bizKey` 已有登记行，但它保存的 `resource_id` 与当前声明不同。
最常见原因是同一资源被两个声明来源声明过：平台制品 `META-INF/mango/resources/` 与业务应用
`mango.authorization.resource-sync.resources`。

处理顺序：

0. 先在恢复点副本上执行一次 `bootstrap apply`。冲突失败是**可恢复状态**：`V3` 已成功、`resource_registry` 数据未被破坏，`mango_bootstrap_control` 停在 `FAILED` 只表示本次候选未完成；清理冲突行后用同一 generation 重跑即可，不需要回滚数据库或重建环境。

1. 只读确认两条数据来源：

```sql
select resource_id, resource_type, biz_key, app_code, service_code, sync_mode, status, target_id, updated_at
from resource_registry
where resource_type = '<类型>' and biz_key = '<bizKey>';
```

2. 在发布恢复点之后、升级之前执行。先备份目标行：

```sql
create table resource_registry_bak_<时间戳> as
select * from resource_registry where resource_type = '<类型>' and biz_key = '<bizKey>';
```

3. 删除冲突的登记行，但不要动目标表。先按 `resource_id` 关联清理同步/变更日志，避免留下悬空引用：

```sql
delete l from resource_sync_log l join resource_registry r on r.id = l.resource_id
 where r.resource_type = '<类型>' and r.biz_key = '<bizKey>';
delete c from resource_change_log c join resource_registry r on r.id = c.resource_id
 where r.resource_type = '<类型>' and r.biz_key = '<bizKey>';
delete from resource_registry where resource_type = '<类型>' and biz_key = '<bizKey>';
```

4. 重新执行 `bootstrap apply`（`--strategy=rolling`），然后 `bootstrap finalize`；当前声明会重新登记一行，Handler 按业务身份重新解析目标。

5. 校验清理是无损的：新登记行的 `target_id` 应与清理前登记行指向同一个目标行（Handler 按业务身份复用既有目标数据，不新建副本）。`API_RESOURCE` 实测：清理前 `target_id=6673508641616300253`，清理后新登记行 `target_id` 仍为 `6673508641616300253`，`authorization_api_resource` 中 `resource_code` 对应的行数和 id 均未变化。

注意：

- `resource_registry` 只保存登记与审计信息。删除登记行不会删除 `target_table` / `target_id` 指向的目标数据，权限、菜单、模板等目标数据保持不变。
- 禁止直接改 `resource_id` 字段来消除冲突：这会破坏登记行与目标数据的关联和变更历史。
- 升级前先确认重复声明已消除，否则下次发布还会重现。同一 `resourceType + bizKey` 只应有一个声明来源。
- 框架不会自动接管 `resource_id` 不同的历史登记行：同一 `resourceType + bizKey` 出现不同 `resourceId` 时固定 fail-closed，只按上述步骤一次性清理，不提供自动改身份或别名能力。该限制是有意保留的：重复声明是唯一能被暴露的信号，自动接管后同类问题将不再可见。

- 一次同步会汇总报告全部登记冲突，而不是遇到第一条就退出：报错首行为 `Mango resource registry found N conflicts`，随后按序号列出每条 `resourceType:bizKey` 的既有 id、来源与声明 id、来源，末行给出本节的修复位置。生产库存在多条身份漂移时，按该清单一次性清理即可，不需要逐条重启试错。

- `FINALIZE` 只扫描 `status <> 'REMOVED'` 的 Registry 行；重复执行不会重复调用 Handler、重复写成功回收日志或刷新已回收目标。资源重新被声明时走 `syncActive`，登记恢复 `ACTIVE` 并由 Handler 重新 upsert。
- 完整 FINALIZE 的目标回收失败会冒泡，不写入新的成功 receipt，下一次以同一稳定身份重试；但历史 Registry 行缺少租户范围时不得猜测租户，目标 Handler 不执行、Registry 行保持原状态并只告警，不能阻断当前 Bootstrap。普通启动同步仍保持失败告警兼容。应用关闭时的中断仍按 `assertOperationCanContinue` 生效。


- `mango.resource.registry.fail-on-conflict=false` **不能**用来绕过本冲突。`V3` 之后 `(resource_type, biz_key)` 已是唯一键：关掉开关只会把冲突降级为 WARN，随后的 upsert 仍会撞唯一键并抛出 `Duplicate entry '<类型>-<bizKey>' for key 'resource_registry.uk_resource_registry_type_biz_key'`，失去可定位的冲突信息。必须先按 15.1 清理。

### 15.2 `V3` 唯一键迁移失败后的恢复

老库存在 `tenant_id IS NULL` 的**物理重复身份**（同一 `resource_id` 或同一 `resourceType + bizKey` 两行）时，`V3__normalize_resource_registry_unique_keys.sql` 会失败：

```text
Migration of schema `<db>` to version "3 - normalize resource registry unique keys" failed!
Message    : Duplicate entry 'SYSTEM_DICT-system.dict.user-sex' for key 'resource_registry.uk_resource_registry_type_biz_key'
```

MySQL 8 的多子句 `ALTER` 是原子的：失败后旧唯一键和索引保持不变，数据不会被改坏。但 Flyway 会在 `flyway_schema_history_resource` 留下 `version=3, success=0`，此时**直接重试**会停在：

```text
FlywayValidateException: Validate failed: Migrations have failed validation
Detected failed migration to version 3 (normalize resource registry unique keys).
Please remove any half-completed changes then run repair to fix the schema history.
```

恢复顺序：

1. 用 14.1 步骤 1 的只读查询确认重复组，并备份重复行：

```sql
select resource_id, count(*) from resource_registry group by resource_id having count(*) > 1;
select resource_type, biz_key, count(*) from resource_registry
 group by resource_type, biz_key having count(*) > 1;
create table resource_registry_bak_dup_<时间戳> as
select * from resource_registry where tenant_id is null;
```

2. 清理重复行（保留哪一行按 `status`、`target_id`、`last_sync_time` 判断，并核对 `target_table` 中目标是否存在）。

3. 删除失败的历史行（等价 `flyway repair`，Mango 不提供独立 repair 命令）：

```sql
delete from flyway_schema_history_resource where version = '3' and success = 0;
```

4. 重新执行 `bootstrap apply`，确认 `flyway_schema_history_resource` 出现 `3 / success=1`、`uk_*` 只为 `(resource_id)` 与 `(resource_type, biz_key)`、`mango_bootstrap_control` 推进到 `FINALIZED`。

## 16. 相关文档

- [Mango 1.0.63 → 1.1.0 升级](../../../mango-docs/guides/operations/mango-1.0.63-to-1.1.0-upgrade.md)
- [Resource Registry 设计方案](../../../mango-docs/designs/mango-resource-registry-design.md)
- [能力说明维护规范](../../../mango-pmo/rules/08-capability-docs.md)

## 17. Issue #690 资源声明迁移

使用 Maven `1.0.30` 或其它 `1.0.3x` 组合的业务模块，升级到 Maven `1.0.31` / PMO `1.3.9` / CLI `1.0.96` 完整 tuple 时，将旧 `resource-manifest.json` 迁移为 `META-INF/mango/resources/<module>-common-*.json|yml|yaml` typed declaration，并按目标 handler 的 `ResourceHandlerSpec` 校验字段。正式内置资源默认 `BOOTSTRAP_REQUIRED`；需要非阻断对账的资源显式使用 `RUNTIME_EVENTUAL`。不要把历史 Flyway seed、demo 数据或用户可修改数据复制为正式 Resource 声明。

升级验证至少检查空库 Resource/菜单、已有库不重建、依赖资源拓扑、manifest fingerprint 和 Runtime readiness。出现 handler 缺失、声明 schema 错误或 generation/fingerprint 不匹配时，保留同步日志和 Bootstrap receipt，确认完整 `1.0.31` tuple 后使用新 generation 重新 plan/apply/verify，修复声明或回滚候选 generation；不要删库、手工改 Bootstrap 审计表或通过手工 SQL 绕过同步。

## 18. 升级与兼容

- `1.1.2`：新增 V5 迁移，将历史 `AUTO`、`INIT_ONLY`、`MANUAL`、`LOCKED` 归一为 `SYNC_ALWAYS` 或 `SYNC_ONCE`。迁移只改 Registry 元数据，不改目标资源、ownership、版本、Hash、状态或 target ID；升级后确认旧值为 0，回滚到不识别新值的旧版本前必须恢复升级前数据库快照。
- `1.1.5`：Authorization、Calendar 等租户型 Handler 显式声明 `executionTenantField()=tenantId`。Registry 中 `tenant_id` 为空的历史行在同步和 `FINALIZE` 清理时只告警跳过：不猜测租户、不调用 Handler、不修改行；真实租户行与其它清理异常仍保持 fail-closed。

### 17.1 历史无租户 Registry 行回归验证

默认 `ResourceRegistrySyncServiceIntegrationTest` 在 H2(MODE=MySQL) 上执行。需要真实 MySQL 回归时，使用独立数据库（库名必须以 `_resource_it` 结尾，测试会在建表前校验，防止误用业务库）：

```bash
mysql -h127.0.0.1 -uroot -e "drop database if exists mango_dev_resource_it; create database mango_dev_resource_it character set utf8mb4"
MANGO_REGISTRY_IT_DB_URL='jdbc:mysql://127.0.0.1:3306/mango_dev_resource_it?useSSL=false&allowPublicKeyRetrieval=true' \
MANGO_REGISTRY_IT_DB_USERNAME=root \
MANGO_REGISTRY_IT_DB_PASSWORD= \
MANGO_REGISTRY_IT_DB_DRIVER=com.mysql.cj.jdbc.Driver \
mvn -pl mango-platform/mango-resource/mango-resource-core test \
  -Dtest='ResourceRegistrySyncServiceIntegrationTest#finalizeSkipsLegacyNullTenantAuthSubjectRoleRowWithoutCallingHandler+finalizeSkipsLegacyNullTenantIdentityUserRowWithoutCallingHandler+finalizeSkipsLegacyNullTenantResourceWithoutBlockingBootstrap'
```

这两条用例分别以 `AUTH_SUBJECT_ROLE` 和 `IDENTITY_USER` 声明 `tenantId` 必填的 Handler，断言历史无租户行保持 `ACTIVE`、`tenant_id` 仍为 `NULL`、模块 receipt 进入 `FINALIZED` 且 Handler 的 `disable` 未被调用。

## 19. 声明模块过滤（`mango.resource.sync.modules`）

业务应用往往把平台模块的 starter 一起打包（例如保函/风控应用直接依赖 `mango-admin-starter` 时代），启动时会把所有这些模块的声明都登记一遍，导致 `resource_module_receipt` 里出现"业务应用声称自己提供 `mango-authorization`"，网关据此把模块解析到错误的进程。

`mango.resource.sync.modules` 用来声明"本应用真正提供的模块"，支持 `prefix*` 通配：

```yaml
mango:
  resource:
    sync:
      modules: "baohan-riskcontrol,riskcontrol*"
```

`ResourceBootstrapStepContributor` 在"声明清单"与"收执登记"两处同时过滤，被跳过的模块会打日志
`Skipping packaged resource manifest of module served by another application`。

- 留空 = 按拓扑推导：`mango.microservice.modules` 中指向本应用（`spring.application.name`）的模块即为本应用提供的模块；拓扑未配置时保持原行为（登记全部打包进来的模块）。
- 推导结果同时包含模块名与短模块码（`mango-file` → `mango-file` 与 `file`）：资源清单里的 `moduleCode` 取自迁移目录短名（`db/migration/file`），只认模块名会让这类应用跳过自己随包的声明，等于没有访问模式登记。
- 只对"收集器"路径生效；走 `mode: ALL` 的聚合登记仍会登记全部模块，此时模块归属最终由网关侧 `mango.microservice.modules` 决定。
- 同一模块被多个应用登记为已安装时，`ResourceModuleReceiptRepository` 会在写入前打 WARN 并点名冲突应用：模块地址解析只取一条收执，多份归属会让网关把平台接口解析到业务应用（登录 503 的常见原因）。
- 过滤掉本应用内模块仍然依赖的模块时启动直接失败：`Mango resource sync mismatch: Packaged module guarantee depends on [file, system] which this application does not serve (mango.resource.sync.modules=[guarantee*]) and no configured application owns`。这类模块的 `file_storage_config` 等初始化与依赖排序发生在它的提供方进程里，今天是启动成功、几秒后报 `FILE_ASSET storage config is unavailable` 或 `Resource 模块依赖缺失: file -> system`。两个出口：在 `mango.microservice.modules` 里声明提供方（如 `mango-file: mango-file-app`），或确认依赖已手工初始化后设 `mango.resource.sync.allow-missing-dependencies=true`；未声明任何拓扑时只有 WARN。

### 模块名比对

资源收执里存的是短码（`file`），模块清单里是带前缀的全名（`mango-file`）。
`RemoteModuleInfoResolver` 与 `ResourceSyncAutoConfiguration` 的比对统一走
`io.mango.infra.module.api.ModuleCodes.normalize`，不再各自实现前缀裁剪。
