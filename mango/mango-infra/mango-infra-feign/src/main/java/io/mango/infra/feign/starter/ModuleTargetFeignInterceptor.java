package io.mango.infra.feign.starter;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import io.mango.infra.module.api.ModuleInfo;
import io.mango.infra.module.api.ModuleInfoResolver;
import org.springframework.beans.factory.ObjectProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;

import java.net.URI;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Rewrites Feign module targets to real deployment service targets.
 */
public class ModuleTargetFeignInterceptor implements RequestInterceptor, Ordered {

    public static final int ORDER = 0;

    private static final Logger LOG = LoggerFactory.getLogger(ModuleTargetFeignInterceptor.class);

    private final Supplier<ModuleInfoResolver> resolverSupplier;

    public ModuleTargetFeignInterceptor(ObjectProvider<ModuleInfoResolver> resolverProvider) {
        this.resolverSupplier = uniqueResolver(resolverProvider);
    }

    ModuleTargetFeignInterceptor(ModuleInfoResolver resolver) {
        this.resolverSupplier = () -> resolver;
    }

    ModuleTargetFeignInterceptor(Supplier<ModuleInfoResolver> resolverSupplier) {
        this.resolverSupplier = resolverSupplier;
    }

    ModuleTargetFeignInterceptor(ObjectProvider<CompositeModuleInfoResolver> compositeProvider,
                                 ObjectProvider<ModuleInfoResolver> resolverProvider) {
        this(ModuleInfoResolverSuppliers.prefer(compositeProvider::getIfAvailable, resolverProvider));
    }

    /**
     * 多个解析器并存且都标了 primary 时 getIfAvailable 会抛异常，这里退化为「没有解析器」交给调用方降级。
     */
    private static Supplier<ModuleInfoResolver> uniqueResolver(ObjectProvider<ModuleInfoResolver> provider) {
        return () -> {
            try {
                return provider.getIfAvailable();
            } catch (RuntimeException e) {
                LOG.debug("Mango module resolver lookup skipped: {}", e.getMessage());
                return null;
            }
        };
    }

    @Override
    public void apply(RequestTemplate template) {
        if (template.feignTarget() == null) {
            return;
        }
        if (isAbsoluteUrl(template.url())) {
            return;
        }
        String moduleName = template.feignTarget().name();
        if (moduleName == null || moduleName.isBlank()) {
            return;
        }
        ModuleInfoResolver resolver = resolverSupplier.get();
        if (resolver == null) {
            LOG.debug("Mango module target not resolved: module={}, reason=no ModuleInfoResolver", moduleName);
            return;
        }
        Optional<ModuleInfo> moduleInfo = resolver.resolve(moduleName);
        if (moduleInfo.isEmpty()) {
            LOG.debug("Mango module target not resolved: module={}, resolver={}, reason=no module deployment info",
                    moduleName, resolver.getClass().getSimpleName());
            return;
        }

        ModuleInfo info = moduleInfo.get();
        String targetBasePath = extractPath(template.feignTarget().url());
        String methodPath = extractPath(template.path());
        String originalPath = joinPath(targetBasePath, methodPath);
        template.target("http://" + info.serviceName());
        template.uri(joinPath(info.contextPath(), originalPath), false);
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    private String extractPath(String value) {
        if (value == null || value.isBlank()) {
            return "/";
        }
        if (!value.startsWith("http://") && !value.startsWith("https://")) {
            return value;
        }
        return URI.create(value).getRawPath();
    }

    private boolean isAbsoluteUrl(String value) {
        return value != null && (value.startsWith("http://") || value.startsWith("https://"));
    }

    private String joinPath(String contextPath, String path) {
        String normalizedContextPath = normalize(contextPath);
        String normalizedPath = normalize(path);
        if (!normalizedContextPath.isEmpty()
                && (normalizedPath.equals(normalizedContextPath)
                        || normalizedPath.startsWith(normalizedContextPath + "/"))) {
            return normalizedPath;
        }
        if (normalizedContextPath.isEmpty()) {
            if (normalizedPath.isEmpty()) {
                return "/";
            }
            return normalizedPath;
        }
        if (normalizedPath.isEmpty() || "/".equals(normalizedPath)) {
            return normalizedContextPath;
        }
        return normalizedContextPath + normalizedPath;
    }

    private String normalize(String value) {
        if (value == null || value.isBlank() || "/".equals(value.trim())) {
            return "";
        }
        String trimmed = value.trim();
        String withLeadingSlash = trimmed;
        if (!trimmed.startsWith("/")) {
            withLeadingSlash = "/" + trimmed;
        }
        if (withLeadingSlash.endsWith("/")) {
            return withLeadingSlash.substring(0, withLeadingSlash.length() - 1);
        }
        return withLeadingSlash;
    }

}
