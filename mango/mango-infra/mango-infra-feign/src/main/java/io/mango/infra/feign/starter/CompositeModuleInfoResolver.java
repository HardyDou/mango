package io.mango.infra.feign.starter;

import io.mango.infra.module.api.ModuleInfo;
import io.mango.infra.module.api.ModuleInfoResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 按优先级合并多个模块寻址来源：注册中心/资源中心等动态来源优先，部署配置兜底。
 * <p>
 * 动态来源不可用（注册中心没实例、资源中心不可达）时，只要部署配置里有该模块就能继续寻址，
 * 不会退化成「服务名 = 模块名」去撞 LoadBalancer。
 */
public final class CompositeModuleInfoResolver implements ModuleInfoResolver {

    private static final Logger LOG = LoggerFactory.getLogger(CompositeModuleInfoResolver.class);

    private final List<ModuleInfoResolver> delegates;

    private final ConfiguredModuleInfoResolver configured;

    private final Set<String> configuredFallbacks = ConcurrentHashMap.newKeySet();

    public CompositeModuleInfoResolver(List<ModuleInfoResolver> delegates, ConfiguredModuleInfoResolver configured) {
        this.delegates = delegates == null ? List.of() : List.copyOf(delegates);
        this.configured = configured;
    }

    @Override
    public Optional<ModuleInfo> resolve(String moduleName) {
        for (ModuleInfoResolver delegate : delegates) {
            try {
                Optional<ModuleInfo> resolved = delegate.resolve(moduleName);
                if (resolved.isPresent()) {
                    return resolved;
                }
            } catch (RuntimeException e) {
                LOG.debug("Mango module resolution delegate failed: module={}, resolver={}, reason={}",
                        moduleName, delegate.getClass().getSimpleName(), e.toString());
            }
        }
        if (configured == null) {
            return Optional.empty();
        }
        Optional<ModuleInfo> fallback = configured.resolve(moduleName);
        if (fallback.isPresent() && configuredFallbacks.add(moduleName)) {
            LOG.warn("Mango module {} resolved from deployment configuration instead of service discovery; "
                    + "declare it in the serving instance metadata (mango-modules) so it follows the service", moduleName);
        }
        return fallback;
    }
}
