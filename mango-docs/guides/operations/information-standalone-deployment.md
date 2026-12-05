# 信息采集独立部署

信息采集默认随单体应用一起启动。数据量或发布节奏需要隔离时，可以把它部署成独立进程，网关按 `/information/**` 前缀分流。

## 1. 模块与端口

| 组件 | 坐标 | 端口 | 说明 |
|------|------|------|------|
| 独立服务 | `mango-app/microservice/mango-information-app` | 8084 | 只加载信息采集相关模块，菜单、权限、字典仍由单体提供 |
| 网关路由 | `mango-gateway-app` 的 `mango-information-app` / `mango-information-public` | 8080 | `/information/**` 与 `/information/open/**`（匿名）转 8084 |
| 独占库（可选） | `mango.persistence.datasources.information.*` | — | 见 [模块独立库](./module-independent-database.md) |

## 2. 单体里是否保留信息采集

`mango-admin-starter` 默认通过 `with-information` profile 打包信息采集；独立部署时用 `-Dwithout-information` 构建单体，避免同一套接口被两个进程同时提供：

```bash
mvn -pl mango/mango-admin-starter -am -Dwithout-information package
```

## 3. 独立服务如何拿到字典

独立进程不再和 `mango-system` 同 JVM，改用 `mango-system-starter-remote`：它只提供 `RemoteDictApi`（读取字典选项），经 Feign 访问单体。地址两种给法：

```yaml
spring:
  cloud:
    discovery:
      client:
        simple:
          instances:
            mango-system:
              - uri: http://127.0.0.1:8081
```

或用注册中心（`--spring.profiles.active=nacos`，需要 `MANGO_NACOS_SERVER_ADDR`）。取不到字典时，信息采集提交会把字典字段判为校验失败并打印 WARN，不会静默写入错误值。

### 3.1 网关侧：注册中心发现

Nacos 模式下 `mango-information-app` 会把自身注册进注册中心（服务名 `mango-information-app`），网关只需把路由地址切成负载均衡协议即可走发现，无需改动路由定义：

```bash
MANGO_INFORMATION_APP_URI=lb://mango-information-app \
  java -jar mango-gateway-app.jar runtime --spring.profiles.active=nacos
```

平台能力（`/system/**`、`/authorization/**` 等）仍由单体提供，单体当前不带注册中心客户端，因此 `MANGO_PLATFORM_APP_URI` 保持静态地址。两条路由可以并存：注册中心的走 `lb://`，单体的走 `http://`。

### 3.2 业务自己的前缀：声明即生效

业务服务接入时不需要修改网关代码，也不需要复制平台前缀（漏写一个就 404）：平台默认路由在 `mango-gateway-app` 的 `MangoGatewayRouteDefaults` 里，业务只在配置里追加自己的前缀。

```yaml
mango:
  gateway:
    routes:
      - id: baohan-claim
        uri: ${MANGO_CLAIM_APP_URI:http://localhost:8085}
        paths: [/claim/**]
```

同 `id` 覆盖默认路由，`enabled: false` 关闭默认路由，完整规则与验证方式见 [`mango/mango-app/README.md`](../../../mango/mango-app/README.md) §6.3。

## 4. 部署顺序

1. 建库（如需独占库）：`CREATE DATABASE` + Flyway 由服务启动时执行；
2. 启单体（`-Dwithout-information`），确认 `/system/**`、`/authorization/**` 正常；
3. 起 `mango-information-app`，确认 `/information/actuator/health` 健康；
4. 网关发布，验证 `/information/open/**` 匿名可访问、`/information/**` 登录后可访问。

## 5. 回滚

停 8084 服务、网关路由回指单体即可；数据库无需回滚，Flyway 只前向。
