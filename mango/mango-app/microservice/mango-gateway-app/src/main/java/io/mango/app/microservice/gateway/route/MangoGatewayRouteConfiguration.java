package io.mango.app.microservice.gateway.route;

import io.mango.infra.module.api.ModuleInfoResolver;
import io.mango.infra.module.api.ModulePathProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.UriSpec;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * 把 {@code mango.gateway.routes} 装配成网关路由。
 *
 * <p>返回的 {@link RouteLocator} 会被 Spring Cloud Gateway 的
 * {@code cachedCompositeRouteLocator(List&lt;RouteLocator&gt;)} 合并进最终路由表，
 * 因此默认路由（{@link MangoGatewayRouteDefaults}）与业务声明可以共存。</p>
 *
 * @author hardy
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MangoGatewayRouteProperties.class)
public class MangoGatewayRouteConfiguration {

    /**
     * 业务可扩展的网关路由。
     *
     * @param builder     网关路由构建器
     * @param properties  业务路由声明
     * @param environment        解析地址占位符
     * @param moduleInfoResolver 模块名到服务名的解析器
     * @param modulePathProviders 模块 path 来源
     * @return 合并平台默认路由与业务声明后的路由表
     */
    @Bean
    public RouteLocator mangoGatewayRouteLocator(RouteLocatorBuilder builder,
                                                MangoGatewayRouteProperties properties,
                                                Environment environment,
                                                ObjectProvider<ModuleInfoResolver> moduleInfoResolver,
                                                ObjectProvider<ModulePathProvider> modulePathProviders) {
        RouteLocatorBuilder.Builder routes = builder.routes();
        // 按 @Order 取：发现解析器最优先，其次配置兜底；单取 getIfAvailable() 会拿到 @Primary 的实现而漏掉发现
        ModuleInfoResolver resolver = moduleInfoResolver.orderedStream().findFirst().orElse(null);
        var defaults = MangoModuleRoutes.routes(resolver,
                modulePathProviders.orderedStream().toList(), properties.getPublicPaths());
        for (MangoGatewayRoutes.ResolvedRoute route : MangoGatewayRoutes.resolve(properties, environment, defaults)) {
            routes.route(route.id(), spec -> {
                UriSpec uriSpec = spec.path(route.paths().toArray(String[]::new));
                if (route.accessMode() != null) {
                    uriSpec = uriSpec.customize(asyncBuilder ->
                            asyncBuilder.metadata("apiAccessMode", route.accessMode()));
                }
                return uriSpec.uri(route.uri());
            });
        }
        return routes.build();
    }
}
