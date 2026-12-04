# 标准交付记录

> Issue [#1531](https://github.com/HardyDou/mango/issues/1531)：模块可以使用自己的数据库；本条覆盖「信息采集独立部署」这一面。

## 1. 元数据

- 任务 ID：#1531
- 交付模式：STANDARD
- 需求影响：L2 - 部署形态新增一种（信息采集独立进程），默认单体部署不变
- 方案风险：L2 - 新增独立应用与跨进程字典客户端；网关路由与 Feign 装配有改动
- 最终风险：L2
- 工作区决策：CREATE（分支 `feat/1531-information-standalone-app`，worktree `/data/work/mango/mango-information-app`）

## 2. 目标与范围

- 目标：信息采集可以独立进程部署，网关按 `/information/**` 分流；独立进程仍能读到字典。
- 成功条件：三进程（单体 8081 / 信息采集 8084 / 网关 8080）联调通过——匿名 `/information/open/**` 200、登录后 `/information/**` 200、单体侧 `/information/**` 404。
- 处理范围：`mango-app/microservice/mango-information-app`、`mango-system-starter-remote`、网关路由与 WebFlux 装配、单体 `-Dwithout-information` 开关、运维指南。
- 不处理范围：前端微应用（另一个分支 `feat/1531-information-micro-frontend`）；Nacos 注册中心联调；`mango-ops` 部署编排。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 运维，单体构建 | `-Dwithout-information` | 单体不再提供 `/information/**` | 未加参数时行为不变（默认仍内置） | 单体 `/information/**` 返回 404，其它接口正常 |
| R2 | 运维，独立服务 | 启动 `mango-information-app` | 8084 就绪，`/information/**` 可用 | 数据源缺失时启动失败并指明库名 | `actuator/health` 200 |
| R3 | 网关 | 请求 `/information/**` | 转发到 8084 | 目标不可达时 503 | 有令牌 200、无令牌 401 |
| R4 | 网关 | 请求 `/information/open/**` | 匿名放行到 8084 | — | 无令牌 200 |
| R5 | 独立服务的提交 | 字典字段校验 | 经 `RemoteDictApi` 取字典 | 取不到时判校验失败并 WARN，不写错值 | 单测/联调覆盖 |
| R6 | 运维 | 覆盖实例地址 | `MANGO_PLATFORM_APP_URI` 等环境变量生效 | 变量缺失时用 localhost 默认值 | 三进程端口变更后路由仍正确 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1 | 单体保留 `with-information` profile 为默认，独立部署用 `-Dwithout-information` 排除；不改变默认包组成 | `mango/mango-admin-starter/pom.xml` | 回退提交 |
| D2 | R5 | 新增 `mango-system-starter-remote`，只暴露 `RemoteDictApi`（`getOptions`、`getOptionsBatch`），写方法不提供；与本地 `mango-system-starter` 互斥 | `mango/mango-platform/mango-system/mango-system-starter-remote` | 回退提交 |
| D3 | R3、R4 | 网关按业务前缀维护路由表，`/information/**` 与 `/information/open/**` 指向 8084；实例地址用环境变量覆盖 | `mango-app/microservice/mango-gateway-app/src/main/resources/application.yml` | 回退提交 |
| D4 | R3 | WebFlux 下 Feign 需要 `HttpMessageConverters` 与 `RestClient.Builder`，网关补装配 | `GatewayFeignSupportConfiguration` | 回退提交 |
| D5 | R3 | 决策查询走 Feign 时令牌来自 `MangoContextHolder`，WebFlux 没有 servlet 过滤器写入，`AuthGlobalFilter` 必须在调用线程补上并在 finally 清理 | `AuthGlobalFilter` | 回退提交 |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| I1 | D1 | 1 | `mango/mango-admin-starter/pom.xml` | `-Dwithout-information` 可排除信息采集，默认不变 |
| I2 | D2 | 2 | `mango/mango-platform/mango-system/mango-system-starter-remote/`、`mango/mango-bom/pom.xml` | 远程字典客户端可被独立应用依赖 |
| I3 | D3、D4、D5 | 3 | `mango/mango-app/microservice/mango-gateway-app`、`mango/mango-platform/mango-access/mango-access-gateway-starter` | 路由与装配可跑通三进程联调 |
| I4 | R1–R6 | 4 | `mango-docs/guides/operations/information-standalone-deployment.md`、`mango/mango-platform/mango-system/README.md` §8.1 | 使用说明与模块 README 同步 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 命令或步骤 | 结果 | 证据 |
|---|---|---|---|---|
| 全部 | 模块构建 | `mvn -o -q -pl mango-platform/mango-system/mango-system-starter-remote,mango-app/microservice/mango-information-app,mango-app/microservice/mango-gateway-app,mango-platform/mango-access/mango-access-gateway-starter -am -DskipTests install` | PASS | 本地 Maven 输出 |
| R3、R5 | 网关单测 | `mvn -o -pl mango-platform/mango-system/mango-system-starter-remote,mango-platform/mango-access/mango-access-gateway-starter test` | PASS（9 tests） | `AccessGatewayFlowTest` 4、`AuthGlobalFilterTest` 5 |
| 文档 | 能力文档门禁 | `node mango-pmo/tools/check-capability-docs.mjs --base origin/main --head HEAD` | PASS（18 files） | 本地输出 |
| R1–R4、R6 | 三进程联调 | 单体 8081 + `mango-information-app` 8084 + 网关 8080，真实 MySQL | PASS（人工验证，未进 CI） | 见 PR Validation 的 Unverified 项 |

## 7. 例外与剩余风险

- 三进程联调未自动化：CI 只覆盖模块构建与网关单测，进程级验证靠本地手工步骤。
- Nacos profile 未验证；当前默认用 `spring.cloud.discovery.client.simple` 静态地址。
- 网关路由表是前缀枚举，新增模块必须同步；`check-gateway-routes.mjs` 基线在另一分支，尚未合入。
- 前端微应用（`mango-admin-information-app`）不在本 PR 内，独立部署后信息采集页面仍需从单体入口访问。
