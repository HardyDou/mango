# Mango Infra KV

## 1. 概览
`mango-infra-kv` 提供 Mango 统一 KV 抽象和基于 KV 的通用能力，覆盖 Memory、Redis、JDBC store，以及缓存、锁、计数器、限流、幂等、token store、ID 生成、序列化、转换和 Outbox。

## 2. 功能清单

| 能力 | 常用入口 |
|------|----------|
| 业务需要轻量 key-value 存储，并希望可在 memory、Redis、JDBC 间切换 | Maven 依赖 / starter / Java API |
| 业务方法需要用注解快速接入缓存、分布式锁、限流和幂等 | Maven 依赖 / starter / Java API |
| infra-event、realtime、内部调用 nonce 等基础设施需要共享 KV 能力 | Maven 依赖 / starter / Java API |
| 需要 Outbox store / publisher 支撑可靠投递 | Maven 依赖 / starter / Java API |


## 3. 能力边界
- 不替代业务主数据库，不适合承载强关系、复杂查询和长期业务数据。
- 不替代专业消息队列。
- 不自动保证跨租户隔离；key 设计必须包含业务域和必要上下文。
- store 创建和 capability 创建是两步，选择 Redis store 不代表自动启用缓存、锁、限流等能力。
- JDBC store 的并发写入使用 MySQL 原子 upsert；H2 测试环境需要启用 MySQL 兼容模式。

## 4. 模块入口
- `mango-infra-kv-api`：store、capability、Outbox、注解和上下文契约。
- `mango-infra-kv-core`：Memory/Redis/JDBC store、capability 实现、AOP、key namespace、Outbox store。
- `mango-infra-kv-starter`：Redis、store、capability、Outbox 自动配置。

业务模块负责 key 语义、TTL、幂等窗口、并发冲突处理和降级策略。

业务模块消费 `ICache`、`ILocker`、`ITokenStore` 等 capability 时，只依赖 API 契约并注入对应 Bean；
具体实现由宿主应用引入 `mango-infra-kv-starter` 后统一装配。Memory、Redis、JDBC 的选择发生在
`IKvStore` 层，上层 capability 会跟随所选 store，不需要业务模块再提供进程内 fallback。

## 5. 接入方式
```xml
<dependency>
    <groupId>io.mango.infra.kv</groupId>
    <artifactId>mango-infra-kv-starter</artifactId>
</dependency>
```

只使用契约：

```xml
<dependency>
    <groupId>io.mango.infra.kv</groupId>
    <artifactId>mango-infra-kv-api</artifactId>
</dependency>
```

注解示例：

```java
@Cacheable(key = "user:#{#query.tenantId}:#{#query.userId}", ttl = 300)
public UserVO getUser(UserQuery query) {
    return userRepository.find(query);
}

@Locker(key = "order:pay:#{#orderId}", ttl = 30)
public void pay(String orderId) {
    paymentService.pay(orderId);
}

@Idempotent(key = "callback:#{#request.id}", window = 600)
public void handleCallback(CallbackRequest request) {
    callbackService.handle(request);
}
```

## 6. 配置说明
主配置前缀：`mango.kv`。Redis 连接兼容前缀：`mango.redis`。

### Store

| 配置 | 默认值 | 含义 |
|------|--------|------|
| `store.type` | `auto` | store 类型：`auto`、`redis`、`jdbc`、`memory`。空值按 `auto` 处理。 |
| `provider.memory.cleanup-interval-minutes` | `1` | memory store 过期 key 清理间隔。 |
| `provider.jdbc.table-name` | `infra_kv_entry` | JDBC store 表名。 |
| `provider.jdbc.url` | 回退到 `spring.datasource.url` | JDBC URL。 |
| `provider.jdbc.username` | 回退到 `spring.datasource.username` | JDBC 用户名。 |
| `provider.jdbc.password` | 回退到 `spring.datasource.password` | JDBC 密码。 |
| `provider.jdbc.driver` | 回退到 `spring.datasource.driver-class-name` | JDBC 驱动。 |
| `provider.jdbc.cleanup.enabled` | `true` | 是否启用 JDBC 过期记录定时清理。 |
| `provider.jdbc.cleanup.interval-minutes` | `60` | 清理任务执行间隔（分钟），必须大于 0。 |
| `provider.jdbc.cleanup.batch-size` | `1000` | 每批删除行数，范围 1–5000。 |
| `provider.jdbc.cleanup.retention-minutes` | `30` | 过期后保留宽限期（分钟），0 表示到期即可清理。 |

`store.type=auto` 时，存在 `RedissonClient` 则使用 Redis，否则使用 Memory；因此 `mango.redis.enabled=false` 会让自动模式回退到 Memory。`store.type=jdbc` 需要 `JdbcTemplate`，且表结构必须存在。

JDBC store 默认启用后台过期清理：starter 使用独立 daemon 线程，按 `interval-minutes` 周期分批删除
`expire_time < 当前时间 - retention-minutes` 的记录。每批执行独立 SQL 并自动提交，不把全量清理放进一个长事务；
单轮清理会分批持续执行直到当前没有更多符合条件的记录。
清理覆盖普通 key、token、outbox、缓存和有序集合成员等所有记录。单批上限 5000，配置非法时启动失败；
清理异常会记录日志并在下一周期继续。每次清理输出 `deletedRows`、`batchSize`、`retentionMinutes`、
`elapsedMillis` 日志，关闭时等待线程结束。可通过 `provider.jdbc.cleanup.enabled=false` 关闭。

清理未复用平台 Job 模块：`mango-infra-kv` 属于基础设施层，不能反向依赖 `mango-job`，因此采用与 Memory store 一致的模块内 daemon 调度器；在多实例部署时每个实例都会执行清理，借助 `expire_time` 条件与按 id 删除保证幂等，重复执行只会产生无害的空批或少量重复扫描。

如果业务模块需要某项 capability，应同时开启 `capability.enabled` 和对应单项开关。缺少所需 Bean 时，
消费模块的构造器注入会在启动期暴露配置错误；这与 `store.type=auto` 选择 Memory 的显式自动探测不同。

### Redis

Redis 配置优先级在代码中按 `mango.dal.provider.redis.*`、`mango.redis.*`、`spring.redis.*`、默认值解析；README 中推荐统一使用 `mango.redis` 或 Spring Boot Redis 配置。

| 配置 | 默认值 | 含义 |
|------|--------|------|
| `mango.redis.enabled` | `true` | 是否启用 Mango Redis 自动配置；显式设为 `false` 时不创建 `RedissonClient`。 |
| `mango.redis.host` | `localhost` | Redis host。 |
| `mango.redis.port` | `6379` | Redis port。 |
| `mango.redis.password` | 无 | Redis 密码。 |
| `mango.redis.database` | `0` | Redis database。 |
| `mango.redis.timeout` | `3000` | 连接超时毫秒。 |
| `mango.redis.pool.max-active` | `8` | 连接池最大活跃数。 |
| `mango.redis.pool.max-idle` | `8` | 兼容 Spring Redis 配置绑定；Redisson 单节点池不提供等价的最大空闲连接项。 |
| `mango.redis.pool.min-idle` | `0` | 最小空闲连接。 |
| `mango.redis.pool.max-wait` | `-1` | 兼容 Spring Redis 配置绑定；Redisson 单节点池不提供等价的借用等待项。 |

### Key Namespace

| 配置 | 默认值 | 含义 |
|------|--------|------|
| `key.enabled` | `true` | capability 是否自动加 Mango KV namespace。 |
| `key.prefix` | `mango:kv` | namespace 根前缀。 |
| `key.env` | `default` | 环境段，建议 dev/test/prod 分开。 |
| `key.app-enabled` | `false` | 是否加入 app 段。 |
| `key.app` | `app` | app 段值。 |

最终 key 形态：`{prefix}:{env}[:{app}]:{capability}:{biz-key}`。

### Capability

所有 capability 默认关闭。先开启 `capability.enabled`，再按需打开单项。

| 配置 | 默认值 | 注册 Bean |
|------|--------|-----------|
| `capability.enabled` | `false` | 启用 capability 自动配置和 AOP。 |
| `capability.cache` | `false` | `ICache`。 |
| `capability.locker` | `false` | `ILocker` 与 owner-safe 的 `ILeaseLocker`。 |
| `capability.counter` | `false` | `ICounter`。 |
| `capability.rate-limiter` | `false` | `IRateLimiter`。 |
| `capability.idempotent` | `false` | `IIdempotent`。 |
| `capability.token-store` | `false` | `ITokenStore`。 |
| `capability.id-generator` | `false` | `IIdGenerator`。 |
| `capability.serializer` | `false` | `ISerializer`。 |
| `capability.converter` | `false` | `IConverter`。 |
| `capability.outbox` | `false` | `IOutboxStore`、`IOutboxPublisher`。 |

示例：

```yaml
mango:
  kv:
    store:
      type: redis
    key:
      prefix: mango:kv
      env: prod
      app-enabled: true
      app: mango-admin
    capability:
      enabled: true
      cache: true
      locker: true
      rate-limiter: true
      idempotent: true
      serializer: true
      converter: true
      outbox: true
  redis:
    host: redis.internal
    port: 6379
```

## 7. API 与扩展
- Store：`IKvStore`、`IKvSortedSet`。`increment` / `incrementBy` 使用固定窗口：仅首次创建计数器时设置 TTL，后续增量不续期。
- Owner-safe lease：`ILeaseLocker.tryAcquire` 每次返回带唯一 token 的 `LockLease`，`renew` 和 `release` 只在 token 仍拥有活跃租约时成功。Memory、Redis、JDBC 都在存储端原子执行获取、续租和释放；JDBC 的租期以数据库时间为准。
- 自定义 Store 若要提供 lease，必须显式实现 `ILeaseKvStore` 的三个原子操作；缺少该能力时 Resource Registry 会 fail-fast，不会退回固定值或无条件删除的旧锁语义。
- Capability：`ICache`、`ILocker`、`ILeaseLocker`、`ICounter`、`IRateLimiter`、`IIdempotent`、`ITokenStore`、`IIdGenerator`。
- 支撑：`ISerializer`、`IConverter`、`KvContext`、`KvContextContributor`。
- Outbox：`IOutboxPublisher`、`IOutboxStore`、`IOutboxDispatcher`、`OutboxMessage`、`OutboxStatus`、`OutboxTopics`。
- 注解：`@Cacheable`、`@Locker`、`@RateLimit`、`@Idempotent`。

注解字段：

- `@Cacheable(key, ttl, cacheValue)`：缓存方法返回值，默认 TTL 3600 秒。
- `@Locker(key, ttl)`：方法执行前加锁，默认 TTL 30 秒。
- `@RateLimit(key, permits)`：按 key 获取令牌，超限返回 false。
- `@Idempotent(key, window)`：执行前先标记幂等 key，默认窗口 60 秒；方法抛异常后同 key 也会被视为重复，直到窗口过期。

key 表达式支持 SpEL 模板，例如 `order:#{#orderId}`、`user:#{#req.headers['X-Tenant']}:#{#userId}`。

### Outbox 消费归属

Outbox 消息必须声明消费归属 `topic`。不同后台 worker 只 claim 自己 topic 下的消息，避免多个 outbox 场景共用 KV store 时互相抢占。

| topic | 默认 worker | 典型 event type |
|-------|-------------|-----------------|
| `domain-event` | `domain-event-dispatcher` | 业务领域事件 |
| `notice` | `notice-outbox-worker` | `notice.send` |
| `realtime` | realtime outbox dispatcher | `realtime.message.dispatch` |

自定义 dispatcher 必须使用带 topic 的 claim API：

```java
outboxStore.claimByTopic(workerId, OutboxTopics.DOMAIN_EVENT, batchSize, now);
```

旧的 `claim(workerId, batchSize, now)` 和按 `eventType` claim 的重载仅保留兼容，新增代码不要继续使用。KV outbox 内部队列按 `pending:<topic>` 隔离；历史无 topic 消息会按 event type 推断归属，`notice.send` 归为 `notice`，`realtime.message.dispatch` 归为 `realtime`，其他消息归为 `domain-event`。

## 8. 数据与初始化
Flyway 路径：`mango-infra-kv-core/src/main/resources/db/migration/kv`。

`V1__init_kv.sql` 创建 `infra_kv_entry`，包含：

- `kv_key` 唯一索引 `uk_kv_key`。
- `expire_time` 索引 `idx_kv_record_expire_time`。

JDBC store 依赖该表。Redis 和 Memory store 不需要 SQL 初始化。
启用 JDBC 清理后，`idx_kv_record_expire_time` 用于加速过期记录扫描；清理只删除已超过保留宽限期的记录，
未过期记录不受影响，重复执行幂等。

## 9. 管理入口
本模块不创建菜单和权限。租户隔离靠 key 设计、`KvContextContributor` 或业务调用方传入 tenant id 实现。不要把多租户共享 key 写成全局常量。

## 10. 快速开始
1. 选择 store：本地开发可 memory，生产优先 Redis；需要数据库持久化时使用 JDBC。
2. 按需开启 capability，不要为了“方便”一次性打开全部能力。
3. 设计 key：包含业务域、租户、用户或请求幂等键。
4. 对写接口使用幂等时，明确 mark-before 语义是否符合业务重试要求。
5. 需要可靠事件或 realtime outbox 时，同时开启 KV outbox 和对应上层模块 outbox。
6. 自定义 outbox publisher 写入 `OutboxMessage.topic`，自定义 dispatcher 使用 `claimByTopic`。

## 11. 问题排查
- 已配置 Redis 但仍是 memory：检查是否存在 `RedissonClient`，以及 `store.type` 是否为 `redis` 或 `auto`。
- 注解不生效：检查 `capability.enabled` 和对应单项开关是否开启。
- 幂等后不能重试失败请求：当前 `@Idempotent` 是执行前标记，需要业务侧按窗口过期或新 key 重试。
- JDBC store 报表不存在：执行 `db/migration/kv` 下的 Flyway migration。
- JDBC 表持续膨胀或过期数据未清理：确认 `store.type=jdbc`、`provider.jdbc.cleanup.enabled=true`，并查看 `JDBC KV expired cleanup` 日志中的删除条数与耗时。
- JDBC 清理启动失败：检查 `interval-minutes` 是否大于 0、`batch-size` 是否在 1–5000、`retention-minutes` 是否不为负数。
- Outbox 重复投递：消费者必须按 message id 或业务键幂等。
- Outbox 被非本业务 worker 处理：检查消息是否设置 `topic`，以及 worker 是否仍在使用无 topic 的旧 claim API。

## 12. 相关文档
- [后端模块规范](../../../mango-pmo/rules/backend/05-module.md)
- [持久化规范](../../../mango-pmo/rules/backend/07-persistence.md)
- [能力说明维护规范](../../../mango-pmo/rules/08-capability-docs.md)

## 13. 补充资料
- [Mango 能力地图](../../../mango-docs/capabilities/README.md)
