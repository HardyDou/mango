package io.mango.infra.feign.starter;

import io.mango.infra.module.api.ModuleInfo;
import io.mango.infra.module.api.ModuleInfoResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 按优先级合并多个模块寻址来源：注册中心/资源中心等动态来源优先，部署配置兜底。
 * <p>
 * 动态来源不可用（注册中心没实例、资源中心不可达）时，只要部署配置里有该模块就能继续寻址，
 * 不会退化成「服务名 = 模块名」去撞 LoadBalancer。
 * <p>
 * 多个来源给出不同服务时以先出现的为准（注册中心 &gt; 部署配置 &gt; 资源中心收执），并告警；
 * {@code mango.microservice.strict=true} 时直接失败，避免「配置写错了但服务照跑」。
 */
public final class CompositeModuleInfoResolver implements ModuleInfoResolver {

    private static final Logger LOG = LoggerFactory.getLogger(CompositeModuleInfoResolver.class);

    private final List<ModuleInfoResolver> delegates;

    private final ConfiguredModuleInfoResolver configured;

    private final Set<String> configuredFallbacks = ConcurrentHashMap.newKeySet();

    private final Set<String> reportedConflicts = ConcurrentHashMap.newKeySet();

    private final boolean strict;

    public CompositeModuleInfoResolver(List<ModuleInfoResolver> delegates, ConfiguredModuleInfoResolver configured) {
        this(delegates, configured, false);
    }

    public CompositeModuleInfoResolver(List<ModuleInfoResolver> delegates, ConfiguredModuleInfoResolver configured,
                                       boolean strict) {
        this.delegates = delegates == null ? List.of() : List.copyOf(delegates);
        this.configured = configured;
        this.strict = strict;
    }

    @Override
    public Optional<ModuleInfo> resolve(String moduleName) {
        List<ModuleInfo> answers = new ArrayList<>(delegates.size());
        for (ModuleInfoResolver delegate : delegates) {
            try {
                delegate.resolve(moduleName).ifPresent(answers::add);
            } catch (RuntimeException e) {
                LOG.debug("Mango module resolution delegate failed: module={}, resolver={}, reason={}",
                        moduleName, delegate.getClass().getSimpleName(), e.toString());
            }
        }
        if (answers.isEmpty()) {
            return resolveFromConfiguration(moduleName);
        }
        if (answers.size() > 1) {
            rejectOrReportConflict(moduleName, answers);
        }
        return Optional.of(answers.get(0));
    }

    private Optional<ModuleInfo> resolveFromConfiguration(String moduleName) {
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

    /** 同一模块被多个来源指向不同服务：严格模式失败，否则保留第一个来源并告警。 */
    private void rejectOrReportConflict(String moduleName, List<ModuleInfo> answers) {
        ModuleInfo keeper = answers.get(0);
        boolean divergent = answers.stream()
                .anyMatch(answer -> !Objects.equals(answer.serviceName(), keeper.serviceName()));
        if (!divergent) {
            return;
        }
        StringBuilder detail = new StringBuilder();
        for (ModuleInfo answer : answers) {
            if (detail.length() > 0) {
                detail.append(", ");
            }
            detail.append(answer.source()).append("->").append(answer.serviceName());
        }
        String message = "Mango module " + moduleName + " is declared by multiple sources: " + detail
                + "; keep " + keeper.source();
        if (strict) {
            throw new IllegalStateException(message);
        }
        if (reportedConflicts.add(moduleName)) {
            LOG.warn("{}; fix mango.microservice.modules or the serving instance metadata", message);
        }
    }
}
