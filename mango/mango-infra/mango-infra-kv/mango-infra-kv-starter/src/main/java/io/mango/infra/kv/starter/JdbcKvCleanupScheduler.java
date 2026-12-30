package io.mango.infra.kv.starter;

import io.mango.common.result.Require;
import io.mango.infra.kv.core.jdbc.JdbcKvStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 定时分批清理 JDBC KV 表中的过期记录。
 */
public class JdbcKvCleanupScheduler implements AutoCloseable {

    private static final Logger LOGGER = LoggerFactory.getLogger(JdbcKvCleanupScheduler.class);
    private static final long TERMINATION_TIMEOUT_SECONDS = 5L;

    private final JdbcKvStore jdbcKvStore;
    private final int batchSize;
    private final long retentionMinutes;
    private final ScheduledExecutorService executor;

    public JdbcKvCleanupScheduler(JdbcKvStore jdbcKvStore, KvStoreProperties.Jdbc.Cleanup cleanup) {
        this.jdbcKvStore = Require.nonNull(jdbcKvStore, "jdbcKvStore cannot be null");
        Require.notNull(cleanup, "cleanup cannot be null");
        Require.positive(cleanup.getIntervalMinutes(), "cleanup intervalMinutes must be positive");
        Require.positive(cleanup.getBatchSize(), "cleanup batchSize must be positive");
        Require.isTrue(cleanup.getBatchSize() <= JdbcKvStore.MAX_CLEANUP_BATCH_SIZE,
                "cleanup batchSize cannot exceed " + JdbcKvStore.MAX_CLEANUP_BATCH_SIZE);
        Require.isTrue(cleanup.getRetentionMinutes() >= 0, "cleanup retentionMinutes cannot be negative");
        this.batchSize = cleanup.getBatchSize();
        this.retentionMinutes = cleanup.getRetentionMinutes();
        this.executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "kv-jdbc-cleaner");
            thread.setDaemon(true);
            return thread;
        });
        this.executor.scheduleAtFixedRate(this::scheduledCleanup,
                cleanup.getIntervalMinutes(), cleanup.getIntervalMinutes(), TimeUnit.MINUTES);
        LOGGER.info("JDBC KV expired cleanup scheduled: intervalMinutes={}, batchSize={}, retentionMinutes={}",
                cleanup.getIntervalMinutes(), batchSize, retentionMinutes);
    }

    int cleanupOnce() {
        return jdbcKvStore.cleanupExpired(Duration.ofMinutes(retentionMinutes), batchSize);
    }

    private void scheduledCleanup() {
        long startNanos = System.nanoTime();
        try {
            int deleted = cleanupOnce();
            long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
            LOGGER.info("JDBC KV expired cleanup completed: deletedRows={}, batchSize={}, retentionMinutes={}, elapsedMillis={}",
                    deleted, batchSize, retentionMinutes, elapsedMillis);
        } catch (RuntimeException e) {
            LOGGER.warn("JDBC KV expired cleanup failed: batchSize={}, retentionMinutes={}",
                    batchSize, retentionMinutes, e);
        }
    }

    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(TERMINATION_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
