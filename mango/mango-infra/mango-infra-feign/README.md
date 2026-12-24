# Mango Infra Feign

## 1. 概览
`mango-infra-feign` 提供 Mango 微服务间 OpenFeign 基础设施，负责 Feign 重试器、日志级别、Mango 上下文请求头透传、Authorization token 捕获与透传、内部调用 HMAC 签名和模块目标补充。

## 2. 功能清单

| 能力 | 常用入口 |
|------|----------|
| 微服务模块通过 @FeignClient 调用其他 Mango 服务 | Maven 依赖 / starter / Java API |
| 调用链需要透传 request id、trace id、tenant id、user id 等 Mango 上下文 | Maven 依赖 / starter / Java API |
| 下游内部接口使用 @Inner 保护，需要调用方自动加内部调用签名头 | Maven 依赖 / starter / Java API |
| 入口请求的 Authorization token 需要传到下游服务 | Maven 依赖 / starter / Java API |


## 3. 能力边界
- 不定义业务 Feign Client。
- 不负责服务注册发现、网关路由、熔断降级策略和业务 fallback。
- 不替代接口契约测试；写接口重试是否安全由业务模块保证幂等。

## 4. 模块入口
本模块只提供 Feign starter、请求拦截器和 token 捕获 filter。业务模块负责定义 remote API、`@FeignClient`、fallback、超时策略和幂等策略。接收端内部接口校验由 `mango-infra-web` 完成。

## 5. 接入方式
```xml
<dependency>
    <groupId>io.mango.infra.feign</groupId>
    <artifactId>mango-infra-feign-starter</artifactId>
</dependency>
```

典型 remote client：

```java
@FeignClient(name = "mango-payment", path = "/payment")
public interface PaymentRemoteClient extends PaymentApi {
}
```

调用内部接口时，调用方与接收方配置同一个 `mango.web.inner.token`。

## 6. 配置说明
配置前缀：`mango.feign`。`connect-timeout`、`read-timeout`、`retry`、`logger-level`、`interceptor-enabled`、`module-target-enabled` 绑定到 `FeignProperties`；`enabled`、`internal-call-enabled`、`token-propagation-enabled` 是自动配置条件开关。

| 配置 | 默认值 | 含义 |
|------|--------|------|
| `enabled` | `true` | Feign 总开关；关闭后核心拦截器、重试器和 Servlet token filter 均不注册。 |
| `connect-timeout` | `5000` | 传入 Feign `Retryer.Default` 的 period 参数，单位毫秒；不是全局请求连接超时。 |
| `read-timeout` | `10000` | 传入 Feign `Retryer.Default` 的 maxPeriod 参数，单位毫秒；不是全局请求读取超时。 |
| `retry` | `3` | Feign retryer 最大尝试次数。 |
| `logger-level` | `BASIC` | Feign 日志级别。 |
| `interceptor-enabled` | `true` | 是否注册 `FeignRequestInterceptor`，透传 Authorization 和 Mango 上下文请求头。 |
| `module-target-enabled` | `true` | 是否注册 `ModuleTargetFeignInterceptor`，补充模块目标信息。 |
| `internal-call-enabled` | `true` | 是否注册 `InternalCallFeignInterceptor`，在配置 secret 后添加内部调用签名头。 |
| `token-propagation-enabled` | `true` | 是否注册 `FeignTokenFilter`，从入口请求捕获 Authorization。 |

内部调用签名配置使用独立前缀：

| 配置 | 默认值 | 含义 |
|------|--------|------|
| `mango.web.inner.token` | 空 | 调用方与接收方共用的内部调用令牌，调用方写入 `X-Internal-Call` 头；为空时不添加该头。 |

示例：

```yaml
mango:
  feign:
    enabled: true
    retry: 2
    logger-level: BASIC
    interceptor-enabled: true
    internal-call-enabled: true
    token-propagation-enabled: true
  internal-call:
    secret: ${MANGO_INTERNAL_CALL_SECRET}
    secret-version: 1
```

需要真正配置 Feign 连接和读取超时时，还要使用 Spring Cloud OpenFeign 原生配置。

## 7. API 与扩展
- `FeignRequestInterceptor`：透传 Authorization、`X-Mango-Request-Id`、`X-Mango-Trace-Id`、`X-Mango-Tenant-Id`、`X-Mango-User-Id`、`X-Mango-Member-Id`、principal、realm、actor、party、app、client ip。
- `InternalCallFeignInterceptor`：配置 secret 后添加 `X-Internal-Call`、`X-Internal-Timestamp`、`X-Internal-Nonce`、`X-Internal-Secret-Version`、`X-Internal-Signature`。
- `FeignTokenFilter`：从入口 `Authorization` 请求头写入 `TokenContextHolder`，请求结束后清理。
- `ModuleTargetFeignInterceptor`：结合 `ModuleInfoResolver` 补充模块目标上下文。

### 7.1 模块动态目标

远程 starter 可通过 `URI` 参数传入动态目标，例如 Resource Registry 按 `targetModule` 分发资源时会解析目标模块服务。`ModuleTargetFeignInterceptor` 必须保留 Feign 模板中的运行时 target，不能把动态 URI 覆盖成静态 service name。

模块目标解析顺序：

1. 优先使用调用方显式传入的动态 `URI`。
2. 没有动态 `URI` 时，通过模块注册信息解析 `serviceName` 和 `contextPath`。
3. 最终请求地址必须包含目标服务的 context path，避免微服务部署下路径缺失。

模块解析器（`ModuleInfoResolver`）可以并存，优先级固定为：**注册中心自报（`DiscoveryModuleInfoResolver`）→ 资源中心（`RemoteModuleInfoResolver`）→ 部署配置**。部署配置只作为最后兜底，一旦真的有模块靠它寻址，启动后会打 WARN 提示改用实例 metadata 自报；不要把 `mango.microservice.modules` 当常规配置维护。多个来源由 `CompositeModuleInfoResolver` 合并，动态来源返回空或抛异常时自动落到配置，不再退化成「服务名 = 模块名」去撞 LoadBalancer（否则报 `Load balancer does not contain an instance for the service <module>`）。

```yaml
mango:
  microservice:
    modules:
      mango-authorization: mango-platform-app
      guarantee: baohan-system
    module-paths:
      guarantee: /guarantee
```

### 7.2 注册中心自报模块清单

服务启动时把 classpath 上每个 `META-INF/mango/module.properties` 的模块名汇总成一段清单，写进注册中心实例的 metadata（键 `mango-modules`，值为逗号分隔的模块名）：

```yaml
spring:
  cloud:
    nacos:
      discovery:
        metadata:
          mango-modules: mango-authorization,mango-system,mango-organization
```

`DiscoveryModuleInfoResolver` 读回这份 metadata 建立「模块 → 服务」索引，于是：

- 一个服务承载多个模块，只需一条实例记录；
- 模块搬到别的服务，客户端代码与配置都不用改；
- 迁移期两个服务同时声明同一模块，按服务名稳定选取同一 owner 并打 WARN（`Mango module is declared by both A and B; deterministically using A`），不依赖注册顺序；长期应消除重复声明；
- 实例下线时 metadata 一起消失，不会留下僵尸地址。

部署在子路径时（`server.servlet.context-path=/plt`，或环境变量 `SERVER_SERVLET_CONTEXT_PATH`），服务把 `/plt` 自报为 `mango-context-path`，调用方补这一层即可：`/plt` + 客户端里的 `/file/files/page`。模块自己的 `/file` 不在这一步重复拼接。默认部署在 `/` 下时不登记该键，行为与以前一致。

开关与缓存：`mango.feign.module-discovery-enabled`（默认 `true`）、`mango.feign.module-discovery-cache-seconds`（默认 30）。清单由 `ModuleSelfDeclarationEnvironmentPostProcessor` 注入，显式写了 `spring.cloud.nacos.discovery.metadata.mango-modules` 时以显式值为准。

无注册中心的部署还要把服务地址交给服务发现：`mango.microservice.services` 会展开成 `spring.cloud.discovery.client.simple.instances.*`，同时需要 `spring.cloud.discovery.enabled=true`，否则 Feign 的 LoadBalancer 拿不到实例。

## 8. 数据与初始化
无数据库 migration、无 Runner、无 Initializer、无初始化数据。

## 9. 管理入口
本模块不创建菜单和权限。租户和用户只通过请求头透传，接收方必须继续执行认证、授权和租户校验。内部调用签名只能证明调用来自持有共享密钥的服务，不等同于业务授权。

## 10. 快速开始
1. remote 模块定义 API 契约和 `@FeignClient`。
2. 调用方接入 `mango-infra-feign-starter`。
3. 接收方接入 `mango-infra-web-starter` 并在内部接口上标记 `@Inner`。
4. 调用方和接收方配置同一组内部调用 secret。
5. 对写接口明确幂等键或关闭不安全重试。

## 11. 问题排查
- 下游拿不到 token：检查 `token-propagation-enabled` 是否开启，入口请求是否带 Authorization。
- 下游拿不到 tenant/user：检查 `mango-infra-context` 是否已有上下文，`interceptor-enabled` 是否开启。
- 内部接口 403：检查调用方与接收方的 `mango.web.inner.token` 是否一致，时间戳是否过期，nonce 是否重复。
- 动态目标请求 404：检查目标模块是否注册了正确 `serviceName` 和 `contextPath`，以及 Feign client 是否使用动态 `URI` 方法。
- 重试导致重复写：写接口必须有幂等约束，或在业务 Feign 配置中调整重试策略。

## 12. 验证入口

```bash
mvn -f mango/pom.xml -pl :mango-infra-feign-starter clean test -DskipTests=false
mvn -f mango/pom.xml \
  -pl :mango-infra-feign-starter,:mango-architecture-verification \
  -DskipTests \
  -Dmango.architecture.skip=false \
  -Dmango.architecture.mode=changed \
  -Dmango.architecture.requireFullReactor=false \
  -Dmango.architecture.base=origin/main \
  -Dmango.check.changedOnly=true \
  -Dmango.check.gate=no-new-violations \
  -Dmango.check.baseRef=origin/main verify
```

`FeignOutboundFlowTest` 使用随机环回端口和真实 Feign/JDK HTTP 请求验证模块目标、上下文头与 HMAC
签名。消费者兼容验证必须把消费者依赖的当前 API/Core/Starter 一同放入 reactor，禁止用旧本地 JAR 代替。

## 13. 相关文档
- [后端 API 规范](../../../mango-pmo/rules/backend/03-api.md)
- [后端模块规范](../../../mango-pmo/rules/backend/05-module.md)
- [能力说明维护规范](../../../mango-pmo/rules/08-capability-docs.md)

## 14. 补充资料
- [Mango 能力地图](../../../mango-docs/capabilities/README.md)

### 7.2 模块契约版本

远端适配器在 `META-INF/mango/module-contracts.properties` 声明自己编译时针对的模块契约版本
（`模块名=版本`），提供方在 `META-INF/mango/module.properties` 用 `contract-version` 声明同一版本，
并通过实例 metadata `mango-module-contracts` 上报。启动期由 `mango-infra-module-starter` 的
`ModuleContractValidator` 比对：不一致默认 WARN，`mango.microservice.strict=true` 时失败；提供方未申报
（无注册中心、单体形态）不视为不一致。寻址与契约是两件事：前者决定请求发往哪个实例，后者决定双方
是否还能按同一份 DTO 语义通信。

### 7.3 无阻塞负载均衡时的实例解析

Spring Cloud 只在阻塞式 Web 应用里创建阻塞 `LoadBalancerClient`；网关是 WebFlux 应用，Feign 拿不到它，
`http://<服务名>` 会退化成 DNS 解析并失败（容器内报 `Connection refused`）。
`mango-infra-feign-starter` 因此提供 `DiscoveryInstanceFeignClient`：请求发出前把服务名换成实例的
`host:port`。选实例优先交给标准 `LoadBalancerClient`（阻塞式应用有它），没有时按 `DiscoveryClient`
实例轮询（WebFlux 应用走这条）；两种情况的实例来源都是注册中心。
开关 `mango.feign.discovery-instance-enabled`（默认 `true`），无 `DiscoveryClient` 时退回默认客户端。
