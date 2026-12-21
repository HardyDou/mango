package io.mango.infra.event.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.mango.infra.event.api.DomainEvent;
import io.mango.infra.event.api.IDomainEventPublisher;
import io.mango.infra.event.core.memory.InMemoryDomainEventBus;
import io.mango.infra.event.core.outbox.OutboxDomainEventPublisher;
import io.mango.infra.event.core.redis.RedisStreamDomainEventTransport;
import io.mango.infra.event.core.transport.TransportDomainEventDispatcher;
import io.mango.infra.kv.api.IOutboxDispatcher;
import io.mango.infra.kv.api.IOutboxStore;
import io.mango.infra.kv.api.OutboxStatus;
import io.mango.infra.kv.core.outbox.KvOutboxPublisher;
import io.mango.infra.kv.core.outbox.KvOutboxStore;
import io.mango.infra.kv.core.redis.RedisKvStore;
import io.mango.infra.kv.core.support.KvKeyNormalizer;
import io.mango.infra.kv.core.support.PrefixedKvStore;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.Redisson;
import org.redisson.api.RStream;
import org.redisson.api.RedissonClient;
import org.redisson.api.StreamMessageId;
import org.redisson.config.Config;
import org.redisson.config.SingleServerConfig;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Real Redis Stream integration test for domain event transport.
 * Requires Redis running on localhost:6379 (or MANGO_TEST_REDIS_ADDRESS); optional credentials via
 * MANGO_TEST_REDIS_USERNAME / MANGO_TEST_REDIS_PASSWORD.
 */
class RedisStreamDomainEventTransportIntegrationTest {

    private static final String KEY_PREFIX = "mango:test:domain-event:" + System.currentTimeMillis();
    private static final String KV_ENV = "event-" + System.currentTimeMillis();
    private static final String KV_KEY_PATTERN = "mango:" + KV_ENV + ":*";
    private static final String STREAM_NAME = KEY_PREFIX + ":stream";
    private static final String GROUP = KEY_PREFIX + ":group";
    private static final String CONSUMER = KEY_PREFIX + ":consumer";
    private static final Duration READ_TIMEOUT = Duration.ofMillis(100);
    private static final Duration PENDING_IDLE_TIMEOUT = Duration.ofMillis(1);
    private static final String REDIS_ADDRESS = System.getenv()
            .getOrDefault("MANGO_TEST_REDIS_ADDRESS", "redis://localhost:6379");
    private static final String REDIS_USERNAME = System.getenv("MANGO_TEST_REDIS_USERNAME");
    private static final String REDIS_PASSWORD = System.getenv("MANGO_TEST_REDIS_PASSWORD");

    private static RedissonClient redisson;
    private static ObjectMapper objectMapper;

    @BeforeAll
    static void beforeAll() {
        assumeTrue(redisAvailable(), "Redis is not available at " + REDIS_ADDRESS);
        Config config = redisConfig(2, 8);
        redisson = Redisson.create(config);
        objectMapper = JsonMapper.builder()
                .findAndAddModules()
                .build();
    }

    @AfterAll
    static void afterAll() {
        if (redisson != null) {
            redisson.getKeys().deleteByPattern(KEY_PREFIX + "*");
            redisson.getKeys().deleteByPattern(KV_KEY_PATTERN);
            redisson.shutdown();
        }
    }

    @BeforeEach
    void setUp() {
        redisson.getKeys().deleteByPattern(KEY_PREFIX + "*");
        redisson.getKeys().deleteByPattern(KV_KEY_PATTERN);
    }

    @Test
    void publishAndConsumeOnce_shouldDeliverThroughRealRedisStreamAndAck() {
        InMemoryDomainEventBus eventBus = new InMemoryDomainEventBus();
        List<DomainEvent> handled = new ArrayList<>();
        eventBus.subscribe("issue137.real.redis-stream", handled::add);

        RedisStreamDomainEventTransport transport = new RedisStreamDomainEventTransport(
                redisson,
                eventBus,
                objectMapper,
                STREAM_NAME,
                GROUP,
                CONSUMER,
                10,
                READ_TIMEOUT,
                PENDING_IDLE_TIMEOUT);

        DomainEvent event = DomainEvent.builder()
                .eventType("issue137.real.redis-stream")
                .businessType("ISSUE")
                .businessKey("ISSUE-137-REDIS-STREAM")
                .aggregateId("137")
                .payload("source", "real-redis")
                .header("tenantId", "1")
                .build();

        transport.publish(event);

        RStream<String, String> stream = redisson.getStream(STREAM_NAME);
        assertThat(stream.size()).isEqualTo(1);

        int consumed = transport.consumeOnce();

        assertThat(consumed).isEqualTo(1);
        assertThat(handled).hasSize(1);
        assertThat(handled.get(0).getEventId()).isEqualTo(event.getEventId());
        assertThat(handled.get(0).getBusinessKey()).isEqualTo("ISSUE-137-REDIS-STREAM");
        assertThat(handled.get(0).getPayload()).containsEntry("source", "real-redis");
        assertThat(handled.get(0).getHeaders()).containsEntry("tenantId", "1");
        assertThat(stream.listPending(GROUP, StreamMessageId.MIN, StreamMessageId.MAX, 10)).isEmpty();
    }

    @Test
    void outboxRelay_shouldPublishToRealRedisStreamAndBroadcastToServiceGroups() {
        IOutboxStore outboxStore = redisOutboxStore();
        IDomainEventPublisher publisher = new OutboxDomainEventPublisher(new KvOutboxPublisher(outboxStore));

        InMemoryDomainEventBus paymentBus = new InMemoryDomainEventBus();
        InMemoryDomainEventBus noticeBus = new InMemoryDomainEventBus();
        List<DomainEvent> paymentHandled = new ArrayList<>();
        List<DomainEvent> noticeHandled = new ArrayList<>();
        paymentBus.subscribe("workflow.process.completed", paymentHandled::add);
        noticeBus.subscribe("workflow.process.completed", noticeHandled::add);

        RedisStreamDomainEventTransport relayTransport = transport(new InMemoryDomainEventBus(), "relay", "publisher");
        IOutboxDispatcher dispatcher = new TransportDomainEventDispatcher(
                outboxStore,
                relayTransport,
                Clock.systemUTC(),
                "issue-137-relay",
                10,
                0,
                3);
        RedisStreamDomainEventTransport paymentTransport = transport(paymentBus, "payment-service", "payment-instance-a");
        RedisStreamDomainEventTransport noticeTransport = transport(noticeBus, "notice-service", "notice-instance-a");

        DomainEvent event = DomainEvent.builder()
                .eventType("workflow.process.completed")
                .businessType("PAYMENT_REFUND_APPROVAL")
                .businessKey("REFUND-ISSUE-137")
                .aggregateId("workflow-137")
                .payload("approved", true)
                .header("tenantId", "1")
                .build();

        publisher.publish(event);

        assertThat(dispatcher.dispatchOnce()).isEqualTo(1);
        assertThat(outboxStore.findById(event.getEventId()).getStatus()).isEqualTo(OutboxStatus.SUCCESS);
        assertThat(redisson.getStream(STREAM_NAME).size()).isEqualTo(1);

        assertThat(paymentTransport.consumeOnce()).isEqualTo(1);
        assertThat(noticeTransport.consumeOnce()).isEqualTo(1);

        assertThat(paymentHandled).hasSize(1);
        assertThat(noticeHandled).hasSize(1);
        assertThat(paymentHandled.get(0).getEventId()).isEqualTo(event.getEventId());
        assertThat(noticeHandled.get(0).getEventId()).isEqualTo(event.getEventId());
        assertThat(paymentHandled.get(0).getBusinessType()).isEqualTo("PAYMENT_REFUND_APPROVAL");
        assertThat(noticeHandled.get(0).getBusinessKey()).isEqualTo("REFUND-ISSUE-137");
    }

    @Test
    void sameServiceGroup_shouldCompeteAndDeliverOneEventOnlyOnce() {
        InMemoryDomainEventBus firstBus = new InMemoryDomainEventBus();
        InMemoryDomainEventBus secondBus = new InMemoryDomainEventBus();
        List<DomainEvent> firstHandled = new ArrayList<>();
        List<DomainEvent> secondHandled = new ArrayList<>();
        firstBus.subscribe("issue137.same-group", firstHandled::add);
        secondBus.subscribe("issue137.same-group", secondHandled::add);

        RedisStreamDomainEventTransport firstConsumer = transport(firstBus, "payment-service", "payment-instance-a");
        RedisStreamDomainEventTransport secondConsumer = transport(secondBus, "payment-service", "payment-instance-b");

        DomainEvent event = DomainEvent.builder()
                .eventType("issue137.same-group")
                .businessType("ISSUE")
                .businessKey("ISSUE-137-SAME-GROUP")
                .aggregateId("137")
                .build();
        transport(new InMemoryDomainEventBus(), "relay", "publisher").publish(event);

        int firstCount = firstConsumer.consumeOnce();
        int secondCount = secondConsumer.consumeOnce();

        assertThat(firstCount + secondCount).isEqualTo(1);
        assertThat(firstHandled.size() + secondHandled.size()).isEqualTo(1);
        assertThat(redisson.getStream(STREAM_NAME)
                .listPending(groupName("payment-service"), StreamMessageId.MIN, StreamMessageId.MAX, 10)).isEmpty();
    }

    @Test
    void consumeOnce_shouldClaimIdlePendingMessageAndAckAfterRecovery() {
        InMemoryDomainEventBus failingBus = new InMemoryDomainEventBus();
        failingBus.subscribe("issue137.pending-recovery", ignored -> {
            throw new IllegalStateException("consumer crashed before ack");
        });
        RedisStreamDomainEventTransport failingConsumer = transport(failingBus, "payment-service", "payment-instance-a");

        DomainEvent event = DomainEvent.builder()
                .eventType("issue137.pending-recovery")
                .businessType("ISSUE")
                .businessKey("ISSUE-137-PENDING")
                .aggregateId("137")
                .build();
        transport(new InMemoryDomainEventBus(), "relay", "publisher").publish(event);

        assertThatThrownBy(failingConsumer::consumeOnce)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("consumer crashed before ack");
        assertThat(redisson.getStream(STREAM_NAME)
                .listPending(groupName("payment-service"), StreamMessageId.MIN, StreamMessageId.MAX, 10)).hasSize(1);

        InMemoryDomainEventBus recoveredBus = new InMemoryDomainEventBus();
        List<DomainEvent> recovered = new ArrayList<>();
        recoveredBus.subscribe("issue137.pending-recovery", recovered::add);
        RedisStreamDomainEventTransport recoveredConsumer = transport(recoveredBus, "payment-service", "payment-instance-b");

        awaitPendingIdleTimeout();
        assertThat(recoveredConsumer.consumeOnce()).isEqualTo(1);
        assertThat(recovered).hasSize(1);
        assertThat(recovered.get(0).getEventId()).isEqualTo(event.getEventId());
        assertThat(redisson.getStream(STREAM_NAME)
                .listPending(groupName("payment-service"), StreamMessageId.MIN, StreamMessageId.MAX, 10)).isEmpty();
    }

    @Test
    void microservicesWithMultipleInstances_shouldBroadcastAcrossServicesAndCompeteWithinService() {
        InMemoryDomainEventBus paymentFirstBus = new InMemoryDomainEventBus();
        InMemoryDomainEventBus paymentSecondBus = new InMemoryDomainEventBus();
        InMemoryDomainEventBus noticeFirstBus = new InMemoryDomainEventBus();
        InMemoryDomainEventBus noticeSecondBus = new InMemoryDomainEventBus();
        List<DomainEvent> paymentFirstHandled = new ArrayList<>();
        List<DomainEvent> paymentSecondHandled = new ArrayList<>();
        List<DomainEvent> noticeFirstHandled = new ArrayList<>();
        List<DomainEvent> noticeSecondHandled = new ArrayList<>();
        paymentFirstBus.subscribe("workflow.process.rejected", paymentFirstHandled::add);
        paymentSecondBus.subscribe("workflow.process.rejected", paymentSecondHandled::add);
        noticeFirstBus.subscribe("workflow.process.rejected", noticeFirstHandled::add);
        noticeSecondBus.subscribe("workflow.process.rejected", noticeSecondHandled::add);

        RedisStreamDomainEventTransport paymentFirst = transport(
                paymentFirstBus, "payment-service", "payment-instance-a");
        RedisStreamDomainEventTransport paymentSecond = transport(
                paymentSecondBus, "payment-service", "payment-instance-b");
        RedisStreamDomainEventTransport noticeFirst = transport(
                noticeFirstBus, "notice-service", "notice-instance-a");
        RedisStreamDomainEventTransport noticeSecond = transport(
                noticeSecondBus, "notice-service", "notice-instance-b");

        DomainEvent event = DomainEvent.builder()
                .eventType("workflow.process.rejected")
                .businessType("PAYMENT_REFUND_APPROVAL")
                .businessKey("REFUND-ISSUE-137-MULTI")
                .aggregateId("workflow-137-multi")
                .build();
        transport(new InMemoryDomainEventBus(), "relay", "publisher").publish(event);

        int paymentCount = paymentFirst.consumeOnce() + paymentSecond.consumeOnce();
        int noticeCount = noticeFirst.consumeOnce() + noticeSecond.consumeOnce();

        assertThat(paymentCount).isEqualTo(1);
        assertThat(noticeCount).isEqualTo(1);
        assertThat(paymentFirstHandled.size() + paymentSecondHandled.size()).isEqualTo(1);
        assertThat(noticeFirstHandled.size() + noticeSecondHandled.size()).isEqualTo(1);
        assertThat(redisson.getStream(STREAM_NAME)
                .listPending(groupName("payment-service"), StreamMessageId.MIN, StreamMessageId.MAX, 10)).isEmpty();
        assertThat(redisson.getStream(STREAM_NAME)
                .listPending(groupName("notice-service"), StreamMessageId.MIN, StreamMessageId.MAX, 10)).isEmpty();
    }

    @Test
    void restartedConsumerClient_shouldClaimPendingMessageAndContinueDelivery() {
        RedissonClient crashedClient = newRedisClient();
        try {
            InMemoryDomainEventBus failingBus = new InMemoryDomainEventBus();
            failingBus.subscribe("issue137.restart-recovery", ignored -> {
                throw new IllegalStateException("consumer process stopped before ack");
            });
            RedisStreamDomainEventTransport crashedConsumer = transport(
                    crashedClient,
                    failingBus,
                    "payment-service",
                    "payment-instance-a");

            DomainEvent event = DomainEvent.builder()
                    .eventType("issue137.restart-recovery")
                    .businessType("ISSUE")
                    .businessKey("ISSUE-137-RESTART")
                    .aggregateId("137")
                    .build();
            transport(new InMemoryDomainEventBus(), "relay", "publisher").publish(event);

            assertThatThrownBy(crashedConsumer::consumeOnce)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("consumer process stopped before ack");
            assertThat(redisson.getStream(STREAM_NAME)
                    .listPending(groupName("payment-service"), StreamMessageId.MIN, StreamMessageId.MAX, 10)).hasSize(1);
        } finally {
            crashedClient.shutdown();
        }

        RedissonClient restartedClient = newRedisClient();
        try {
            InMemoryDomainEventBus restartedBus = new InMemoryDomainEventBus();
            List<DomainEvent> restartedHandled = new ArrayList<>();
            restartedBus.subscribe("issue137.restart-recovery", restartedHandled::add);
            RedisStreamDomainEventTransport restartedConsumer = transport(
                    restartedClient,
                    restartedBus,
                    "payment-service",
                    "payment-instance-b");

            awaitPendingIdleTimeout();
            assertThat(restartedConsumer.consumeOnce()).isEqualTo(1);
            assertThat(restartedHandled).hasSize(1);
            assertThat(restartedHandled.get(0).getBusinessKey()).isEqualTo("ISSUE-137-RESTART");
            assertThat(redisson.getStream(STREAM_NAME)
                    .listPending(groupName("payment-service"), StreamMessageId.MIN, StreamMessageId.MAX, 10)).isEmpty();
        } finally {
            restartedClient.shutdown();
        }
    }

    @Test
    void concurrentConsumersBeforePendingTimeout_shouldCompeteWithoutConcurrentDuplicate() throws Exception {
        int consumerCount = 2;
        AtomicInteger handled = new AtomicInteger();
        List<RedisStreamDomainEventTransport> consumers = IntStream.range(0, consumerCount)
                .mapToObj(index -> {
                    InMemoryDomainEventBus eventBus = new InMemoryDomainEventBus();
                    eventBus.subscribe("event.concurrent.once", ignored -> handled.incrementAndGet());
                    return transport(
                            redisson,
                            eventBus,
                            "concurrent-service",
                            "instance-" + index,
                            Duration.ofMinutes(1));
                })
                .toList();

        DomainEvent event = DomainEvent.builder()
                .eventType("event.concurrent.once")
                .businessType("EVENT_TEST")
                .businessKey("EVENT-CONCURRENT-ONCE")
                .aggregateId("concurrent-1")
                .build();
        transport(new InMemoryDomainEventBus(), "relay", "concurrent-publisher").publish(event);

        ExecutorService executor = Executors.newFixedThreadPool(consumerCount);
        CountDownLatch ready = new CountDownLatch(consumerCount);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> results = consumers.stream()
                    .map(consumer -> executor.submit(() -> {
                        ready.countDown();
                        start.await();
                        return consumer.consumeOnce();
                    }))
                    .toList();
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            int consumed = 0;
            for (Future<Integer> result : results) {
                consumed += result.get(5, TimeUnit.SECONDS);
            }

            assertThat(consumed).isEqualTo(1);
            assertThat(handled.get()).isEqualTo(1);
            assertThat(redisson.getStream(STREAM_NAME)
                    .listPending(groupName("concurrent-service"), StreamMessageId.MIN, StreamMessageId.MAX, 10))
                    .isEmpty();
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    private RedisStreamDomainEventTransport transport(InMemoryDomainEventBus eventBus, String group, String consumer) {
        return transport(redisson, eventBus, group, consumer);
    }

    private RedisStreamDomainEventTransport transport(
            RedissonClient client,
            InMemoryDomainEventBus eventBus,
            String group,
            String consumer) {
        return transport(client, eventBus, group, consumer, PENDING_IDLE_TIMEOUT);
    }

    private RedisStreamDomainEventTransport transport(
            RedissonClient client,
            InMemoryDomainEventBus eventBus,
            String group,
            String consumer,
            Duration pendingIdleTimeout) {
        return new RedisStreamDomainEventTransport(
                client,
                eventBus,
                objectMapper,
                STREAM_NAME,
                KEY_PREFIX + ":" + group,
                KEY_PREFIX + ":" + consumer,
                10,
                READ_TIMEOUT,
                pendingIdleTimeout);
    }

    private static RedissonClient newRedisClient() {
        return Redisson.create(redisConfig(1, 4));
    }

    private IOutboxStore redisOutboxStore() {
        RedisKvStore redisKvStore = new RedisKvStore(redisson);
        KvKeyNormalizer normalizer = new KvKeyNormalizer(true, "mango", KV_ENV, false, null);
        PrefixedKvStore outboxStore = new PrefixedKvStore(redisKvStore, normalizer, KvKeyNormalizer.OUTBOX);
        return new KvOutboxStore(outboxStore, objectMapper);
    }

    private String groupName(String group) {
        return KEY_PREFIX + ":" + group;
    }

    private void awaitPendingIdleTimeout() {
        try {
            Thread.sleep(PENDING_IDLE_TIMEOUT.plusMillis(5).toMillis());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for Redis pending idle timeout", ex);
        }
    }

    private static Config redisConfig(int minIdle, int poolSize) {
        Config config = new Config();
        SingleServerConfig server = config.useSingleServer()
                .setAddress(REDIS_ADDRESS)
                .setDatabase(0)
                .setConnectTimeout(5000)
                .setTimeout(3000)
                .setConnectionMinimumIdleSize(minIdle)
                .setConnectionPoolSize(poolSize);
        if (REDIS_USERNAME != null && !REDIS_USERNAME.isBlank()) {
            server.setUsername(REDIS_USERNAME);
        }
        if (REDIS_PASSWORD != null && !REDIS_PASSWORD.isEmpty()) {
            server.setPassword(REDIS_PASSWORD);
        }
        return config;
    }

    private static boolean redisAvailable() {
        URI uri = URI.create(REDIS_ADDRESS);
        int port = uri.getPort() > 0 ? uri.getPort() : 6379;
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(uri.getHost(), port), 300);
            socket.setSoTimeout(300);
            socket.getOutputStream().write("PING\r\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            socket.getOutputStream().flush();
            byte[] response = new byte[64];
            int length = socket.getInputStream().read(response);
            String reply = length > 0
                    ? new String(response, 0, length, java.nio.charset.StandardCharsets.US_ASCII)
                    : "";
            if (reply.startsWith("+PONG")) {
                return true;
            }
            if (!reply.startsWith("-NOAUTH") && !reply.startsWith("-WRONGPASS")) {
                return false;
            }
        } catch (IOException e) {
            return false;
        }
        boolean hasCredentials = (REDIS_USERNAME != null && !REDIS_USERNAME.isBlank())
                || (REDIS_PASSWORD != null && !REDIS_PASSWORD.isEmpty());
        if (!hasCredentials) {
            return false;
        }
        try {
            Redisson.create(redisConfig(1, 2)).shutdown();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
