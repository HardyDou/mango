package io.mango.platform.event.starter;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.mango.infra.event.api.IDomainEventBus;
import io.mango.infra.event.core.redis.RedisStreamDomainEventTransport;
import io.mango.infra.event.core.transport.DomainEventTransport;
import io.mango.infra.event.core.transport.TransportDomainEventDispatcher;
import io.mango.infra.event.starter.DomainEventAutoConfiguration;
import io.mango.infra.event.starter.DomainEventProperties;
import io.mango.infra.event.starter.DomainEventTransportScheduler;
import io.mango.infra.kv.api.IOutboxDispatcher;
import io.mango.infra.kv.api.IOutboxStore;
import io.mango.platform.event.core.event.ISystemEventService;
import io.mango.platform.event.core.event.SystemEventService;
import io.mango.platform.event.starter.event.SystemEventController;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.time.Clock;
import java.time.Duration;

/**
 * 平台事件运输与系统事件运维自动配置。
 */
@AutoConfiguration(after = DomainEventAutoConfiguration.class)
@EnableConfigurationProperties(DomainEventProperties.class)
@ConditionalOnClass(IDomainEventBus.class)
public class PlatformEventAutoConfiguration {

    private static final int AWAIT_TERMINATION_SECONDS = 10;

    @Bean
    @ConditionalOnProperty(prefix = "mango.event", name = "transport", havingValue = "redis-stream")
    @ConditionalOnMissingBean
    public DomainEventTransport redisStreamDomainEventTransport(
            RedissonClient redissonClient,
            IDomainEventBus eventBus,
            ObjectMapper objectMapper,
            DomainEventProperties properties) {
        DomainEventProperties.RedisStream redisStream = properties.getRedisStream();
        return new RedisStreamDomainEventTransport(
                redissonClient,
                eventBus,
                objectMapper,
                redisStream.getStreamName(),
                redisStream.getGroup(),
                redisStream.getConsumer(),
                redisStream.getBatchSize(),
                Duration.ofMillis(redisStream.getReadTimeoutMillis()),
                Duration.ofMillis(redisStream.getPendingIdleTimeoutMillis()));
    }

    @Bean("domainEventOutboxDispatcher")
    @ConditionalOnExpression("${mango.event.outbox.enabled:false} && '${mango.event.transport:none}' == 'redis-stream'")
    @ConditionalOnMissingBean(name = "domainEventOutboxDispatcher")
    public IOutboxDispatcher transportDomainEventOutboxDispatcher(
            IOutboxStore outboxStore,
            DomainEventTransport transport,
            DomainEventProperties properties) {
        DomainEventProperties.Outbox outbox = properties.getOutbox();
        return new TransportDomainEventDispatcher(
                outboxStore,
                transport,
                Clock.systemUTC(),
                outbox.getWorkerId(),
                outbox.getBatchSize(),
                outbox.getRetryDelaySeconds(),
                outbox.getMaxAttempts());
    }

    @Bean
    @ConditionalOnMissingBean(name = "domainEventTransportTaskScheduler")
    @ConditionalOnExpression("'${mango.event.transport:none}' == 'redis-stream'")
    public TaskScheduler domainEventTransportTaskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("mango-event-transport-");
        scheduler.setWaitForTasksToCompleteOnShutdown(true);
        scheduler.setAwaitTerminationSeconds(AWAIT_TERMINATION_SECONDS);
        scheduler.initialize();
        return scheduler;
    }

    @Bean
    @ConditionalOnExpression("'${mango.event.transport:none}' == 'redis-stream' && ${mango.event.redis-stream.consume-enabled:true}")
    @ConditionalOnMissingBean
    public DomainEventTransportScheduler domainEventTransportScheduler(
            DomainEventTransport transport,
            TaskScheduler domainEventTransportTaskScheduler,
            DomainEventProperties properties) {
        DomainEventProperties.RedisStream redisStream = properties.getRedisStream();
        return new DomainEventTransportScheduler(
                transport,
                domainEventTransportTaskScheduler,
                redisStream.getConsumeIntervalMillis(),
                redisStream.getConsumeInitialDelayMillis());
    }

    @Bean
    @ConditionalOnProperty(prefix = "mango.event.outbox", name = "enabled", havingValue = "true")
    @ConditionalOnMissingBean(ISystemEventService.class)
    public ISystemEventService systemEventService(IOutboxStore outboxStore) {
        return new SystemEventService(outboxStore, Clock.systemUTC());
    }

    @Bean
    @ConditionalOnProperty(prefix = "mango.event.outbox", name = "enabled", havingValue = "true")
    @ConditionalOnMissingBean
    public SystemEventController systemEventController(ISystemEventService systemEventService) {
        return new SystemEventController(systemEventService);
    }
}
