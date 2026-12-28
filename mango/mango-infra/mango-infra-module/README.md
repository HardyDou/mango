# Mango Infra Module

## 1. 概览
`mango-infra-module` 提供 Mango 模块运行时元数据注册和解析能力。它把 classpath 中的模块声明、配置文件中的服务映射统一注册为 `ModuleInfo`，供文档分组、Feign 模块路由、authorization 资源同步等能力判断“模块部署在哪个服务、访问根路径是什么”。

## 2. 功能清单

| 能力 | 常用入口 |
|------|----------|
| 平台需要按 module name 找到 service name、context path、module path | Maven 依赖 / starter / Java API |
| API 文档需要按模块分组 | Maven 依赖 / starter / Java API |
| Feign 调用或内部模块路由需要解析模块目标 | Maven 依赖 / starter / Java API |
| authorization 同步菜单、权限或 API 资源时，需要知道模块元数据来源 | Maven 依赖 / starter / Java API |
| 本机确认管理模块安装、Flyway、资源、授权和页面运行态 | `mango module doctor mango-link` / Actuator |


## 3. 能力边界
- 不实现业务模块功能。
- 不负责菜单和权限入库，只提供模块信息。
- 不负责服务发现和负载均衡；service name 只是给上层路由能力使用的目标名。

## 4. 模块入口
- `mango-infra-module-api`：`ModuleInfo`、`ModuleInfoRegistry`、`ModuleInfoResolver`。
- `mango-infra-module-core`：内存 registry。
- `mango-infra-module-starter`：扫描 `META-INF/mango/module.properties`，读取 `mango.module.module-service` 配置并注册模块。

## 5. 接入方式
```xml
<dependency>
    <groupId>io.mango.infra.module</groupId>
    <artifactId>mango-infra-module-starter</artifactId>
</dependency>
```

模块 jar 中声明元数据：

```properties
module-name=mango-payment
module-path=/payment
```

业务代码解析：

```java
ModuleInfo moduleInfo = moduleInfoResolver.resolve("mango-payment")
        .orElseThrow();
String runtimeBasePath = moduleInfo.runtimeBasePath();
```

## 6. 配置说明
配置前缀：`mango.module.module-service`。

| 配置 | 默认值 | 含义 |
|------|--------|------|
| `enabled` | `true` | 是否启用模块信息自动配置。 |
| `modules.<module-name>.service-name` | `spring.application.name` 或 `application` | 模块所在服务名。 |
| `modules.<module-name>.context-path` | `server.servlet.context-path`、`spring.webflux.base-path` 或空 | 模块所在服务的上下文路径。 |
| `modules.<module-name>.module-path` | 由 module name 推导，如 `mango-payment` -> `/payment` | 模块业务根路径；支持逗号分隔多个路径。 |
| `mango.module.diagnostics.endpoint.enabled` | `false` | 是否创建模块诊断 Actuator endpoint；还需显式 exposure 和固定名专用授权 bean。 |

示例：

```yaml
mango:
  module:
    module-service:
      enabled: true
      modules:
        mango-rbac:
          service-name: mango-admin-app
          context-path: /admin
          module-path: /rbac
        mango-system:
          service-name: mango-platform-app
          context-path: /
          module-path: /system,/system/config
```

## 7. API 与扩展
- `ModuleInfo`：字段为 module name、service name、context path、module path、source；路径会统一补前导斜杠并移除尾斜杠，`runtimeBasePath()` 返回稳定的 context path + module path。
- `ModuleInfoRegistry`：注册、按 module name 解析、列出全部模块；支持按 module path 或 request path 匹配。
- `ModuleInfoResolver`：轻量解析接口。
- `ModuleMetadataLoader`：扫描 classpath 下 `META-INF/mango/module.properties`。
- `MemoryModuleInfoRegistry`：默认内存实现。

注册来源：

- `source=classpath`：来自模块 jar 的 `META-INF/mango/module.properties`。
- `source=config`：来自 `mango.module.module-service.modules` 配置。
- `source=resource-center`：来自资源注册中心 `GET /resource/module-deployments`（`mango-resource-starter-remote` 装配的 `RemoteModuleInfoResolver`，`@Primary`）：先查本进程清单，未命中按 TTL 查中心，中心不可用时回落本进程，不抛错。

配置来源会完整替换同名模块的 classpath 路径集合，适合微服务部署时把某个模块映射到实际服务，避免旧服务名或旧路径继续参与解析。

三个 API 类型均为 `@LocalCapabilityContract` 进程内契约，不承载 HTTP 或 Feign 协议；Feign 只消费解析结果完成目标改写。

## 8. 数据与初始化
无数据库 migration、无 Runner、无 Initializer。模块信息在应用启动时由自动配置扫描 classpath 和配置项后写入内存 registry。

## 9. 管理入口
本模块不创建菜单、权限和租户数据。authorization 可以消费模块信息和模块资源来同步菜单、权限、API 资源；真正的入库、幂等同步、角色授权由 authorization 模块负责。

## 10. 快速开始
1. 每个能力模块提供 `META-INF/mango/module.properties`，至少包含 `module-name` 和 `module-path`。
2. 单体部署可使用 classpath 默认值。
3. 微服务部署在应用配置中补充 `service-name`、`context-path`、`module-path`。
4. 在 Feign、doc 或 authorization 接入点用 `ModuleInfoResolver` 验证模块能被解析。

## 11. 问题排查
- 模块分组或资源同步找不到模块：检查 `META-INF/mango/module.properties` 是否打进 jar。
- 路径匹配不准：检查 `context-path` 和 `module-path` 是否重复拼接。
- 微服务目标错误：用配置覆盖 module service 映射，不要在业务调用处硬编码。
- 模块运行状态不确定：首版仅在单 JVM、默认 management path/port、loopback Admin Shell 下支持 `mango-link`。启用 `mango.module.diagnostics.endpoint.enabled=true`，把 `mangoModules` 加入 Actuator exposure，并给调用主体授予独立的 `diagnostic:read` 权限。endpoint 只接受 header Bearer；query、cookie、internal call、IP 白名单和通用 permit path 都不能绕过。
- 诊断返回 `UNKNOWN`：它表示证据缺失、过期、超时、过载或不可观察，不等于失败，也不能作为发布成功。cache miss 调用和存活 flight 均有全局上限，过载时立即返回；诊断不会触发 migrate、repair、Resource resync，也不参与 readiness。

运行态 profile `ADMIN_MODULE_RUNTIME_V1` 固定检查 `installation`、`persistence.flyway`、`resource.materialization`、`authorization.menuApi` 和 `frontend.pageRuntime`。后端与前端实际版本分开报告；Issue #346 提供期望来源前，expected version 保持 `UNKNOWN/NO_EXPECTATION_PROVIDER`。

## 12. 验证入口

```bash
mvn -f mango/pom.xml \
  -pl :mango-infra-module-api,:mango-infra-module-core,:mango-infra-feign-starter,:mango-infra-module-starter \
  test -DskipTests=false \
  -Dtest='ModuleInfoTest,MemoryModuleInfoRegistryTest,ModuleAutoConfigurationTest,ModuleMetadataLoaderTest,ModulePropertiesTest,ModuleRoutingFlowTest' \
  -Dsurefire.failIfNoSpecifiedTests=false
```

`ModuleRoutingFlowTest` 使用随机环回端口和真实 Feign 请求，验证显式部署配置覆盖 classpath 元数据后，请求到达正确服务与 context path。消费者兼容验证把当前 Module API 与 Feign、Authorization 消费者放入同一 reactor，避免旧本地 JAR 造成假结果。

## 13. 服务拓扑配置展开（`mango.microservice`）

微服务形态下，"谁提供哪个模块、各服务地址在哪、网关业务前缀怎么分"只需声明一次：

```yaml
mango:
  microservice:
    token: ${MANGO_INTERNAL_CALL_TOKEN:}
    services:
      mango-platform-app: http://127.0.0.1:8081
      business-app: http://127.0.0.1:8082
    modules:
      mango-resource: mango-platform-app
      demo-order: business-app
    routes:
      - paths: ["/demo/order/**"]
        service: business-app
```

`MicroserviceTopologyEnvironmentPostProcessor` 把它展开成
`spring.cloud.discovery.client.simple.instances.<service>[0].uri`、`mango.module.module-service.modules.<module>.service-name`、
`mango.gateway.routes[i].id/uri/paths[j]` 与 `mango.web.inner.token`。

- 显式写的低层键优先：`environment.containsProperty(...)` 命中时跳过展开，便于单进程临时覆盖。
- `routes` 必须是列表；写成映射时键会被 Spring Binder 归一化（`/demo/order/**` → `demoorder`）。
- 不配置 `mango.microservice` 时行为与之前完全一致（不生成任何低层键）。
- `mango.resource.sync.modules` 未显式配置时，由 `mango.microservice.modules` 中映射到 `spring.application.name` 的模块推导，避免业务应用把随包带入的平台模块全部认领（模块过滤规则见 resource 模块 README 第 19 节）。

### 13.1 启动期一致性校验

`MicroserviceTopologyValidator` 在启动完成前比对拓扑与当前进程实际能力。**配置错误一律启动失败**（症状原本是启动成功、几秒后跨进程调用 403/500，甚至报告在完全无关的启动步骤里）：

- `mango.microservice.services.<service>` 的地址不是 `http(s)` 绝对地址（例如漏写协议：`127.0.0.1:8084`）；
- `mango.microservice.modules.<module>` 没配 service 名，或在显式声明了 `services` 的前提下指向未声明的服务（服务发现不会生成该地址，跨进程调用必失败）；
- 声明了拓扑但 `mango.web.inner.token` 为空，且本应用打包了模块（会做跨进程声明登记，缺令牌必然 403）；无模块进程（如网关）缺令牌只提示；
- `mango.resource.sync.modules` 里的某个模式匹配不到本应用打包的任何模块（例如写成 `guarantee*` 但本应用没有 `guarantee` 模块），声明会整段静默跳过。

只有「模块随本应用打包（classpath 上的 `META-INF/mango/module.properties`）但拓扑里没有它的归属」是提示；把 `mango.microservice.strict` 设为 `true` 时它同样升级为启动失败，适合新环境把配置错误全部炸出来。

## 13.2 模块清单自报

`ModuleSelfDeclarationEnvironmentPostProcessor` 在环境准备阶段枚举 classpath 上所有 `META-INF/mango/module.properties`，把模块名汇总成逗号分隔清单写入 `spring.cloud.nacos.discovery.metadata.mango-modules`，注册中心据此让其它服务反查「模块住在哪个服务」。

- 一份清单只描述**本进程**打包了哪些模块，注册与注销都随实例；
- 同时登记两条部署属性：`mango-module-paths`（模块身份路径，如 `mango-file=/file`，随模块固定）与 `mango-context-path`（服务部署的 base，如 `/plt`，默认 `/` 时不登记）；
- 显式配置 `spring.cloud.nacos.discovery.metadata.mango-modules` 时不再覆盖；
- 该清单只在注册中心场景被读取，没有注册中心时由 `mango.microservice.services`/`mango.microservice.modules` 兜底（见 `mango-infra-feign` README §7）。

### 13.2 模块契约版本

模块对外暴露的 `<module>-api` 语义变化（方法增删、DTO 字段语义变更）时，提供方在自己的
`META-INF/mango/module.properties` 里递增 `contract-version`（缺省 `1`）；消费者在
`META-INF/mango/module-contracts.properties` 里声明自己编译时针对的版本：

```properties
mango-file=1
```

提供方的版本随实例注册到注册中心（实例 metadata `mango-module-contracts=mango-file=1`），
消费者启动期比对：不一致默认打 `Mango module contract mismatch: …` WARN，
`mango.microservice.strict=true` 时启动失败。提供方未申报（无注册中心、单体形态）不视为不一致。

## 14. 相关文档
- [后端模块规范](../../../mango-pmo/rules/backend/05-module.md)
- [能力说明维护规范](../../../mango-pmo/rules/08-capability-docs.md)
- [AI 交付质量门禁](../../../mango-pmo/rules/05-ai-delivery-quality.md)

## 15. 补充资料
- [能力地图](../../../mango-docs/capabilities/README.md)

### 13.3 自报实例 metadata

启动时把本进程打包的模块写进注册中心实例 metadata，供网关与 Feign 解析「模块 → 服务」：

| 键 | 内容 | 是否必留 |
|---|---|---|
| `mango-modules` | 模块名逗号串 | 必留（寻址必需） |
| `mango-module-contracts` | `模块=契约版本` 逗号串 | 放得下才留 |
| `mango-module-paths` | `模块=路径` 逗号串 | 放得下才留 |

Nacos 对单实例 metadata 有 1024 字节上限。聚合型应用（如打包 34 个模块的 `mango-platform-app`）会超限，
于是按「模块名 → 契约 → 路径」的优先级裁剪，被裁掉时打
`Mango module self declaration omits …` WARN；被裁掉的路由前缀改由部署配置
`mango.microservice.module-paths` 提供（网关侧与 metadata 取并集）。

开启服务发现（`spring.cloud.discovery.enabled=true` 或 `spring.cloud.nacos.discovery.enabled=true`）时，
拓扑校验不再要求把每个模块指向的服务写进 `mango.microservice.services`——地址来自注册中心；
同时模块名比对会归一化 `mango-` 前缀，短模块码与全名都能匹配。

### 13.4 模块编号与路径工具

`mango-infra-module-api` 提供两个纯函数，网关、Feign、拓扑校验与资源收执共用：

- `ModuleCodes.normalize(moduleCode)` / `ModuleCodes.same(left, right)`：去掉 `mango-` 前缀，
  让短码（`file`）与全名（`mango-file`）可以互通比较。
- `ModulePaths.join(contextPath, modulePath)`：部署基准与模块前缀拼接，折叠重复斜杠、去掉末尾斜杠。

判定只有这一份实现；新增调用方时不要另写归一化或拼接。

### 实例 metadata 的预算裁剪顺序

### 实例 metadata 的预算裁剪顺序

实例 metadata 服务端上限 1024 字节，自报按「模块名 → 契约版本 → 模块路径」顺序填充；模块路径超出 900 字节预算时先保留非 `mango-infra-*` 的业务模块前缀（基础设施模块本身没有对外 HTTP 入口），其余由 `mango.microservice.module-paths` 或资源中心补齐，并打 WARN。

裁剪只保证模块名仍可寻址；若路径被裁掉，网关/消费者只能看到模块名而不知道前缀，整段请求会返回 404。因此聚合应用（尤其是 `mango-platform-app`）中 `module-path` 不等于默认 `/<模块短码>` 的平台模块，必须在所有运行形态的 `mango.microservice.module-paths` 中显式配置，值必须与 `module.properties` 的 `module-path` 完全一致：

- 源码网关：`mango/mango-app/microservice/mango-gateway-app/src/main/resources/application.yml`
- 部署网关：拓扑目录的 `module-paths.yml`（部署脚本/网关生成 `gateway-routes.yml` 或运行时配置时同步）
- 当前需要显式声明的完整清单由检查器从源码实时计算，不在此手抄；示例：`mango-platform-event: /system/events`

检查命令（CI Java gate 的 `check-pom-inheritance.mjs --strict` 会同步执行本检查）：

```bash
node mango-pmo/tools/check-module-metadata-paths.mjs
node mango-pmo/tools/check-pom-inheritance.mjs --strict
# 可选：--module-paths /path/to/module-paths.yml
```

该检查只覆盖平台模块的声明与显式配置；新增非默认路径模块时需同时补网关/部署配置，否则 CI 会阻断。
