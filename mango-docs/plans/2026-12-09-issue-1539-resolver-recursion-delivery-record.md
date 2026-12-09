# 标准交付记录

> Issue [#1539](https://github.com/HardyDou/mango/issues/1539) 的回归修复：注册中心模块部署查询不能再用模块解析器定位中心地址，否则启动即递归崩溃。

## 1. 元数据

- 任务 ID：#1539（回归修复）
- 交付模式：STANDARD
- 需求影响：L2 - 修正跨进程模块地址解析链路，所有引入 `mango-resource-starter-remote` 的服务启动路径都受影响
- 方案风险：L2 - 改动 `ModuleDeploymentHttpClient` 构造签名与自动配置装配参数，行为变化仅限「中心地址来源」
- 最终风险：L2
- 工作区决策：CREATE（分支 `fix/1539-resolver-recursion`，worktree `/data/work/mango/mango-1539-resolver-recursion`）

## 2. 目标与范围

- 目标：消除 `RemoteModuleInfoResolver → ModuleDeploymentHttpClient → ModuleTargetResolver → RemoteModuleInfoResolver` 的递归，让引入该 starter 的应用能正常启动。
- 成功条件：信息采集应用启动不再出现 `StackOverflowError`；解析未登记模块时中心查询只发生一次；中心地址由 `mango.module.remote-resolution.service-name`（默认 `mango-resource`）加服务发现决定。
- 处理范围：`mango/mango-platform/mango-resource/mango-resource-starter-remote`（客户端、自动配置、单测）。
- 不处理范围：三进程拓扑端到端验证（随 #1540 一起做）；`RemoteResourceTargetDispatcher` 的业务转发路径（仍走 `ModuleTargetResolver`，不参与本次递归）。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 应用启动（引入该 starter） | 类路径存在 `ModuleInfoRegistry` | 启动成功，无 `StackOverflowError` | 启动失败并打 ERROR 日志 | `dev start microservice` 下信息采集就绪 |
| R2 | 模块解析 | 解析未登记模块 | 中心查询恰好一次，地址为配置的服务名 | 中心不可用回落本进程结果 | 单测断言请求 URI |
| R3 | 内部调用 | 配置了 `mango.web.inner.token` | 中心查询带 `X-Internal-Call` | 未配置则不带该头（服务端 403） | 单测断言请求头 |
| R4 | 服务发现 | 配置了 `LoadBalancerClient` | 按实例 URI 访问中心 | 无实例时退回服务名 URI | 单测 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1、R2 | 中心地址只取配置服务名，去掉 `ModuleTargetResolver` 依赖，结构性断开递归 | `ModuleDeploymentHttpClient`、`ResourceRemoteAutoConfiguration` | 回退提交 |
| D2 | R3 | 令牌传递保持不变，仍由 `mango.web.inner.token` 注入 `X-Internal-Call` | 同上 | 同上 |
| D3 | R4 | 保留 `LoadBalancerClient` 可选注入，实例解析逻辑不变 | 同上 | 同上 |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| I1 | D1 | 1 | `.../remote/ModuleDeploymentHttpClient.java` | 构造不再接收 `ModuleTargetResolver`，`centerUri()` 只读服务名 |
| I2 | D1 | 2 | `.../remote/ResourceRemoteAutoConfiguration.java` | bean 方法去掉该参数，装配可启动 |
| I3 | R2、R3、R4 | 3 | `.../remote/ModuleDeploymentHttpClientTest.java` | 2 个用例断言 URI、方法与令牌头 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 结果 |
|---|---|---|
| R1 | `node mango-ui/packages/mango-cli/src/index.mjs dev start microservice` | 未在本分支跑完三进程（随 #1540 复验）；递归路径已在单测与结构上消除 |
| R2 | `mvn -o -pl mango-platform/mango-resource/mango-resource-starter-remote test` | PASS（`findDeployments_usesConfiguredServiceNameAndInternalToken`） |
| R3 | 同上 | PASS（断言 `X-Internal-Call`） |
| R4 | 同上 | PASS（`findDeployments_serviceNameUri_resolvesInstanceThroughLoadBalancer`） |

## 7. 例外与剩余风险

- 三进程端到端启动验证顺延到 #1540（网关本地启动）同批完成。
- 若部署时改了注册中心服务名且未配 `mango.module.remote-resolution.service-name`，中心查询失败并回落本进程清单，仅有 WARN 日志。
