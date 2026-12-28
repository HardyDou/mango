package io.mango.app.microservice.gateway.route;

import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 默认路由与业务声明的合并规则。
 *
 * <p>规则只有三条：同 id 覆盖默认值；{@code enabled: false} 关闭默认路由；其余按声明顺序追加。
 * 合并结果中 uri 已解析环境变量占位符。</p>
 *
 * @author hardy
 */
final class MangoGatewayRoutes {

    private MangoGatewayRoutes() {
    }

    /**
     * 解析最终生效的路由。
     *
     * @param properties    业务声明
     * @param environment   用于解析 {@code ${...:default}} 的占位符
     * @param defaultRoutes 由模块解析结果生成的平台路由
     * @return 生效路由，顺序即匹配顺序
     */
    static List<ResolvedRoute> resolve(MangoGatewayRouteProperties properties, Environment environment,
                                       List<ResolvedRoute> defaultRoutes) {
        Map<String, ResolvedRoute> routes = new LinkedHashMap<>();
        if (properties == null || properties.isIncludeDefaults()) {
            for (ResolvedRoute route : defaultRoutes == null ? List.<ResolvedRoute>of() : defaultRoutes) {
                routes.put(route.id(), route);
            }
        }
        if (properties != null) {
            for (MangoGatewayRouteProperties.Route declared : properties.getRoutes()) {
                if (!StringUtils.hasText(declared.getId())) {
                    throw new IllegalStateException("mango.gateway.routes 存在缺少 id 的路由声明");
                }
                if (!declared.isEnabled()) {
                    routes.remove(declared.getId());
                    continue;
                }
                if (!StringUtils.hasText(declared.getUri())) {
                    throw new IllegalStateException(
                            "mango.gateway.routes 路由缺少 uri: " + declared.getId());
                }
                if (declared.getPaths() == null || declared.getPaths().isEmpty()) {
                    throw new IllegalStateException(
                            "mango.gateway.routes 路由缺少 paths: " + declared.getId());
                }
                routes.put(declared.getId(), new ResolvedRoute(declared.getId(), declared.getUri(),
                        List.copyOf(declared.getPaths()), normalizeAccessMode(declared.getAccessMode())));
            }
        }
        List<ResolvedRoute> resolved = new ArrayList<>(routes.size());
        for (ResolvedRoute route : routes.values()) {
            resolved.add(route.withUri(environment == null ? route.uri()
                    : environment.resolvePlaceholders(route.uri())));
        }
        return List.copyOf(resolved);
    }

    private static String normalizeAccessMode(String accessMode) {
        return StringUtils.hasText(accessMode) ? accessMode.trim().toUpperCase(Locale.ROOT) : null;
    }

    /**
     * 生效路由。
     *
     * @param id         路由标识
     * @param uri        目标地址（已解析占位符）
     * @param paths      匹配前缀
     * @param accessMode 访问模式，{@code PUBLIC} 表示免登录
     */
    record ResolvedRoute(String id, String uri, List<String> paths, String accessMode) {

        ResolvedRoute withUri(String resolvedUri) {
            return resolvedUri.equals(this.uri) ? this
                    : new ResolvedRoute(this.id, resolvedUri, this.paths, this.accessMode);
        }
    }
}
