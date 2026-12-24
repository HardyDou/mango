package io.mango.platform.event.starter;

import io.mango.infra.event.starter.DomainEventAutoConfiguration;
import io.mango.infra.event.starter.DomainEventTransportScheduler;
import io.mango.infra.kv.api.IOutboxDispatcher;
import io.mango.infra.kv.api.IOutboxStore;
import io.mango.infra.kv.starter.KvStoreAutoConfiguration;
import io.mango.infra.kv.starter.OutboxAutoConfiguration;
import io.mango.platform.event.core.event.ISystemEventService;
import io.mango.platform.event.starter.event.SystemEventController;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.redisson.api.RStream;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlatformEventAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PlatformEventAutoConfiguration.class))
            .withBean(IOutboxStore.class, () -> Mockito.mock(IOutboxStore.class));

    @Test
    void systemEventBeansAreAbsentWhenOutboxIsDisabled() {
        contextRunner.run(context -> assertThat(context)
                .hasNotFailed()
                .doesNotHaveBean(ISystemEventService.class)
                .doesNotHaveBean(SystemEventController.class));
    }

    @Test
    void systemEventBeansAreRegisteredWhenOutboxIsEnabled() {
        contextRunner.withPropertyValues("mango.event.outbox.enabled=true")
                .run(context -> assertThat(context)
                        .hasNotFailed()
                        .hasSingleBean(ISystemEventService.class)
                        .hasSingleBean(SystemEventController.class));
    }

    @Test
    void redisStreamTransportBeansAreRegisteredWhenPlatformEnablesTransport() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        KvStoreAutoConfiguration.class,
                        OutboxAutoConfiguration.class,
                        DomainEventAutoConfiguration.class,
                        PlatformEventAutoConfiguration.class))
                .withPropertyValues(
                        "mango.kv.capability.enabled=true",
                        "mango.kv.capability.outbox=true",
                        "mango.event.outbox.enabled=true",
                        "mango.event.transport=redis-stream",
                        "mango.event.redis-stream.stream-name=mango:test:domain-event",
                        "mango.event.redis-stream.group=mango-test-domain-event",
                        "mango.event.redis-stream.consumer=mango-test-consumer")
                .withBean(RedissonClient.class, () -> {
                    RedissonClient redissonClient = mock(RedissonClient.class);
                    RStream<String, String> stream = mock(RStream.class);
                    when(redissonClient.<String, String>getStream(anyString(), any())).thenReturn(stream);
                    return redissonClient;
                })
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(io.mango.infra.event.core.transport.DomainEventTransport.class);
                    assertThat(context).hasSingleBean(DomainEventTransportScheduler.class);
                    assertThat(context).hasSingleBean(IOutboxDispatcher.class);
                });
    }
}
