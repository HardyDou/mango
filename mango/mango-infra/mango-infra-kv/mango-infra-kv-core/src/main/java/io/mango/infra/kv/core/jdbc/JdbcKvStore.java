package io.mango.infra.kv.core.jdbc;

import cn.hutool.core.lang.Snowflake;
import cn.hutool.core.util.IdUtil;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.mango.common.result.Require;
import io.mango.infra.kv.api.IKvSortedSet;
import io.mango.infra.kv.api.ILeaseKvStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * JDBC KV store backed by atomic upsert statements supported by MySQL and H2 MySQL mode.
 */
public class JdbcKvStore implements ILeaseKvStore, IKvSortedSet {

    public static final String DEFAULT_TABLE_NAME = "infra_kv_entry";

    public static final int MAX_CLEANUP_BATCH_SIZE = 5000;

    private static final String SORTED_SET_MEMBER_SEPARATOR = ":member:";
    private static final String SQL_ACTIVE_WHERE = " WHERE kv_key = ? AND expire_time > ?";
    private static final String SQL_ACTIVE_PREFIX_WHERE = " WHERE kv_key LIKE ? AND expire_time > ?";
    private static final String SQL_DECIMAL_SCORE = "CAST(kv_value AS DECIMAL(30, 10))";
    private static final String SQL_SIGNED_VALUE = "CAST(kv_value AS SIGNED)";

    private static final Pattern TABLE_NAME_PATTERN = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    private static final Snowflake ID_GENERATOR = IdUtil.getSnowflake();
    private final JdbcTemplate jdbcTemplate;
    private final String tableName;

    public JdbcKvStore(JdbcTemplate jdbcTemplate) {
        this(jdbcTemplate, DEFAULT_TABLE_NAME);
    }

    @SuppressFBWarnings(value = "EI_EXPOSE_REP2",
            justification = "JdbcTemplate is a shared thread-safe Spring infrastructure dependency")
    public JdbcKvStore(JdbcTemplate jdbcTemplate, String tableName) {
        this.jdbcTemplate = jdbcTemplate;
        this.tableName = normalizeTableName(tableName);
    }

    /**
     * 分批删除早于保留宽限期的过期记录。
     *
     * <p>每批执行独立 SQL 并自动提交，不把全量清理包入长事务；单轮会分批删除直到当前没有更多符合条件的记录。
     *
     * @param retention 过期后保留宽限期，不能为负数
     * @param batchSize 单批删除行数，范围 1 到 {@value #MAX_CLEANUP_BATCH_SIZE}
     * @return 删除的总行数
     */
    public int cleanupExpired(Duration retention, int batchSize) {
        Require.notNull(retention, "retention cannot be null");
        Require.isTrue(!retention.isNegative(), "retention cannot be negative");
        Require.positive(batchSize, "batchSize must be positive");
        Require.isTrue(batchSize <= MAX_CLEANUP_BATCH_SIZE,
                "batchSize cannot exceed " + MAX_CLEANUP_BATCH_SIZE);
        LocalDateTime cutoff = now().minus(retention);
        int totalDeleted = 0;
        while (true) {
            int deleted = cleanupExpiredBatch(cutoff, batchSize);
            totalDeleted += deleted;
            if (deleted < batchSize) {
                return totalDeleted;
            }
        }
    }

    private int cleanupExpiredBatch(LocalDateTime cutoff, int batchSize) {
        List<Long> ids = jdbcTemplate.query(
                sqlSelectExpiredIds(batchSize),
                (rs, rowNum) -> rs.getLong("id"),
                cutoff);
        if (ids.isEmpty()) {
            return 0;
        }
        List<Object> args = new ArrayList<>(ids.size() + 1);
        args.addAll(ids);
        args.add(cutoff);
        return jdbcTemplate.update(sqlDeleteExpiredByIds(ids.size()), args.toArray());
    }

    @Override
    @Transactional
    public boolean setIfAbsent(String key, String value, long expireSeconds) {
        validateKey(key);
        if (expireSeconds <= 0) {
            return putNonPositiveTtl(key);
        }
        LocalDateTime currentTime = now();
        LocalDateTime expireTime = currentTime.plusSeconds(expireSeconds);
        long candidateId = nextId();
        jdbcTemplate.update(sqlUpsertIfExpired(), candidateId, key, value, expireTime,
                currentTime, currentTime, currentTime);
        return findIdByKey(key).filter(id -> id == candidateId).isPresent();
    }

    @Override
    @Transactional
    public void set(String key, String value, long expireSeconds) {
        validateKey(key);
        if (expireSeconds <= 0) {
            putNonPositiveTtl(key);
            return;
        }
        LocalDateTime currentTime = now();
        upsertValue(key, value, currentTime.plusSeconds(expireSeconds));
    }

    @Override
    public boolean put(String key, String value, long expireSeconds) {
        return setIfAbsent(key, value, expireSeconds);
    }

    @Override
    public String get(String key) {
        validateKey(key);
        LocalDateTime currentTime = now();
        return findActiveValue(key, currentTime).orElse(null);
    }

    @Override
    @Transactional
    public long incrementBy(String key, long delta, long windowSeconds) {
        validateKey(key);
        Require.positive(windowSeconds, "windowSeconds must be positive, was: " + windowSeconds);
        LocalDateTime currentTime = now();
        LocalDateTime expireTime = currentTime.plusSeconds(windowSeconds);
        upsertIncrement(key, delta, expireTime, currentTime);
        return findLatestActiveValue(key, currentTime).map(Long::parseLong).orElse(0L);
    }

    @Override
    public long increment(String key, long windowSeconds) {
        return incrementBy(key, 1, windowSeconds);
    }

    @Override
    public void delete(String key) {
        validateKey(key);
        deleteByKey(key);
    }

    @Override
    @Transactional
    public boolean deleteIfValue(String key, String expectedValue) {
        validateKey(key);
        Objects.requireNonNull(expectedValue, "expectedValue cannot be null");
        return jdbcTemplate.update(
                sqlDeleteIfValue(),
                key,
                expectedValue,
                expectedValue,
                now()) > 0;
    }

    @Override
    @Transactional
    public boolean tryAcquireLease(String key, String token, long ttlSeconds) {
        validateKey(key);
        Objects.requireNonNull(token, "token cannot be null");
        Require.positive(ttlSeconds, "ttlSeconds must be positive");
        long candidateId = nextId();
        jdbcTemplate.update(sqlAcquireLease(), candidateId, key, token, ttlSeconds);
        return findIdByKey(key).filter(id -> id == candidateId).isPresent();
    }

    @Override
    @Transactional
    public boolean renewLease(String key, String token, long ttlSeconds) {
        validateKey(key);
        Objects.requireNonNull(token, "token cannot be null");
        Require.positive(ttlSeconds, "ttlSeconds must be positive");
        return jdbcTemplate.update(sqlRenewLease(), ttlSeconds, key, token) > 0;
    }

    @Override
    @Transactional
    public boolean releaseLease(String key, String token) {
        validateKey(key);
        Objects.requireNonNull(token, "token cannot be null");
        return jdbcTemplate.update(sqlReleaseLease(), key, token) > 0;
    }

    @Override
    public boolean exists(String key) {
        validateKey(key);
        LocalDateTime currentTime = now();
        return countActiveByKey(key, currentTime) > 0;
    }

    @Override
    public void add(String key, String member, double score, long ttlSeconds) {
        validateKey(key);
        validateKey(member);
        set(sortedSetMemberKey(key, member), String.valueOf(score), ttlSeconds);
    }

    @Override
    public void remove(String key, String member) {
        validateKey(key);
        validateKey(member);
        delete(sortedSetMemberKey(key, member));
    }

    @Override
    public Collection<String> rangeByScore(String key, double minScore, double maxScore, int limit) {
        validateKey(key);
        String keyPrefix = sortedSetMemberPrefix(key);
        LocalDateTime currentTime = now();
        return findSortedSetMembersByScore(keyPrefix, minScore, maxScore, limit, currentTime);
    }

    @Override
    public long removeByScore(String key, double minScore, double maxScore) {
        validateKey(key);
        String keyPrefix = sortedSetMemberPrefix(key);
        LocalDateTime currentTime = now();
        return deleteSortedSetMembersByScore(keyPrefix, minScore, maxScore, currentTime);
    }

    @Override
    public long size(String key) {
        validateKey(key);
        String keyPrefix = sortedSetMemberPrefix(key);
        LocalDateTime currentTime = now();
        return countActiveByPrefix(keyPrefix, currentTime);
    }

    private String sortedSetMemberKey(String key, String member) {
        return sortedSetMemberPrefix(key) + member;
    }

    private String sortedSetMemberPrefix(String key) {
        return key + SORTED_SET_MEMBER_SEPARATOR;
    }

    private String sortedSetMemberFromKey(String keyPrefix, String key) {
        return key.substring(keyPrefix.length());
    }

    private void validateKey(String key) {
        Require.notBlank(key, "key cannot be null or blank");
    }

    private java.util.Optional<String> findActiveValue(String key, LocalDateTime currentTime) {
        return jdbcTemplate.query(
                sqlSelectActiveValue(),
                (rs, rowNum) -> rs.getString("kv_value"),
                key, currentTime)
            .stream()
            .findFirst();
    }

    private java.util.Optional<String> findLatestActiveValue(String key, LocalDateTime currentTime) {
        return jdbcTemplate.query(
                sqlSelectLatestActiveValue(),
                (rs, rowNum) -> rs.getString("kv_value"),
                key, currentTime)
            .stream()
            .findFirst();
    }

    private java.util.Optional<Long> findIdByKey(String key) {
        return jdbcTemplate.query(
                sqlSelectIdByKey(),
                (rs, rowNum) -> rs.getLong("id"),
                key)
            .stream()
            .findFirst();
    }

    private void upsertValue(String key, String value, LocalDateTime expireTime) {
        jdbcTemplate.update(sqlUpsertValue(), nextId(), key, value, expireTime);
    }

    private void insertValue(String key, String value, LocalDateTime expireTime) {
        jdbcTemplate.update(sqlInsertValue(), nextId(), key, value, expireTime);
    }

    private void upsertIncrement(String key, long delta, LocalDateTime expireTime, LocalDateTime currentTime) {
        jdbcTemplate.update(sqlUpsertIncrement(), nextId(), key, delta, expireTime,
                currentTime, delta, delta, currentTime);
    }

    private void deleteByKey(String key) {
        jdbcTemplate.update(sqlDeleteByKey(), key);
    }

    private long countActiveByKey(String key, LocalDateTime currentTime) {
        Long count = jdbcTemplate.queryForObject(sqlCountActiveByKey(), Long.class, key, currentTime);
        return nullToZero(count);
    }

    private long countActiveByPrefix(String keyPrefix, LocalDateTime currentTime) {
        Long count = jdbcTemplate.queryForObject(
                sqlCountActiveByPrefix(), Long.class, likePrefix(keyPrefix), currentTime);
        return nullToZero(count);
    }

    private long nullToZero(Long value) {
        if (value == null) {
            return 0L;
        }
        return value;
    }

    private Collection<String> findSortedSetMembersByScore(String keyPrefix,
                                                           double minScore,
                                                           double maxScore,
                                                           int limit,
                                                           LocalDateTime currentTime) {
        ScoreRangeSql scoreRangeSql = scoreRangeSql(minScore, maxScore);
        List<Object> args = new ArrayList<>();
        args.add(likePrefix(keyPrefix));
        args.add(currentTime);
        args.addAll(scoreRangeSql.args());
        return jdbcTemplate.query(
            sqlSelectSortedSetMembersByScore(scoreRangeSql.whereSql(), limit),
            (rs, rowNum) -> sortedSetMemberFromKey(keyPrefix, rs.getString("kv_key")),
            args.toArray());
    }

    private long deleteSortedSetMembersByScore(String keyPrefix,
                                               double minScore,
                                               double maxScore,
                                               LocalDateTime currentTime) {
        ScoreRangeSql scoreRangeSql = scoreRangeSql(minScore, maxScore);
        List<Object> args = new ArrayList<>();
        args.add(likePrefix(keyPrefix));
        args.add(currentTime);
        args.addAll(scoreRangeSql.args());
        return jdbcTemplate.update(
            sqlDeleteSortedSetMembersByScore(scoreRangeSql.whereSql()),
            args.toArray());
    }

    private LocalDateTime now() {
        return LocalDateTime.now();
    }

    private String likePrefix(String keyPrefix) {
        return keyPrefix + "%";
    }

    private String sqlSelectExpiredIds(int limit) {
        return "SELECT id FROM " + tableName
                + " WHERE expire_time < ? ORDER BY expire_time, id LIMIT " + limit;
    }

    private String sqlDeleteExpiredByIds(int idCount) {
        String placeholders = String.join(", ", Collections.nCopies(idCount, "?"));
        return "DELETE FROM " + tableName + " WHERE id IN (" + placeholders + ") AND expire_time < ?";
    }

    private String sqlSelectActiveValue() {
        return "SELECT kv_value FROM " + tableName + SQL_ACTIVE_WHERE;
    }

    private String sqlSelectLatestActiveValue() {
        return sqlSelectActiveValue() + " ORDER BY create_time DESC LIMIT 1";
    }

    private String sqlInsertValue() {
        return "INSERT INTO " + tableName + " (id, kv_key, kv_value, expire_time) VALUES (?, ?, ?, ?)";
    }

    private String sqlDeleteByKey() {
        return "DELETE FROM " + tableName + " WHERE kv_key = ?";
    }

    private String sqlDeleteIfValue() {
        return "DELETE FROM " + tableName
                + " WHERE kv_key = ? AND (kv_value = ? OR (kv_value IS NULL AND ? IS NULL)) AND expire_time > ?";
    }

    private String sqlAcquireLease() {
        return "INSERT INTO " + tableName
                + " (id, kv_key, kv_value, expire_time)"
                + " VALUES (?, ?, ?, TIMESTAMPADD(SECOND, ?, CURRENT_TIMESTAMP))"
                + " ON DUPLICATE KEY UPDATE"
                + " id = CASE WHEN expire_time <= CURRENT_TIMESTAMP THEN VALUES(id) ELSE id END,"
                + " kv_value = CASE WHEN expire_time <= CURRENT_TIMESTAMP THEN VALUES(kv_value) ELSE kv_value END,"
                + " expire_time = CASE WHEN expire_time <= CURRENT_TIMESTAMP THEN VALUES(expire_time) ELSE expire_time END";
    }

    private String sqlRenewLease() {
        return "UPDATE " + tableName
                + " SET expire_time = TIMESTAMPADD(SECOND, ?, CURRENT_TIMESTAMP)"
                + " WHERE kv_key = ? AND kv_value = ? AND expire_time > CURRENT_TIMESTAMP";
    }

    private String sqlReleaseLease() {
        return "DELETE FROM " + tableName
                + " WHERE kv_key = ? AND kv_value = ? AND expire_time > CURRENT_TIMESTAMP";
    }

    private String sqlSelectIdByKey() {
        return "SELECT id FROM " + tableName + " WHERE kv_key = ? FOR UPDATE";
    }

    private String sqlUpsertValue() {
        return sqlInsertValue()
            + " ON DUPLICATE KEY UPDATE kv_value = VALUES(kv_value), expire_time = VALUES(expire_time)";
    }

    private String sqlUpsertIfExpired() {
        return sqlInsertValue()
            + " ON DUPLICATE KEY UPDATE"
            + " id = CASE WHEN expire_time <= ? THEN VALUES(id) ELSE id END,"
            + " kv_value = CASE WHEN expire_time <= ? THEN VALUES(kv_value) ELSE kv_value END,"
            + " expire_time = CASE WHEN expire_time <= ? THEN VALUES(expire_time) ELSE expire_time END";
    }

    private String sqlUpsertIncrement() {
        return sqlInsertValue()
            + " ON DUPLICATE KEY UPDATE kv_value = CASE WHEN expire_time > ? THEN "
            + SQL_SIGNED_VALUE + " + ? ELSE ? END,"
            + " expire_time = CASE WHEN expire_time > ? THEN expire_time ELSE VALUES(expire_time) END";
    }

    private String sqlCountActiveByKey() {
        return "SELECT COUNT(*) FROM " + tableName + SQL_ACTIVE_WHERE;
    }

    private String sqlCountActiveByPrefix() {
        return "SELECT COUNT(*) FROM " + tableName + SQL_ACTIVE_PREFIX_WHERE;
    }

    private String sqlSelectSortedSetMembersByScore(String scoreWhereSql, int limit) {
        String limitSql = "";
        if (limit > 0) {
            limitSql = " LIMIT " + limit;
        }
        return "SELECT kv_key FROM " + tableName
            + SQL_ACTIVE_PREFIX_WHERE
            + scoreWhereSql
            + " ORDER BY " + SQL_DECIMAL_SCORE + " ASC, kv_key ASC"
            + limitSql;
    }

    private String sqlDeleteSortedSetMembersByScore(String scoreWhereSql) {
        return "DELETE FROM " + tableName
            + SQL_ACTIVE_PREFIX_WHERE
            + scoreWhereSql;
    }

    private ScoreRangeSql scoreRangeSql(double minScore, double maxScore) {
        Require.isTrue(!Double.isNaN(minScore), "minScore cannot be NaN");
        Require.isTrue(!Double.isNaN(maxScore), "maxScore cannot be NaN");
        Require.isTrue(minScore <= maxScore, "minScore cannot be greater than maxScore");
        StringBuilder whereSql = new StringBuilder();
        List<Object> args = new ArrayList<>();
        if (minScore != Double.NEGATIVE_INFINITY) {
            whereSql.append(" AND ").append(SQL_DECIMAL_SCORE).append(" >= ?");
            args.add(minScore);
        }
        if (maxScore != Double.POSITIVE_INFINITY) {
            whereSql.append(" AND ").append(SQL_DECIMAL_SCORE).append(" <= ?");
            args.add(maxScore);
        }
        return new ScoreRangeSql(whereSql.toString(), args);
    }

    private long nextId() {
        return ID_GENERATOR.nextId();
    }

    private String normalizeTableName(String configuredTableName) {
        String candidate = DEFAULT_TABLE_NAME;
        if (configuredTableName != null && !configuredTableName.isBlank()) {
            candidate = configuredTableName.trim();
        }
        Require.isTrue(TABLE_NAME_PATTERN.matcher(candidate).matches(),
                "tableName must match [A-Za-z_][A-Za-z0-9_]*");
        return candidate;
    }

    private record ScoreRangeSql(String whereSql, List<Object> args) {
    }
}
