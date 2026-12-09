package io.mango.resource.core.sync;

import io.mango.resource.api.vo.ModuleDeploymentVO;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Reads where each Resource module is currently deployed. */
public final class ResourceModuleDeploymentRepository {

    private final JdbcTemplate jdbcTemplate;

    public ResourceModuleDeploymentRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate");
    }

    /**
     * 查询模块所在服务。
     *
     * <p>声明里的 {@code module-code} 是短名（{@code information}），而消费方按 {@code module.properties}
     * 的模块名（{@code mango-information}）调用，因此两侧先去掉 {@code mango-} 前缀再比较。</p>
     *
     * @param moduleCodes 模块名或模块编码
     * @return 模块编码到服务的映射，未登记的模块不返回
     */
    public List<ModuleDeploymentVO> findDeployments(Collection<String> moduleCodes) {
        List<String> codes = moduleCodes.stream().filter(Objects::nonNull)
                .map(ResourceModuleDeploymentRepository::normalizeModuleCode)
                .filter(code -> !code.isEmpty()).distinct().toList();
        if (codes.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(",", java.util.Collections.nCopies(codes.size(), "?"));
        // FINALIZED 优先：同一模块可能有历史服务残留，以完成同步的那一行服务为准。
        List<ModuleDeploymentVO> finalized = jdbcTemplate.query("""
                SELECT DISTINCT module_code, service_code FROM resource_module_receipt
                 WHERE module_code IN (%s) AND state = 'FINALIZED'
                """.formatted(placeholders),
                (rs, rowNum) -> new ModuleDeploymentVO(rs.getString(1), rs.getString(2)), codes.toArray());
        Set<String> resolved = new LinkedHashSet<>();
        List<ModuleDeploymentVO> result = new ArrayList<>();
        for (ModuleDeploymentVO deployment : finalized) {
            if (resolved.add(deployment.getModuleCode())) {
                result.add(deployment);
            }
        }
        List<String> remaining = codes.stream().filter(code -> !resolved.contains(code)).toList();
        if (remaining.isEmpty()) {
            return result;
        }
        String remainingPlaceholders = String.join(",", java.util.Collections.nCopies(remaining.size(), "?"));
        List<ModuleDeploymentVO> registered = jdbcTemplate.query("""
                SELECT DISTINCT module_code, service_code FROM resource_registry
                 WHERE module_code IN (%s) AND service_code IS NOT NULL AND service_code <> ''
                """.formatted(remainingPlaceholders),
                (rs, rowNum) -> new ModuleDeploymentVO(rs.getString(1), rs.getString(2)), remaining.toArray());
        for (ModuleDeploymentVO deployment : registered) {
            if (resolved.add(deployment.getModuleCode())) {
                result.add(deployment);
            }
        }
        return result;
    }

    private static String normalizeModuleCode(String moduleCode) {
        String trimmed = moduleCode == null ? "" : moduleCode.trim();
        return trimmed.startsWith("mango-") ? trimmed.substring("mango-".length()) : trimmed;
    }
}
