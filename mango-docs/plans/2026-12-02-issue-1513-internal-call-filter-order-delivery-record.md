# 标准交付记录

> Issue [#1513](https://github.com/HardyDou/mango/issues/1513)：`InternalCallFilter` 因自动配置顺序缺失而不装配，`/internal/**` 只剩登录校验。

## 1. 元数据

- 任务 ID：#1513
- 交付模式：STANDARD
- 需求影响：L2 - 内部调用过滤器缺失时，`/internal/**` 仅受登录约束，没有签名与防重放保护
- 方案风险：L2 - 调整自动配置装配顺序，影响启动期 bean 创建次序
- 最终风险：L2
- 工作区决策：CREATE（分支 `fix/1513-internal-call-filter-order`，worktree `/data/work/mango/mango-1513-internal-call-filter`）

## 2. 目标与范围

- 目标：让 `WebAutoConfiguration` 的 `@ConditionalOnBean(IKvStore.class)` 在求值时 KV bean 一定已存在，从而始终创建 `InternalCallFilter`。
- 成功条件：`IKvStore` 存在时 `InternalCallFilter` bean 必存在；过滤器行为与既有实现完全一致。
- 处理范围：`WebAutoConfiguration` 的自动配置顺序声明；`WebAutoConfigurationTest` 增加顺序契约与 bean 创建用例。
- 不处理范围：不改 `InternalCallFilter` 的校验逻辑；不改 KV 存储实现；不为消费方补 `mango-infra-kv-starter` 依赖（属消费方工程问题）。

## 3. 可观察系统要求

| ID | 参与者或入口 | 输入或前置条件 | 预期行为 | 失败语义 | 验收标准 |
|---|---|---|---|---|---|
| R1 | 应用启动 | classpath 含 `mango-infra-kv-starter` 且 KV 已启用 | `WebAutoConfiguration` 在 `KvStoreAutoConfiguration` 之后装配 | 无 | 顺序契约用例通过 |
| R2 | 应用启动 | 同上 | 容器中存在 `InternalCallFilter` bean | 无 | bean 存在性用例通过 |
| R3 | `/internal/**` 请求 | 过滤器已装配，请求不带签名头 | 返回 403，不放行 | 拒绝 | 既有 `InternalCallFilterTest` 用例通过 |
| R4 | 应用启动 | 无 `IKvStore` bean | 不创建过滤器，行为与今天一致 | 无 | 既有非 Web 用例通过 |

## 4. 技术决定

| ID | 对应要求 | 接口/数据/权限/兼容性决定 | 影响路径 | 回滚方式 |
|---|---|---|---|---|
| D1 | R1 | 用 `@AutoConfiguration(afterName = "io.mango.infra.kv.starter.KvStoreAutoConfiguration")` 而非硬依赖类，避免 web-starter 增加 kv-starter 编译依赖 | `WebAutoConfiguration` | 回退该提交 |
| D2 | R1 | 保留 `before = JacksonAutoConfiguration`，两者可同时声明 | `WebAutoConfiguration` | 回退该提交 |
| D3 | R2 | 不改成延迟注册过滤器：启动早期请求也必须被拦截 | 无 | 无需回滚 |
| D4 | R2 | 不新增开关：缺过滤器是缺陷，不是可选行为 | 无 | 无需回滚 |

## 5. 实施清单

| ID | 对应决定 | 顺序 | 改动路径 | 完成条件 |
|---|---|---|---|---|
| I1 | D1、D2 | 1 | `mango/mango-infra/mango-infra-web/mango-infra-web-starter/src/main/java/io/mango/infra/web/starter/WebAutoConfiguration.java` | 增加 `afterName` |
| I2 | R1-R4 | 2 | `mango/mango-infra/mango-infra-web/mango-infra-web-starter/src/test/java/io/mango/infra/web/starter/WebAutoConfigurationTest.java` | 顺序契约用例 + KV 存在即创建过滤器用例 |
| I3 | 全部 | 3 | 本交付记录 | 检查器通过 |

## 6. 验收映射与结果

| 要求 ID | 验证方式 | 命令或步骤 | 结果 | 证据 |
|---|---|---|---|---|
| R1 | 顺序契约用例 | `mvn -B -o -pl mango-infra/mango-infra-web/mango-infra-web-starter test -Dtest=WebAutoConfigurationTest` | 通过；移除 `afterName` 后该用例失败 | 负向对照已执行 |
| R2 | bean 存在性用例 | 同上（`WebApplicationContextRunner`） | 通过 | 6 个用例全绿 |
| R3 | 既有过滤器用例 | `InternalCallFilterTest` | 10 例全绿 | 未改动 |
| R4 | 非 Web 上下文用例 | `nonWebBootstrapContext_doesNotCreateServletWebConfiguration` | 通过 | 同上 |

## 7. 例外与剩余风险

- 未在生产实例验证 bean 清单（消费方 actuator 401）；建议升级后执行一次 `curl -s /actuator/beans | grep internalCallFilter`。
- `mango-baohan-risk` 未显式依赖 `mango-infra-kv-starter`（仅传递引入），若其 KV 未装配，过滤器仍不会创建——那是依赖缺失，不是顺序问题。
