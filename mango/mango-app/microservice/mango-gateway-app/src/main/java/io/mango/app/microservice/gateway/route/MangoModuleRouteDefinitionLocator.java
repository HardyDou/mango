package io.mango.app.microservice.gateway.route;

import io.mango.infra.module.api.ModuleInfoResolver;
import io.mango.infra.module.api.ModulePathProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.event.RefreshRoutesEvent;
import org.springframework.cloud.gateway.route.RouteDefinition;
import org.springframework.cloud.gateway.route.RouteDefinitionLocator;
import org.springframework.cloud.gateway.handler.predicate.PredicateDefinition;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.env.Environment;
import reactor.core.publisher.Flux;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * 由模块解析结果生成网关路由，并按固定间隔重建。
 *
 * <p>模块路由不是启动期常量：滚动发布时新实例上线、老实例下线都会改变「模块 → 服务」的答案。
 * 启动期只算一次会让新服务必须重启网关才可达，因此这里持有快照，定时重建并发布
 * {@link RefreshRoutesEvent}，由 Spring Cloud Gateway 自身的刷新机制替换路由表。</p>
 *
 * @author hardy
 */
public class MangoModuleRouteDefinitionLocator implements RouteDefinitionLocator, AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(MangoModuleRouteDefinitionLocator.class);

    private final Supplier<List<MangoGatewayRoutes.ResolvedRoute>> resolvedRoutes;

    private final ApplicationEventPublisher eventPublisher;

    private final ScheduledExecutorService scheduler;

    private volatile List<RouteDefinition> definitions = List.of();

    public MangoModuleRouteDefinitionLocator(MangoGatewayRouteProperties properties,
                                             Environment environment,
                                             ModuleInfoResolver resolver,
                                             List<ModulePathProvider> pathProviders,
                                             ApplicationEventPublisher eventPublisher,
                                             long refreshSeconds) {
        this.resolvedRoutes = () -> MangoGatewayRoutes.resolve(properties, environment,
                MangoModuleRoutes.routes(resolver, pathProviders, properties.getPublicPaths()));
        this.eventPublisher = eventPublisher;
        this.scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "mango-gateway-route-refresh");
            thread.setDaemon(true);
            return thread;
        });
        this.definitions = build();
        if (refreshSeconds > 0) {
            scheduler.scheduleWithFixedDelay(this::refresh, refreshSeconds, refreshSeconds, TimeUnit.SECONDS);
        }
    }

    @Override
    public Flux<RouteDefinition> getRouteDefinitions() {
        return Flux.defer(() -> Flux.fromIterable(definitions));
    }

    /**
     * 重建路由快照并通知网关刷新；解析失败时保留上一份快照。
     *
     * @return 重建后的路由数量
     */
    public int refresh() {
        try {
            List<RouteDefinition> rebuilt = build();
            if (rebuilt.isEmpty() && !definitions.isEmpty()) {
                LOG.warn("Mango gateway routes refresh returned no routes, keep previous snapshot of {} routes",
                        definitions.size());
                return definitions.size();
            }
            definitions = rebuilt;
            eventPublisher.publishEvent(new RefreshRoutesEvent(this));
            LOG.debug("Mango gateway routes refreshed: routes={}", rebuilt.size());
            return rebuilt.size();
        } catch (RuntimeException ex) {
            LOG.warn("Mango gateway routes refresh failed, keep previous snapshot of {} routes: {}",
                    definitions.size(), ex.getMessage());
            return definitions.size();
        }
    }

    /**
     * 当前快照，供诊断与测试使用。
     *
     * @return 路由定义
     */
    public List<RouteDefinition> currentDefinitions() {
        return definitions;
    }

    private List<RouteDefinition> build() {
        List<RouteDefinition> built = new ArrayList<>();
        for (MangoGatewayRoutes.ResolvedRoute route : resolvedRoutes.get()) {
            RouteDefinition definition = new RouteDefinition();
            definition.setId(route.id());
            definition.setUri(URI.create(route.uri()));
            PredicateDefinition path = new PredicateDefinition("Path=" + String.join(",", route.paths()));
            definition.setPredicates(List.of(path));
            if (route.accessMode() != null) {
                definition.setMetadata(Map.of("apiAccessMode", route.accessMode()));
            }
            built.add(definition);
        }
        return List.copyOf(built);
    }

    @Override
    public void close() {
        scheduler.shutdownNow();
    }
}
