# Mango Infra Event

## 1. 概览

`mango-infra-event` 提供 Mango 领域事件基础设施，覆盖事件契约、进程内发布订阅、KV Outbox 可靠发布和跨服务 transport 扩展。业务服务默认只使用本进程内事件能力；`/system/events` 系统事件运维接口和跨服务 transport 的 owner 模块是平台的 `mango-platform-event`。

## 2. 功能清单

| 能力                                                         | 常用入口                        |
| ------------------------------------------------------------ | ------------------------------- |
| 业务模块需要在领域动作完成后发布事件，降低模块间同步调用耦合 | Maven 依赖 / starter / Java API |
| 订阅者失败后需要重试，不希望事件直接丢失                     | Maven 依赖 / starter / Java API |
| 微服务部署下需要用 Redis Stream 做轻量跨进程传输             | 平台事件模块显式启用 transport；业务服务按需使用事件桥接 |

## 3. 能力边界

- 不替代 Kafka、RocketMQ 等完整消息平台。
- 不负责业务事务边界，发布事件前后的事务一致性由业务模块设计。
- 不负责订阅者幂等，重复投递时业务 handler 必须自己保证幂等。
- 不提供独立事件业务表；可靠投递依赖 `mango-infra-kv` outbox 能力。

## 4. 模块入口

- `mango-infra-event-api`：`DomainEvent`、发布器、总线、订阅者和通用事件契约。
- `mango-infra-event-core`：内存事件总线、Outbox dispatcher、事件 transport 扩展与 Redis Stream 实现。
- `mango-infra-event-starter`：自动装配本地 publisher、dispatcher；纯依赖库，不包含 HTTP Controller、不声明 `module-path`、不上报事件模块。

业务模块负责定义事件类型、payload 字段、订阅者逻辑、失败补偿和幂等键。

## 5. 接入方式

只使用事件契约：

```xml
<dependency>
    <groupId>io.mango.infra.event</groupId>
    <artifactId>mango-infra-event-api</artifactId>
</dependency>
```

Spring Boot 应用启用事件运行时：

```xml
<dependency>
    <groupId>io.mango.infra.event</groupId>
    <artifactId>mango-infra-event-starter</artifactId>
</dependency>
```

发布事件：

```java
publisher.publish(DomainEvent.builder()
        .eventType("payment.succeeded")
        .businessType("payment")
        .businessKey(paymentId)
        .aggregateId(orderId)
        .payload("amount", amount)
        .header("tenantId", MangoContextHolder.tenantId())
        .build());
```

订阅事件：

```java
@Component
public class PaymentSucceededSubscriber implements DomainEventSubscriber {
    @Override
    public String eventType() {
        return "payment.succeeded";
    }

    @Override
    public void onEvent(DomainEvent event) {
        // handler must be idempotent
    }
}
```

## 6. 配置说明

配置前缀：`mango.event`。本地自动配置类为 `DomainEventAutoConfiguration`。`mango.event.transport=redis-stream` 的 transport 与 consumer 自动装配由平台 `mango-platform-event-starter` 提供，只应在平台服务启用。

| 配置                                        | 默认值                    | 含义                                                                        |
| ------------------------------------------- | ------------------------- | --------------------------------------------------------------------------- |
| `type`                                      | `memory`                  | 事件总线类型；当前实现为内存总线。                                          |
| `transport`                                 | `none`                    | 跨进程传输方式；可配置 `none` 或 `redis-stream`。                           |
| `outbox.enabled`                            | `false`                   | 是否让 `IDomainEventPublisher` 写入 KV Outbox。关闭时直接使用内存总线发布。 |
| `outbox.worker-id`                          | `domain-event-dispatcher` | Outbox 消息 claim worker id。                                               |
| `outbox.batch-size`                         | `50`                      | 每次 claim 和投递的消息数。                                                 |
| `outbox.retry-delay-seconds`                | `60`                      | 投递失败后的重试延迟秒数。                                                  |
| `outbox.max-attempts`                       | `5`                       | 达到后消息进入最终失败状态。                                                |
| `outbox.dispatch-enabled`                   | `true`                    | 是否在当前进程启动 Outbox dispatch scheduler。                              |
| `outbox.dispatch-interval-millis`           | `1000`                    | Outbox dispatcher 固定执行间隔。                                            |
| `outbox.dispatch-initial-delay-millis`      | `1000`                    | Outbox dispatcher 首次执行延迟。                                            |
| `redis-stream.stream-name`                  | `mango:domain-event`      | Redis Stream key。                                                          |
| `redis-stream.group`                        | `mango-domain-event`      | Redis consumer group。                                                      |
| `redis-stream.consumer`                     | `domain-event-consumer`   | Redis consumer 名称。                                                       |
| `redis-stream.batch-size`                   | `50`                      | 每次消费的 Stream 消息数。                                                  |
| `redis-stream.read-timeout-millis`          | `200`                     | Redis Stream 读取超时毫秒。                                                 |
| `redis-stream.pending-idle-timeout-millis`  | `60000`                   | pending 消息可被重新 claim 的 idle 时间。                                   |
| `redis-stream.consume-enabled`              | `true`                    | 是否在当前进程启动 Redis Stream consumer scheduler。                        |
| `redis-stream.consume-interval-millis`      | `1000`                    | Stream consumer 固定执行间隔。                                              |
| `redis-stream.consume-initial-delay-millis` | `1000`                    | Stream consumer 首次执行延迟。                                              |

可靠投递示例：

```yaml
mango:
  event:
    outbox:
      enabled: true
      batch-size: 100
      max-attempts: 10
```

Redis Stream 传输示例：

```yaml
mango:
  event:
    transport: redis-stream
    outbox:
      enabled: true
    redis-stream:
      stream-name: mango:domain-event
      group: mango-domain-event
      consumer: ${spring.application.name}
```

领域事件 outbox 写入 `topic=domain-event`，dispatcher 只通过 `claimByTopic(..., OutboxTopics.DOMAIN_EVENT, ...)` 获取领域事件消息。通知、实时消息等其他 outbox topic 不会被 `domain-event-dispatcher` 消费或 ack。

`outbox.enabled=false` 是 starter 的通用默认值。Mango CLI 的 full preset 因默认提供系统事件菜单与 KV Outbox，会在生成项目的 `application.yml` 中显式设置为 `true`；custom 项目和已有项目仍按实际能力选择开启，不由 starter 隐式改变。

Redis Stream 使用 consumer group 和 pending reclaim 提供至少一次投递。消息在 `pending-idle-timeout-millis` 到期后可以被其他 consumer 重新 claim，因此业务订阅者必须以 event id 或业务幂等键去重；该能力不承诺 exactly-once。

## 7. API 与扩展

- `DomainEvent`：通用事件对象，字段包括 event id、event type、business type、business key、aggregate id、occurred at、payload、headers。
- `IDomainEventPublisher`：事件发布入口。
- `IDomainEventBus`：进程内事件总线。
- `DomainEventSubscriber`：订阅者接口，`eventType()` 返回 `*` 可订阅所有事件。
- `DomainEventHandler`：事件处理扩展契约。
- `DomainEventTransport`：跨进程传输扩展契约。
系统事件运维 API（`/system/events`）由平台 `mango-platform-event` 模块提供，对应 `SystemEventController` 和系统事件服务自动配置在平台 starter 中；本库只保留事件发布、订阅、Outbox 和本地运行时。

## 8. 数据与初始化

本模块没有独立 SQL migration、Runner 或 Initializer。可靠投递写入 `mango-infra-kv` 提供的 Outbox store；接入 outbox 前必须确认宿主应用已接入 KV/Outbox 所需存储。

## 9. 管理入口

系统事件页面和权限资源由平台 authorization/system 侧管理；`/system/events` HTTP 模块由 `mango-platform-event` 声明和上报。本模块不声明 HTTP 模块元数据，也不依赖平台授权模块。

事件对象不会自动注入租户。发布方需要把 tenant id、user id、业务幂等键等写入 headers 或 payload；订阅方必须校验租户边界，避免跨租户处理。

## 10. 快速开始

1. 定义事件类型命名规范，例如 `payment.succeeded`、`order.cancelled`。
2. 发布方通过 `IDomainEventPublisher` 发布 `DomainEvent`，写清 business key、aggregate id、tenant id 和幂等键。
3. 订阅方实现 `DomainEventSubscriber`，按 event id 或业务幂等键防重复处理。
4. 需要可靠投递时开启 outbox，并确认 KV store 可用。
6. 业务发布领域事件应使用 `IDomainEventPublisher`，不要手写无 topic 的 `OutboxMessage`。

## 11. 问题排查

- 事件没有被订阅：检查订阅者是否是 Spring Bean，`eventType()` 是否和发布事件类型一致。
- outbox 开启后没有投递：检查 `outbox.dispatch-enabled`、KV store、dispatcher 日志和 max attempts。
- domain-event worker 处理到通知或实时消息：确认已升级到 topic 隔离版本，且没有自定义 dispatcher 继续调用无 topic 的旧 claim API。
- reconsume 不能修复业务数据：它只重新投递事件，业务 handler 仍要处理数据状态和幂等。
- 多服务重复消费：订阅者必须按 event id 或业务键幂等。

## 12. 验证基线

- 内存事件契约：发布/订阅、防御性复制、通配订阅、取消订阅和失败聚合。
- Outbox 自动配置：内存 KV 的成功、重试、最终失败和系统事件运维链路。
- Redis Stream：连接真实 Redis，验证消费组、并发消费、pending 恢复与重启续投。
- 系统事件服务与 Controller 测试在平台 `mango-platform-event` 模块，使用真实 `KvOutboxStore` 验证 topic 隔离、重投约束、API 参数校验和 JSON 协议兼容。
- 新库端到端：宿主应用连接全新 MySQL，通过真实登录、HTTP API 和系统事件页面完成查询、详情及重投。

## 13. 相关文档

- [后端模块规范](../../../mango-pmo/rules/backend/05-module.md)
- [持久化规范](../../../mango-pmo/rules/backend/07-persistence.md)
- [能力说明维护规范](../../../mango-pmo/rules/08-capability-docs.md)

## 14. 补充资料

- [Mango 能力地图](../../../mango-docs/capabilities/README.md)
