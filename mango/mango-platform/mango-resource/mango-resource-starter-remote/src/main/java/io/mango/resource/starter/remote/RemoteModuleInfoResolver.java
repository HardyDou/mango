package io.mango.resource.starter.remote;

import io.mango.infra.module.api.ModuleInfo;
import io.mango.infra.module.api.ModuleInfoResolver;
import io.mango.resource.api.vo.ModuleDeploymentVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 先查本进程模块清单，再按 TTL 向资源注册中心查询模块所在服务。
 *
 * <p>中心不可用时只回落本进程结果，不抛错：资源服务故障不应放大成全局调用失败。</p>
 */
public class RemoteModuleInfoResolver implements ModuleInfoResolver {

    private static final Logger log = LoggerFactory.getLogger(RemoteModuleInfoResolver.class);
    private static final String SOURCE = "resource-center";

    private final ModuleInfoResolver localResolver;
    private final ModuleDeploymentClient deploymentClient;
    private final Duration ttl;
    private final Map<String, CachedResolution> cache = new ConcurrentHashMap<>();

    public RemoteModuleInfoResolver(ModuleInfoResolver localResolver, ModuleDeploymentClient deploymentClient,
                                    Duration ttl) {
        this.localResolver = localResolver;
        this.deploymentClient = deploymentClient;
        this.ttl = ttl == null || ttl.isNegative() || ttl.isZero() ? Duration.ofMinutes(1) : ttl;
    }

    @Override
    public Optional<ModuleInfo> resolve(String moduleName) {
        if (moduleName == null || moduleName.isBlank()) {
            return Optional.empty();
        }
        String moduleCode = moduleName.trim();
        Optional<ModuleInfo> local = localResolver.resolve(moduleCode);
        if (local.isPresent()) {
            return local;
        }
        CachedResolution cached = cache.get(moduleCode);
        if (cached != null && cached.expiresAt().isAfter(Instant.now())) {
            return cached.value();
        }
        Optional<ModuleInfo> resolved = queryCenter(moduleCode);
        cache.put(moduleCode, new CachedResolution(resolved, Instant.now().plus(ttl)));
        return resolved;
    }

    private Optional<ModuleInfo> queryCenter(String moduleCode) {
        try {
            List<ModuleDeploymentVO> deployments = deploymentClient.findDeployments(List.of(moduleCode));
            return deployments.stream()
                    .filter(deployment -> normalizeModuleCode(moduleCode)
                            .equals(normalizeModuleCode(deployment.getModuleCode())))
                    .map(deployment -> deployment.getServiceCode())
                    .filter(serviceCode -> serviceCode != null && !serviceCode.isBlank())
                    .findFirst()
                    .map(serviceCode -> new ModuleInfo(moduleCode, serviceCode, "", "/", SOURCE));
        } catch (RuntimeException exception) {
            log.warn("Module deployment lookup failed, falling back to local registry: module={}, reason={}",
                    moduleCode, exception.getMessage());
            return Optional.empty();
        }
    }

    /** 声明侧用短名（information），模块清单用带前缀的名字（mango-information）。 */
    private static String normalizeModuleCode(String moduleCode) {
        String trimmed = moduleCode == null ? "" : moduleCode.trim();
        return trimmed.startsWith("mango-") ? trimmed.substring("mango-".length()) : trimmed;
    }

    /** 清空缓存，供配置刷新或测试使用。 */
    public void clearCache() {
        cache.clear();
    }

    private record CachedResolution(Optional<ModuleInfo> value, Instant expiresAt) {
    }
}
