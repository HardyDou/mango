# 标准交付记录

> Issue [#1539](https://github.com/HardyDou/mango/issues/1539) 相关的第一步：网关闭前置。业务模块接入微服务时不需要复制平台前缀、不再因为漏配一个前缀而 404。

## 1. 元数据

- 任务 ID：#1539（网关闭前置子项）
- 交付模式：STANDARD
- 需求影响：L2 - 网关路由的配置面从「YAML 里枚举全部前缀」变成「代码内置默认 + 业务追加」，默认行为不变
- 方案风险：L2 - 路由装配路径改写，路由漏挂会导致全站 404
- 最终风险：L2
- 工作区决策：CREATE（分支 `feat/gateway-route-config`，worktree `/data/work/mango/mango-gateway-routes`）

## 2. 目标与范围

- 目标：平台默认路由由代码提供；业务只声明自己新增的前缀，同 `id` 覆盖、`enabled: false` 关闭、其余按顺序追加。
- 成功条件：默认路由与改造前完全等价（`/information/**` → 8084、平台 25 个前缀 → 8081、`/captcha/**` 与 `/information/open/**` 为 PUBLIC）；业务追加的路由生效；覆盖默认路由后行为立即变化。
- 处理范围：`mango-app/microservice/mango-gateway-app`（路由属性、默认值、装配、单测）、`mango/mango-app/README.md` §6.3、`mango-docs/guides/operations/information-standalone-deployment.md` §3.2。
- 不处理范围：从注册中心/中心服务推导路由（#1539 本体）；网关镜像发布链路；`mango.dev.json` 的网关本地启动（#1540）。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 业务开发者，网关启动 | 不配置 `mango.gateway.routes` | 平台默认 5 条路由全部生效，行为与改造前一致 | — | `/information/**` 与 `/system/**` 均 200 |
| R2 | 业务开发者 | 声明新 `id` 的路由 | 追加到默认路由之后并生效 | 缺 `id`/`uri`/`paths` 时启动失败 | 单测 + 本地联调 |
| R3 | 业务开发者 | 声明与默认同 `id` 的路由 | 覆盖默认路由的 uri 与 paths | — | 覆盖后 `/system/**` 立即指向新目标 |
| R4 | 业务开发者 | 声明 `enabled: false` | 该默认路由被移除 | 请求该前缀时网关返回 404 | 单测 |
| R5 | 业务开发者 | `include-defaults: false` | 只保留业务声明的路由 | — | 单测 |
| R6 | 运维 | 地址占位符 `${MANGO_*_APP_URI:...}` | 启动时解析环境变量，缺省用 localhost | — | 单测 + 本地联调 |
| R7 | API 资源同步 | 路由 metadata `apiAccessMode: PUBLIC` | 仍登记为免登录接口（`/captcha/**`、`/information/open/**`） | — | 单测断言 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1、R2 | 默认路由移到 `MangoGatewayRouteDefaults`（代码常量），`application.yml` 不再枚举前缀；`MangoGatewayRouteProperties` 只描述业务增量 | `mango/mango-app/microservice/mango-gateway-app/src/main/java/io/mango/app/microservice/gateway/route/` | 回退提交，恢复 YAML 枚举 |
| D2 | R2、R3、R4、R5 | 合并规则集中在 `MangoGatewayRoutes.resolve`，纯函数、可单测，不依赖 reactive 上下文 | 同上 | 同上 |
| D3 | R1 | 路由以 `RouteLocator` bean 暴露，由 Spring Cloud Gateway 的 `cachedCompositeRouteLocator(List<RouteLocator>)` 合并，不改动 `spring.cloud.gateway.routes` 语义 | `MangoGatewayRouteConfiguration` | 回退提交 |
| D4 | R6 | 默认地址保留 `${...:default}` 占位符，由 `Environment.resolvePlaceholders` 解析，与改造前的占位符行为一致 | `MangoGatewayRouteDefaults` | 同上 |
| D5 | R7 | `accessMode` 归一化为大写并写入路由 metadata `apiAccessMode`，沿用 `GatewayRouteResourceDiscoverer` 的既有契约 | `MangoGatewayRouteConfiguration` | 同上 |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| I1 | D1、D4 | 1 | `.../route/MangoGatewayRouteDefaults.java`、`.../route/MangoGatewayRouteProperties.java` | 5 条默认路由与 25 个平台前缀完整保留 |
| I2 | D2 | 2 | `.../route/MangoGatewayRoutes.java` | 覆盖/关闭/追加/缺字段四条规则各有单测 |
| I3 | D3、D5 | 3 | `.../route/MangoGatewayRouteConfiguration.java`、`application.yml` | 网关启动后路由生效，YAML 不再枚举前缀 |
| I4 | R1–R7 | 4 | `.../route/MangoGatewayRoutesTest.java` | 7 个用例通过 |
| I5 | R1–R7 | 5 | `mango/mango-app/README.md` §6.3、`mango-docs/guides/operations/information-standalone-deployment.md` §3.2 | 业务接入说明与验证方式可照做 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 命令或步骤 | 结果 | 证据 |
|---|---|---|---|---|
| R1–R7 | 单元测试 | `mvn -o -pl mango-app/microservice/mango-gateway-app test -Dcheckstyle.skip=true -Dpmd.skip=true` | PASS（7 tests） | `MangoGatewayRoutesTest` |
| R2–R5 | 单测覆盖 | 同上 | PASS | `appendsBusinessRouteInDeclarationOrder`、`overridesDefaultRouteWithSameId`、`disablesDefaultRoute`、`canDropPlatformDefaultsEntirely` |
| R6 | 单测覆盖 | 同上 | PASS | `resolvesAddressPlaceholders` |
| 代码规范 | Checkstyle / PMD | `mvn -o -pl mango-app/microservice/mango-gateway-app checkstyle:check pmd:check -Dcheckstyle.config.location=$PWD/../mango-tools/mango-maven-plugin/src/main/resources/rulesets/java/checkstyle.xml` | PASS（0 violations / 0 violations） | 本地输出 |
| R1、R3 | 三进程联调 | 单体 8081 + 信息采集 8084 + 网关 8080（`runtime` 模式，真实 MySQL `mango_dev_e2e_*`） | PASS | 默认配置：`/system/**` 200、`/information/**` 200；把 `mango-platform-app` 覆盖到 8084 后 `/system/**` 变 404、`/information/**` 仍 200；去掉覆盖后两者恢复 200 |

## 7. 例外与剩余风险

- 路由仍未从中心/注册中心推导，业务前缀写在配置里；`#1539` 本体（模块→应用地址的自动解析）未做。
- 构件镜像发布链路未接：`mango-gateway-app` 只有 spring-boot-maven-plugin，业务方拿不到带版本的官方网关镜像。
- `mango dev` 仍不能起网关（`#1540`），本地微服务拓扑需要手工 `java -jar … runtime`。
- 三进程联调未进 CI，属于本地人工验证。
