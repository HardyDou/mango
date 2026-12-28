package io.mango.app.microservice.gateway.route;

import io.mango.infra.module.api.ModuleInfoResolver;
import io.mango.infra.module.api.ModulePathProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.gateway.route.RouteDefinitionLocator;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * 把模块解析结果与 {@code mango.gateway.routes} 声明装配成网关路由。
 *
 * <p>路由由 {@link MangoModuleRouteDefinitionLocator} 持有并定期重建：滚动发布时新实例上线、
 * 老实例下线都会改变「模块 → 服务」的答案，启动期只算一次会让新服务必须重启网关才可达。</p>
 *
 * @author hardy
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MangoGatewayRouteProperties.class)
public class MangoGatewayRouteConfiguration {

    /**
     * 模块路由定位器。
     *
     * @param properties         业务路由声明与 PUBLIC 前缀
     * @param environment        解析地址占位符
     * @param moduleInfoResolver 模块名到服务名的解析器
     * @param modulePathProviders 模块 path 来源
     * @param eventPublisher     重建后通知网关刷新
     * @param refreshSeconds     重建间隔，0 表示只在启动期计算一次
     * @return 模块路由定位器
     */
    @Bean(destroyMethod = "close")
    public RouteDefinitionLocator mangoModuleRouteDefinitionLocator(MangoGatewayRouteProperties properties,
                                                                    Environment environment,
                                                                    ObjectProvider<ModuleInfoResolver> moduleInfoResolver,
                                                                    ObjectProvider<ModulePathProvider> modulePathProviders,
                                                                    ApplicationEventPublisher eventPublisher,
                                                                    @Value("${mango.gateway.route-refresh-seconds:30}")
                                                                    long refreshSeconds) {
        // 按 @Order 取：发现解析器最优先，其次配置兜底；单取 getIfAvailable() 会拿到 @Primary 的实现而漏掉发现
        ModuleInfoResolver resolver = moduleInfoResolver.orderedStream().findFirst().orElse(null);
        return new MangoModuleRouteDefinitionLocator(properties, environment, resolver,
                modulePathProviders.orderedStream().toList(), eventPublisher, refreshSeconds);
    }
}
