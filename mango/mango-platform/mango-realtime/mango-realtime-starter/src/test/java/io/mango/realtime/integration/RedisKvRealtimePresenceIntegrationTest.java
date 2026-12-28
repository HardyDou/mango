package io.mango.realtime.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.mango.infra.kv.api.IKvStore;
import io.mango.infra.kv.core.redis.RedisKvStore;
import io.mango.realtime.api.dto.RealtimeOutboundMessage;
import io.mango.realtime.api.dto.RealtimeTarget;
import io.mango.realtime.core.outbound.IRealtimeOutboundForwardService;
import io.mango.realtime.core.outbound.RealtimeProtocolSender;
import io.mango.realtime.core.outbound.RealtimePublishService;
import io.mango.realtime.core.presence.RealtimeNode;
import io.mango.realtime.core.presence.RealtimePresence;
import io.mango.realtime.starter.presence.KvRealtimePresenceService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.redisson.config.SingleServerConfig;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Real Redis integration tests for realtime presence routing.
 * Requires Redis running on localhost:6379 (or MANGO_TEST_REDIS_ADDRESS); optional credentials via
 * MANGO_TEST_REDIS_USERNAME / MANGO_TEST_REDIS_PASSWORD.
 */
class RedisKvRealtimePresenceIntegrationTest {

    private static final String KEY_PREFIX = "rt:presence:" + System.currentTimeMillis();
    private static final String REDIS_ADDRESS = System.getenv()
            .getOrDefault("MANGO_TEST_REDIS_ADDRESS", "redis://localhost:6379");
    private static final String REDIS_USERNAME = System.getenv("MANGO_TEST_REDIS_USERNAME");
    private static final String REDIS_PASSWORD = System.getenv("MANGO_TEST_REDIS_PASSWORD");

    private static RedissonClient redisson;
    private static IKvStore kvStore;
    private static ObjectMapper objectMapper;

    @BeforeAll
    static void beforeAll() {
        assumeTrue(redisAvailable(), "Redis is not available at " + REDIS_ADDRESS);
        Config config = redisConfig();
        redisson = Redisson.create(config);
        kvStore = new RedisKvStore(redisson);
        objectMapper = JsonMapper.builder()
                .findAndAddModules()
                .build();
    }

    @AfterAll
    static void afterAll() {
        if (redisson != null) {
            redisson.shutdown();
        }
    }

    @BeforeEach
    void setUp() {
        redisson.getKeys().deleteByPattern(KEY_PREFIX + "*");
    }

    @Test
    void onlineFindAndOffline_managePresenceRoutesInRedis() throws Exception {
        try (KvRealtimePresenceService presenceService = new KvRealtimePresenceService(
                kvStore,
                (RedisKvStore) kvStore,
                objectMapper,
                KEY_PREFIX,
                30)) {
            RealtimePresence wsA = RealtimePresence.of(
                    "session-a",
                    "tenant-a",
                    1001L,
                    "client-a",
                    "websocket",
                    new RealtimeNode("node-a", "svc-a", "/", "/_realtime/messages/outbound"));
            RealtimePresence sseB = RealtimePresence.of(
                    "session-b",
                    "tenant-a",
                    1002L,
                    "client-b",
                    "sse",
                    new RealtimeNode("node-b", "svc-b", "/app", "/_realtime/messages/outbound"));

            presenceService.online(wsA);
            presenceService.online(sseB);

            assertThat(presenceService.findByUser(1001L))
                    .extracting(RealtimePresence::sessionId)
                    .containsExactly("session-a");
            assertThat(presenceService.findByTenant("tenant-a"))
                    .extracting(RealtimePresence::sessionId)
                    .containsExactlyInAnyOrder("session-a", "session-b");
            assertThat(presenceService.findAll())
                    .extracting(RealtimePresence::routeKey)
                    .containsExactlyInAnyOrder(wsA.routeKey(), sseB.routeKey());

            presenceService.offline("session-a");

            assertThat(presenceService.findByUser(1001L)).isEmpty();
            assertThat(presenceService.findByTenant("tenant-a"))
                    .extracting(RealtimePresence::sessionId)
                    .containsExactly("session-b");
        }
    }

    @Test
    void refresher_keepsLocalPresenceAliveBeforeTtlExpires() throws Exception {
        try (KvRealtimePresenceService presenceService = new KvRealtimePresenceService(
                kvStore,
                (RedisKvStore) kvStore,
                objectMapper,
                KEY_PREFIX,
                9)) {
            RealtimePresence presence = RealtimePresence.of(
                    "session-refresh",
                    "tenant-refresh",
                    3001L,
                    "client-refresh",
                    "websocket",
                    new RealtimeNode("node-refresh", "svc-refresh", "/", "/_realtime/messages/outbound"));

            presenceService.online(presence);
            Thread.sleep(Duration.ofSeconds(6).toMillis());

            assertThat(presenceService.findByUser(3001L))
                    .extracting(RealtimePresence::sessionId)
                    .containsExactly("session-refresh");
        }
    }

    @Test
    void publish_usesRedisPresenceToForwardOnlyRemoteNodes() throws Exception {
        try (KvRealtimePresenceService presenceService = new KvRealtimePresenceService(
                kvStore,
                (RedisKvStore) kvStore,
                objectMapper,
                KEY_PREFIX,
                30)) {
            RealtimeNode localNode = new RealtimeNode("node-local", "svc-local", "/", "/_realtime/messages/outbound");
            RealtimePresence localPresence = RealtimePresence.of(
                    "session-local",
                    "tenant-a",
                    2001L,
                    "client-local",
                    "websocket",
                    localNode);
            RealtimePresence remotePresence = RealtimePresence.of(
                    "session-remote",
                    "tenant-a",
                    2001L,
                    "client-remote",
                    "sse",
                    new RealtimeNode("node-remote", "svc-remote", "/rt", "/_realtime/messages/outbound"));

            presenceService.online(localPresence);
            presenceService.online(remotePresence);

            RecordingProtocolSender protocolSender = new RecordingProtocolSender();
            RecordingOutboundForwardService forwardService = new RecordingOutboundForwardService();
            RealtimePublishService publishService = new RealtimePublishService(
                    List.of(protocolSender),
                    presenceService,
                    forwardService,
                    localNode);

            RealtimeOutboundMessage message = RealtimeOutboundMessage.toUser(2001L, "task.done", "ok");
            publishService.publish(message);

            assertThat(protocolSender.userMessages)
                    .extracting(RealtimeOutboundMessage::type)
                    .containsExactly("done");
            assertThat(forwardService.forwardedMessages)
                    .extracting(RealtimeOutboundMessage::type)
                    .containsExactly("done");
            assertThat(forwardService.forwardedPresences)
                    .extracting(RealtimePresence::instanceId)
                    .containsExactly("node-remote");
        }
    }

    @Test
    void publish_usesGroupPresenceToForwardOnlyRemoteGroupMembers() throws Exception {
        try (KvRealtimePresenceService presenceService = new KvRealtimePresenceService(
                kvStore,
                (RedisKvStore) kvStore,
                objectMapper,
                KEY_PREFIX,
                30)) {
            RealtimeNode localNode = new RealtimeNode("node-local", "svc-local", "/", "/_realtime/messages/outbound");
            RealtimePresence localPresence = RealtimePresence.of(
                    "session-local-group",
                    "tenant-a",
                    2001L,
                    "client-local",
                    "websocket",
                    localNode);
            RealtimePresence remotePresence = RealtimePresence.of(
                    "session-remote-group",
                    "tenant-a",
                    2002L,
                    "client-remote",
                    "sse",
                    new RealtimeNode("node-remote", "svc-remote", "/rt", "/_realtime/messages/outbound"));

            presenceService.online(localPresence);
            presenceService.online(remotePresence);
            presenceService.joinGroup("session-local-group", "tenant-a", "room-001");
            presenceService.joinGroup("session-remote-group", "tenant-a", "room-001");

            RecordingProtocolSender protocolSender = new RecordingProtocolSender();
            RecordingOutboundForwardService forwardService = new RecordingOutboundForwardService();
            RealtimePublishService publishService = new RealtimePublishService(
                    List.of(protocolSender),
                    presenceService,
                    forwardService,
                    localNode);

            RealtimeOutboundMessage message = new RealtimeOutboundMessage(
                    null,
                    "1.0",
                    null,
                    null,
                    io.mango.realtime.api.dto.RealtimeContext.of("tenant-a", null),
                    RealtimeTarget.group("room-001"),
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null);
            publishService.publish(message);

            assertThat(protocolSender.groupMessages)
                    .extracting(RealtimeOutboundMessage::resolvedTarget)
                    .extracting(RealtimeTarget::id)
                    .containsExactly("room-001");
            assertThat(forwardService.forwardedPresences)
                    .extracting(RealtimePresence::instanceId)
                    .containsExactly("node-remote");
        }
    }

    private static final class RecordingProtocolSender implements RealtimeProtocolSender {

        private final List<RealtimeOutboundMessage> userMessages = new ArrayList<>();
        private final List<RealtimeOutboundMessage> groupMessages = new ArrayList<>();

        @Override
        public String protocol() {
            return "recording";
        }

        @Override
        public void sendToUser(Long userId, RealtimeOutboundMessage envelope) {
            userMessages.add(envelope);
        }

        @Override
        public void sendToClient(String tenantId, String clientId, RealtimeOutboundMessage envelope) {
        }

        @Override
        public void sendToConnection(String connectionId, RealtimeOutboundMessage envelope) {
        }

        @Override
        public void sendToGroup(String tenantId, String groupId, RealtimeOutboundMessage envelope) {
            groupMessages.add(envelope);
        }

        @Override
        public void sendToTenant(String tenantId, RealtimeOutboundMessage envelope) {
        }

        @Override
        public void broadcast(RealtimeOutboundMessage envelope) {
        }
    }

    private static final class RecordingOutboundForwardService implements IRealtimeOutboundForwardService {

        private final List<RealtimePresence> forwardedPresences = new ArrayList<>();
        private final List<RealtimeOutboundMessage> forwardedMessages = new ArrayList<>();

        @Override
        public void forward(Collection<RealtimePresence> presences, RealtimeOutboundMessage message) {
            forwardedPresences.addAll(presences);
            forwardedMessages.add(message);
        }
    }

    private static Config redisConfig() {
        Config config = new Config();
        SingleServerConfig server = config.useSingleServer()
                .setAddress(REDIS_ADDRESS)
                .setDatabase(0)
                .setConnectTimeout(5000)
                .setTimeout(3000)
                .setConnectionMinimumIdleSize(2)
                .setConnectionPoolSize(8);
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
            Redisson.create(redisConfig()).shutdown();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
