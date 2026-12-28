# Mango Platform Event

## 1. 概览

`mango-platform-event` 是 Mango 平台侧事件能力 owner 模块，负责系统事件运维接口 `/system/events`、事件查询/重消费以及跨服务事件 transport 的显式装配。它只由平台服务引入；业务服务继续使用 `mango-infra-event-starter` 的本地事件总线与 Outbox，不自动暴露平台事件接口。

## 2. 功能清单

| 能力 | 常用入口 |
|------|----------|
| 平台服务提供系统事件列表、详情和重新投递 | HTTP API / `mango-platform-event-starter` |
| 平台服务显式启用 Redis Stream 跨服务事件传输 | `mango.event.transport=redis-stream` 配置 / starter |
| 平台解析并上报独立事件模块路径 | `module-name=mango-platform-event`、`module-path=/system/events` |

## 3. 能力边界

- 不替代各业务服务的本地进程内事件总线和 Outbox 语义。
- 不负责业务事件类型、payload 字段、订阅者幂等或业务数据修复。
- 不向普通业务服务自动暴露 `/system/events`；业务服务不得依赖本 starter 获取本地事件能力。
- 跨服务传输仍为至少一次投递，业务订阅者必须按 event id 或业务幂等键去重。

## 4. 模块入口

- `mango-platform-event-core`：提供系统事件查询、详情、重消费的内部服务契约与实现（`io.mango.platform.event.core.event`）。
- `mango-platform-event-starter`：自动装配系统事件 Service/Controller，以及 `mango.event.transport=redis-stream` 时的 transport、outbox dispatcher、consumer scheduler。
- `mango-infra-event-starter`：提供本地事件契约、内存发布订阅和本地 Outbox 自动配置。
- `mango-system-api`：提供系统事件 API、命令、查询和 VO 契约。

## 5. 接入方式

仅在平台服务中引入：

```xml
<dependency>
    <groupId>io.mango.platform.event</groupId>
    <artifactId>mango-platform-event-starter</artifactId>
</dependency>
```

平台服务已有 `mango.event.outbox.enabled=true` 时，starter 会注册系统事件 Service 与 `/system/events` Controller；未开启 outbox 的平台服务不暴露系统事件接口。

启用跨服务事件 transport：

```yaml
mango:
  event:
    outbox:
      enabled: true
    transport: redis-stream
    redis-stream:
      group: mango-domain-event
      consumer: ${spring.application.name}
```

本地领域事件发布、订阅和 Outbox 语义不受影响；平台不可用时业务服务继续使用进程内事件总线。

## 6. 配置说明

配置前缀：`mango.event`。

| 配置 | 默认值 | 含义 |
|------|--------|------|
| `outbox.enabled` | `false` | 开启 Outbox 后注册系统事件 Service 与 Controller。 |
| `transport` | `none` | `redis-stream` 时启用跨服务事件 transport 装配。 |
| `redis-stream.consumer` | `domain-event-consumer` | Redis Stream consumer 名称；平台服务建议使用 `spring.application.name`。 |
| `redis-stream.consume-enabled` | `true` | 是否启动当前平台进程的 Stream consumer。 |
| `redis-stream.pending-idle-timeout-millis` | `60000` | pending 消息可被重新 claim 的 idle 时间。 |

完整配置字段和本地事件语义以 `mango-infra-event` README 为准；敏感部署参数由平台服务配置中心管理。

## 7. API 与扩展

- `GET /system/events`：分页查询领域事件 Outbox 记录，权限 `system:event:list`。
- `GET /system/events/detail?messageId=...`：查看事件详情，权限 `system:event:detail`。
- `POST /system/events/reconsume`：重新投递失败或待重试事件，权限 `system:event:reconsume`。
- 所有接口只处理 `topic=domain-event` 的系统事件，不查询通知或实时消息等其他 Outbox topic。

## 8. 数据与初始化

本模块没有独立 SQL migration、Runner 或 Initializer。系统事件读取 `mango-infra-kv` 的 Outbox store；使用 JDBC KV store 时需要先执行 KV 模块的 `infra_kv_entry` migration 并开启 outbox 能力。

## 9. 管理入口

`/system/events` 的菜单和权限资源由平台系统/授权模块初始化；API 路径由本模块作为独立 `mango-platform-event` 模块声明和上报。接口要求权限校验和租户边界；不使用业务服务本地菜单或本地 Outbox 冒充平台事件。

## 10. 快速开始

1. 确认平台服务已引入 `mango-infra-kv-starter` 并开启 `mango.kv.capability.outbox=true`。
2. 平台服务引入 `mango-platform-event-starter`，配置 `mango.event.outbox.enabled=true`。
3. 启动后验证 `/system/events` 的分页、详情和重消费权限及响应。
4. 需要跨服务运输时再配置 `mango.event.transport=redis-stream` 和 Redisson/Redis。
5. 业务服务只保留 `mango-infra-event-starter` 的本地事件依赖，不引入本模块。

## 11. 问题排查

- 访问 `/system/events` 返回 404：确认引入本 starter、`mango.event.outbox.enabled=true` 且当前服务是平台服务。
- 页面无权限：检查 `system:event:list`、`system:event:detail`、`system:event:reconsume` 是否授权。
- 列表为空：确认当前平台进程的 KV Outbox 中存在 `topic=domain-event` 记录，并检查 KV store 连接。
- 跨服务消费不到：检查 `mango.event.transport=redis-stream`、Redisson 配置、consumer group 和 pending claim 日志。
- 网关缺少 `/system/events` 路由或任意平台能力整段 404：Nacos 模块元数据中的 `mango-module-paths` 可能被预算裁剪。所有非默认路径平台模块都必须在 `mango.microservice.module-paths` 显式配置（例如 `mango-platform-event: /system/events`），运行 `node mango-pmo/tools/check-module-metadata-paths.mjs` 校验一致性。
- 业务服务误报事件模块：确认只引入 `mango-infra-event-starter`，不要引入本模块。

## 12. 验证基线

- 自动配置测试：outbox 开启时注册 `ISystemEventService` 和 `SystemEventController`，关闭时不注册。
- Controller 参数校验：`messageId` 为空时返回 `消息 ID 不能为空`。
- 服务集成测试：使用真实 `KvOutboxStore` 验证 topic 隔离、重投限制、JSON 协议兼容。
- 跨服务传输测试：`RedisStreamDomainEventTransportIntegrationTest` 使用真实 Redis（localhost:6379 或 `MANGO_TEST_REDIS_ADDRESS`）验证两套 transport 通过 Redisson Redis Stream 投递、consumer group/pending claim 与恢复；已用本机真实 Redis 运行通过（7/7）。
- 部署配置要求：平台进程设置 `mango.event.outbox.enabled=true`、`mango.event.transport=redis-stream` 并配置 Redisson；各业务服务保持本地 `mango-infra-event-starter` 消费，不在业务服务暴露 `/system/events`；`module-paths.yml` 显式保留 `mango-platform-event: /system/events`。
- 5.118 验证（2026-12-24，镜像 tag `1.17.7-pr1649-ba1dd79`）：网关不再出现 `mango-infra-event` 重复模块告警；平台事件路径被 metadata 预算裁剪时通过网关 `module-paths` 显式映射 `/system/events`；`/api/system/events` 分页返回 200，详情/重消费空参数返回 400 参数校验；业务服务不暴露 `/system/events`，realtime server 路由归属平台服务。

## 13. 相关文档

- [Infra Event README](../../mango-infra/mango-infra-event/README.md)
- [System README](../mango-system/README.md)
- [后端模块规范](../../../mango-pmo/rules/backend/05-module.md)
- [能力说明维护规范](../../../mango-pmo/rules/08-capability-docs.md)

## 14. 补充资料

- [Mango 能力地图](../../../mango-docs/capabilities/README.md)
