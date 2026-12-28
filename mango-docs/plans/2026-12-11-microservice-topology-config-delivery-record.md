# 标准交付记录

## 1. 元数据

- 任务 ID：microservice-topology（`feat/microservice-topology`，对应 issue #1137 讨论：微服务编排配置分散、包进单体的平台模块被登记为业务应用提供）
- 交付模式：STANDARD
- 需求影响：L2 - 新增一段拓扑配置并改变"模块归属"的解析来源，影响所有微服务形态部署
- 方案风险：L2 - 涉及多个进程间的服务发现、模块映射、网关路由与内部令牌，配置错误会表现为 404/401/503
- 最终风险：L2
- 工作区决策：CREATE

## 2. 目标与范围

- 目标：把微服务形态的接线（服务发现地址、模块到服务的映射、网关业务路由、内部调用令牌）收敛成一段 `mango.microservice` 配置，由框架展开成低层键；同时补齐网关 + 平台应用的部署清单，使"打包进业务应用的平台模块"不再被登记为该应用的提供方。
- 成功条件：同一份配置在网关进程上能同时生成服务发现、模块归属与业务路由；业务应用声明 `mango.resource.sync.modules` 后不再登记他人模块；平台应用补齐 home/calendar/link/grid-layout/integration/ai 六个 starter 后健康探针与安全链正常。
- 处理范围：`mango-infra-module-starter`（拓扑配置展开）、`mango-resource-sync-starter`（声明模块过滤）、`mango-platform-app`（依赖与安全配置）、`mango-gateway-app`（示例配置）、`mango-admin-shell`（微应用加载占位）、`deploy/`（部署清单与镜像）。
- 不处理范围：不新增数据源、不改任何模块的声明内容、不调整网关默认路由代码、不引入新的鉴权模型。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 网关进程 | `mango.microservice.services/modules/routes/token` 已配置 | 启动后服务发现地址、`mango.module.module-service.modules.*`、`mango.gateway.routes[i].*`、`mango.web.inner.token` 同时生效 | 配置缺失时不生成任何低层键，启动不报错 | 单测断言四项展开结果；显式低层键优先 |
| R2 | 业务应用 | `mango.resource.sync.modules: prefix*` | 由其他应用提供的模块不再登记到本应用的 `resource_module_receipt` | 未配置时保持原样（登记全部） | 声明过滤单测 + 日志 `Skipping packaged resource manifest of module served by another application` |
| R3 | 网关调用方 | 携带 `X-Internal-Call` 令牌 | 令牌一致时放通内部端点，缺失或不一致返回 403 | 令牌未配置时拒绝并记录错误 | 实测 `/api/auth/login` 200、业务前缀未授权 401 |
| R4 | 平台应用 | 声明了 22 个 flyway 模块 | 依赖齐备、单一安全链、`/actuator/health` 200 | 依赖缺失时 Flyway `Validate failed`；两条 any-request 链时 `UnreachableFilterChainException` | 健康探针 200、模块接口 200 |
| R5 | 壳页面 | 微应用首次挂载 | 挂载完成前显示占位文案，完成后占位被移除 | 挂载失败时占位保留，页面不空白 | 页面实测 0 告警 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1 | 新增 `EnvironmentPostProcessor` 展开 `mango.microservice`，用 `addLast` 且显式低层键优先（`environment.containsProperty` 命中即跳过） | 所有引用这些低层键的 starter（module/feign/gateway/web） | 删除 `spring.factories` 条目，恢复逐进程手写低层键 |
| D2 | R1 | `routes` 必须是 `List<Route>`，不能用 `Map`：Map 键会被 Binder 归一化（`/baohan/riskcontrol/**` → `baohanriskcontrol`） | 网关路由展开 | 无数据影响 |
| D3 | R2 | `ResourceBootstrapStepContributor` 新增 `servedModules`（支持 `prefix*`），在"声明清单"与"收执登记"两处同时过滤 | 资源收执表（`resource_module_receipt`） | 删除 `mango.resource.sync.modules` 配置即回到原行为 |
| D4 | R3 | 内部调用只用单一 `X-Internal-Call` 令牌（`mango.web.inner.token`，逗号分隔可轮换，常量时间比较），不引入签名/时间戳/nonce | 所有跨进程内部调用 | 恢复旧的头与配置键（1.17.0 之前） |
| D5 | R4 | `mango-platform-app` 补 6 个 starter；`mango.security.default-chain-enabled: false` 写进已有 `security:` 块（另起重复键会被 YAML 覆盖）；`permit-paths`/`ip-whitelist` 放行 `/actuator/health` | 平台应用启动、健康探针、模块接口可见性 | 还原 pom 与 yml |
| D6 | R5 | `runtimeHost.mountMicroMenu` 挂载前写入 `data-mango-runtime-loading` 占位，挂载成功后移除 | 壳页面首屏 | 还原 `runtimeHost.ts` |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| I1 | D1,D2 | 1 | `mango/mango-infra/mango-infra-module/mango-infra-module-starter/src/main/java/io/mango/infra/module/starter/topology/MicroserviceTopologyEnvironmentPostProcessor.java` + `src/main/resources/META-INF/spring.factories` | 单测 3 例通过 |
| I2 | D3 | 2 | `mango/mango-platform/mango-resource/mango-resource-sync-starter/src/main/java/io/mango/resource/sync/starter/ResourceBootstrapStepContributor.java`、`ResourceSyncAutoConfiguration.java` | 模块编译通过，日志可观测 |
| I3 | D5 | 3 | `mango/mango-app/microservice/mango-platform-app/pom.xml`、`src/main/resources/application.yml` | 启动 health 200 |
| I4 | D1 | 4 | `mango/mango-app/microservice/mango-gateway-app/src/main/resources/application.yml`、`mango.dev.json` | 拓扑配置在网关进程生效 |
| I5 | D6 | 5 | `mango/mango-ui/packages/admin-shell/src/runtime/runtimeHost.ts` | 页面实测无空白 |
| I6 | D1 | 6 | `deploy/application-registry.json`、`deploy/docker-compose.yml`、`deploy/docker/mango-microservice.Dockerfile`、`deploy/maven/settings.xml` | `docker compose config` 通过 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 命令或步骤 | 结果 | 证据 |
|---|---|---|---|---|
| R1 | 单元测试 | `cd mango && mvn -o -q -pl mango-infra/mango-infra-module/mango-infra-module-starter test` | PASS（3 例，含显式覆盖与空配置） | 本机命令输出 exit 0 |
| R2 | 代码审阅 + 日志 | 审阅 `servedByThisApplication` 与两处调用点；启动业务应用观察 `Skipping packaged resource manifest` | PASS（过滤发生在声明清单与收执登记两处） | 提交 `84e42d723` 差异 |
| R3 | 端到端 | `POST /api/auth/login` 经网关；未授权访问业务前缀 | PASS（登录 200；业务前缀 401 而非 403/503） | 本地微服务栈（18080/18081/18084）实测 |
| R4 | 端到端 | `GET /actuator/health`、`GET /api/system/dict/type/list`（带令牌） | PASS（均 200） | 本地微服务栈实测 |
| R5 | 浏览器 | Playwright 打开壳内业务页面，统计告警/4xx | PASS（alerts=0、pageerror=0、4xx=0） | 本地壳（30001）+ 微应用（5400/5401） |
| R1 | 部署清单 | `docker compose -f deploy/docker-compose.yml config` | PASS | 本机命令输出 |

## 7. 例外与剩余风险

- 未在 CI 侧验证：本次未新增镜像构建流水线，`deploy/docker/mango-microservice.Dockerfile` 未在 Docker daemon 上真实构建（本机无 daemon）。
- `mango.resource.sync.modules` 只对"收集器"路径生效；走 `ResourceDeclarationAggregator` 的实现（如只声明 `mode: ALL` 的应用）仍会登记全部模块，归属最终由网关侧 `mango.microservice.modules` 决定。
- 模块归属仍是"配置声明"，尚未由收执表推导；错误配置表现为"网关把模块解析到错误进程"，需要 `mango modules` 诊断端点复核。
- 占位文案为静态中文，未接入多语言资源；如需 i18n 由壳主题包提供。
