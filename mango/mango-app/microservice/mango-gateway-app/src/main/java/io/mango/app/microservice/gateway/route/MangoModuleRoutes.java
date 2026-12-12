package io.mango.app.microservice.gateway.route;

import io.mango.infra.module.api.ModuleInfo;
import io.mango.infra.module.api.ModuleInfoResolver;
import io.mango.infra.module.api.ModulePathProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 按「模块 → 服务」解析结果生成网关路由。
 *
 * <p>路由不再写死服务地址与前缀：路径由模块自报的 path（{@code module-path}）加部署 base
 * （{@code contextPath}）组成，目标统一是 {@code lb://<服务名>}，实例交给注册中心与
 * LoadBalancer 处理，实例上下线、多实例分摊、模块搬家都不需要改网关。</p>
 *
 * <p>访问模式（PUBLIC）是安全策略，必须显式声明，见 {@code mango.gateway.public-paths}。</p>
 */
final class MangoModuleRoutes {

    private static final Logger LOG = LoggerFactory.getLogger(MangoModuleRoutes.class);

    private static final String LOAD_BALANCER_PREFIX = "lb://";

    private MangoModuleRoutes() {
    }

    /**
     * 生成平台模块路由。
     *
     * @param resolver     模块解析器，负责模块名到服务名
     * @param pathProviders 模块 path 来源，多个来源按顺序合并，先出现者生效
     * @param publicPaths  免登录路径，形如 {@code /captcha/**}
     * @return 生效路由，PUBLIC 路由排在前
     */
    static List<MangoGatewayRoutes.ResolvedRoute> routes(ModuleInfoResolver resolver,
                                                         List<ModulePathProvider> pathProviders,
                                                         List<String> publicPaths) {
        if (resolver == null) {
            LOG.warn("Mango gateway routes skipped: no ModuleInfoResolver bean");
            return List.of();
        }
        Map<String, String> modulePaths = mergeModulePaths(pathProviders);
        Map<String, String> contextPaths = mergeContextPaths(pathProviders);
        if (modulePaths.isEmpty()) {
            LOG.warn("Mango gateway routes skipped: no module path declared by instances "
                    + "(mango-module-paths metadata)");
            return List.of();
        }
        Map<String, ServiceRoute> modules = new TreeMap<>();
        for (Map.Entry<String, String> entry : modulePaths.entrySet()) {
            String module = entry.getKey();
            ModuleInfo info = resolveQuietly(resolver, module);
            if (info == null) {
                LOG.warn("Mango gateway routes skipped module {}: no serving service resolved", module);
                continue;
            }
            String base = StringUtils.hasText(info.contextPath()) && !"/".equals(info.contextPath())
                    ? info.contextPath()
                    : contextPaths.getOrDefault(module, "");
            for (String rawPath : splitPaths(entry.getValue())) {
                modules.put(joinPath(base, rawPath), new ServiceRoute(module, info.serviceName()));
            }
        }
        List<MangoGatewayRoutes.ResolvedRoute> routes = new ArrayList<>();
        appendPublicRoutes(routes, modules, publicPaths);
        Map<String, List<String>> grouped = new LinkedHashMap<>();
        Map<String, ServiceRoute> owners = new LinkedHashMap<>();
        for (Map.Entry<String, ServiceRoute> entry : modules.entrySet()) {
            String id = "mango-module-" + entry.getValue().module();
            owners.putIfAbsent(id, entry.getValue());
            grouped.computeIfAbsent(id, key -> new ArrayList<>()).add(entry.getKey() + "/**");
        }
        for (Map.Entry<String, List<String>> entry : grouped.entrySet()) {
            ServiceRoute owner = owners.get(entry.getKey());
            routes.add(new MangoGatewayRoutes.ResolvedRoute(entry.getKey(),
                    LOAD_BALANCER_PREFIX + owner.serviceName(), List.copyOf(entry.getValue()), null));
        }
        LOG.info("Mango gateway routes resolved from module metadata: routes={}", routes.size());
        if (LOG.isDebugEnabled()) {
            routes.forEach(route -> LOG.debug("Mango gateway route: id={}, uri={}, paths={}, accessMode={}",
                    route.id(), route.uri(), route.paths(), route.accessMode()));
        }
        return List.copyOf(routes);
    }

    private static void appendPublicRoutes(List<MangoGatewayRoutes.ResolvedRoute> routes,
                                           Map<String, ServiceRoute> modules,
                                           List<String> publicPaths) {
        if (publicPaths == null) {
            return;
        }
        int index = 0;
        for (String publicPath : publicPaths) {
            if (!StringUtils.hasText(publicPath)) {
                continue;
            }
            String pattern = publicPath.trim();
            Map.Entry<String, ServiceRoute> owner = owningModule(modules, basePath(pattern));
            if (owner == null) {
                LOG.warn("Mango gateway public path {} does not belong to any served module; ignored", pattern);
                continue;
            }
            routes.add(new MangoGatewayRoutes.ResolvedRoute("mango-public-" + index++,
                    LOAD_BALANCER_PREFIX + owner.getValue().serviceName(), List.of(pattern), "PUBLIC"));
        }
    }

    private static Map.Entry<String, ServiceRoute> owningModule(Map<String, ServiceRoute> modules, String base) {
        Map.Entry<String, ServiceRoute> matched = null;
        for (Map.Entry<String, ServiceRoute> entry : modules.entrySet()) {
            String prefix = entry.getKey();
            if (base.equals(prefix) || base.startsWith(prefix + "/")) {
                if (matched == null || prefix.length() > matched.getKey().length()) {
                    matched = entry;
                }
            }
        }
        return matched;
    }

    private static Map<String, String> mergeModulePaths(List<ModulePathProvider> providers) {
        Map<String, String> merged = new LinkedHashMap<>();
        if (providers == null) {
            return merged;
        }
        for (ModulePathProvider provider : providers) {
            Map<String, String> paths;
            try {
                paths = provider.modulePaths();
            } catch (RuntimeException e) {
                LOG.debug("Mango module path provider failed: provider={}, reason={}",
                        provider.getClass().getSimpleName(), e.toString());
                continue;
            }
            if (paths == null) {
                continue;
            }
            paths.forEach(merged::putIfAbsent);
        }
        return merged;
    }

    private static Map<String, String> mergeContextPaths(List<ModulePathProvider> providers) {
        Map<String, String> merged = new LinkedHashMap<>();
        if (providers == null) {
            return merged;
        }
        for (ModulePathProvider provider : providers) {
            try {
                provider.contextPaths().forEach(merged::putIfAbsent);
            } catch (RuntimeException e) {
                LOG.debug("Mango module context path provider failed: provider={}, reason={}",
                        provider.getClass().getSimpleName(), e.toString());
            }
        }
        return merged;
    }

    private static ModuleInfo resolveQuietly(ModuleInfoResolver resolver, String module) {
        try {
            return resolver.resolve(module).orElse(null);
        } catch (RuntimeException e) {
            LOG.debug("Mango module resolution failed: module={}, reason={}", module, e.toString());
            return null;
        }
    }

    private static List<String> splitPaths(String declared) {
        List<String> paths = new ArrayList<>();
        if (declared == null) {
            return paths;
        }
        for (String candidate : declared.split(",")) {
            if (StringUtils.hasText(candidate)) {
                paths.add(candidate.trim());
            }
        }
        return paths;
    }

    private static String basePath(String pattern) {
        int wildcard = pattern.indexOf("/*");
        String base = wildcard >= 0 ? pattern.substring(0, wildcard) : pattern;
        return base.length() > 1 && base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    private static String joinPath(String contextPath, String path) {
        String left = StringUtils.hasText(contextPath) ? contextPath.trim() : "";
        String right = StringUtils.hasText(path) ? path.trim() : "";
        String joined = (left + "/" + right).replaceAll("/{2,}", "/");
        if (joined.length() > 1 && joined.endsWith("/")) {
            joined = joined.substring(0, joined.length() - 1);
        }
        return joined.isEmpty() ? "/" : joined;
    }

    private record ServiceRoute(String module, String serviceName) {
    }
}
