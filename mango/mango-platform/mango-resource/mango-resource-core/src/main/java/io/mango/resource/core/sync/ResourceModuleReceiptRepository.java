package io.mango.resource.core.sync;

import io.mango.resource.api.enums.ResourceApplyMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Objects;

/** Persists the last successfully installed complete state of each Resource module. */
public final class ResourceModuleReceiptRepository {

    private static final Logger LOG = LoggerFactory.getLogger(ResourceModuleReceiptRepository.class);

    private final JdbcTemplate jdbcTemplate;

    public ResourceModuleReceiptRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
    }

    public boolean isSatisfied(String environmentKey, String appCode, String serviceCode,
                               String moduleCode, String moduleHash, ResourceApplyMode applyMode) {
        String requiredState = applyMode == ResourceApplyMode.FINALIZE ? "FINALIZED" : "EXPANDED";
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM resource_module_receipt
                 WHERE environment_key = ? AND app_code = ? AND service_code = ? AND module_code = ?
                   AND module_hash = ?
                   AND (state = 'FINALIZED' OR state = ?)
                """, Integer.class, environmentKey, appCode, serviceCode, moduleCode, moduleHash, requiredState);
        return count != null && count == 1;
    }

    /**
     * 这个库里已经装好的模块（可能由另一个服务写入）。微服务拓扑下依赖模块不一定出现在本次负载里。
     */
    public java.util.Set<String> registeredModuleCodes() {
        return new java.util.HashSet<>(jdbcTemplate.queryForList(
                "SELECT DISTINCT module_code FROM resource_module_receipt", String.class));
    }

    public void recordSuccess(String environmentKey, String appCode, String serviceCode,
                              String moduleCode, String moduleHash, long generation,
                              String manifestFingerprint, ResourceApplyMode applyMode, int declarationCount) {
        String state = applyMode == ResourceApplyMode.FINALIZE ? "FINALIZED" : "EXPANDED";
        warnOnConflictingProvider(environmentKey, appCode, serviceCode, moduleCode);
        int updated = jdbcTemplate.update("""
                UPDATE resource_module_receipt
                   SET module_hash = ?, generation = ?, manifest_fingerprint = ?, state = ?,
                       declaration_count = ?, updated_at = CURRENT_TIMESTAMP
                 WHERE environment_key = ? AND app_code = ? AND service_code = ? AND module_code = ?
                """, moduleHash, generation, manifestFingerprint, state, declarationCount,
                environmentKey, appCode, serviceCode, moduleCode);
        if (updated == 0) {
            jdbcTemplate.update("""
                    INSERT INTO resource_module_receipt
                    (environment_key, app_code, service_code, module_code, module_hash, generation,
                     manifest_fingerprint, state, declaration_count)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, environmentKey, appCode, serviceCode, moduleCode, moduleHash, generation,
                    manifestFingerprint, state, declarationCount);
        }
    }

    /**
     * 同一模块被多个应用登记成「由我提供」时，模块地址解析会在它们之间摇摆（网关可能把平台接口解析到业务应用）。
     * 这里在写入前点名冲突，便于在启动日志里发现。
     */
    private void warnOnConflictingProvider(String environmentKey, String appCode, String serviceCode,
                                           String moduleCode) {
        List<String> otherProviders = jdbcTemplate.queryForList("""
                SELECT DISTINCT app_code FROM resource_module_receipt
                 WHERE environment_key = ? AND module_code = ? AND app_code <> ? AND state = 'FINALIZED'
                """, String.class, environmentKey, moduleCode, appCode);
        if (!otherProviders.isEmpty()) {
            LOG.warn("Resource module claimed by multiple applications: module={}, app={}, service={}, "
                            + "alsoProvidedBy={}. Cross-process calls resolve to whichever receipt the lookup "
                            + "query returns first; keep only the real owner.",
                    moduleCode, appCode, serviceCode, otherProviders);
        }
    }
}
