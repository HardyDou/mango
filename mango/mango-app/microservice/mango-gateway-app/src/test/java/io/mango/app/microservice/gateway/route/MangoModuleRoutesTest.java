package io.mango.app.microservice.gateway.route;

import io.mango.infra.module.api.ModuleInfo;
import io.mango.infra.module.api.ModuleInfoResolver;
import io.mango.infra.module.api.ModulePathProvider;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 网关路由由模块解析结果生成，不再写死服务地址与前缀。
 */
class MangoModuleRoutesTest {

    private static final List<String> PUBLIC_PATHS = List.of("/captcha/**", "/information/open/**");

    @Test
    void generatesOneRoutePerModuleWithLoadBalancerTarget() {
        ModuleInfoResolver resolver = module -> Map.of(
                "mango-file", "mango-platform-app",
                "mango-system", "mango-system-app").containsKey(module)
                ? Optional.of(new ModuleInfo(module, Map.of("mango-file", "mango-platform-app",
                "mango-system", "mango-system-app").get(module), "", "/", "discovery"))
                : Optional.empty();
        ModulePathProvider paths = () -> Map.of("mango-file", "/file", "mango-system", "/system");

        List<MangoGatewayRoutes.ResolvedRoute> routes = MangoModuleRoutes.routes(resolver, List.of(paths),
                List.of());

        assertThat(routes).extracting(MangoGatewayRoutes.ResolvedRoute::id)
                .containsExactly("mango-module-mango-file", "mango-module-mango-system");
        assertThat(routes).extracting(MangoGatewayRoutes.ResolvedRoute::uri)
                .containsExactly("lb://mango-platform-app", "lb://mango-system-app");
        assertThat(routes.get(0).paths()).containsExactly("/file/**");
    }

    @Test
    void prefixesDeploymentContextPathOnce() {
        ModuleInfoResolver resolver = module -> Optional.of(
                new ModuleInfo(module, "mango-platform-app", "/plt", "/", "discovery"));
        ModulePathProvider paths = () -> Map.of("mango-file", "/file");

        List<MangoGatewayRoutes.ResolvedRoute> routes = MangoModuleRoutes.routes(resolver, List.of(paths),
                List.of());

        assertThat(routes.get(0).paths()).containsExactly("/plt/file/**");
    }

    @Test
    void putsPublicRoutesFirstAndBindsThemToOwningModule() {
        ModuleInfoResolver resolver = module -> Optional.of(new ModuleInfo(module, "svc-" + module, "", "/", "x"));
        ModulePathProvider paths = () -> Map.of("mango-captcha", "/captcha", "mango-information", "/information");

        List<MangoGatewayRoutes.ResolvedRoute> routes = MangoModuleRoutes.routes(resolver, List.of(paths),
                PUBLIC_PATHS);

        assertThat(routes).filteredOn(route -> "PUBLIC".equals(route.accessMode()))
                .extracting(MangoGatewayRoutes.ResolvedRoute::paths)
                .containsExactly(List.of("/captcha/**"), List.of("/information/open/**"));
        assertThat(routes).filteredOn(route -> "PUBLIC".equals(route.accessMode()))
                .extracting(MangoGatewayRoutes.ResolvedRoute::uri)
                .containsExactly("lb://svc-mango-captcha", "lb://svc-mango-information");
        assertThat(routes.get(0).id()).isEqualTo("mango-public-0");
    }

    @Test
    void skipsModuleWithoutResolvedService() {
        ModuleInfoResolver resolver = module -> "mango-file".equals(module)
                ? Optional.of(new ModuleInfo(module, "mango-file-app", "", "/", "discovery"))
                : Optional.empty();
        ModulePathProvider paths = () -> Map.of("mango-file", "/file", "mango-orphan", "/orphan");

        List<MangoGatewayRoutes.ResolvedRoute> routes = MangoModuleRoutes.routes(resolver, List.of(paths),
                List.of());

        assertThat(routes).extracting(MangoGatewayRoutes.ResolvedRoute::id)
                .containsExactly("mango-module-mango-file");
    }

    @Test
    void appliesContextPathFromProviderWhenResolverHasNoBase() {
        ModuleInfoResolver resolver = module -> Optional.of(new ModuleInfo(module, "mango-file-app", "", "/",
                "remote"));
        ModulePathProvider paths = new ModulePathProvider() {
            @Override
            public Map<String, String> modulePaths() {
                return Map.of("mango-file", "/file");
            }

            @Override
            public Map<String, String> contextPaths() {
                return Map.of("mango-file", "/abc");
            }
        };

        List<MangoGatewayRoutes.ResolvedRoute> routes = MangoModuleRoutes.routes(resolver, List.of(paths),
                List.of());

        assertThat(routes.get(0).paths()).containsExactly("/abc/file/**");
    }

    @Test
    void mergesPathsFromEveryProviderFirstWins() {
        ModuleInfoResolver resolver = module -> Optional.of(new ModuleInfo(module, "svc", "", "/", "x"));

        List<MangoGatewayRoutes.ResolvedRoute> routes = MangoModuleRoutes.routes(resolver,
                List.of(() -> Map.of("mango-file", "/file"), () -> Map.of("mango-file", "/other",
                        "mango-system", "/system")), List.of());

        assertThat(routes).extracting(MangoGatewayRoutes.ResolvedRoute::paths)
                .containsExactly(List.of("/file/**"), List.of("/system/**"));
    }

    @Test
    void putsNestedModulePathBeforeParentModulePath() {
        ModuleInfoResolver resolver = module -> Optional.of(
                new ModuleInfo(module, "svc-" + module, "", "/", "x"));
        ModulePathProvider paths = () -> Map.of(
                "mango-platform-event", "/system/events",
                "mango-system", "/system");

        List<MangoGatewayRoutes.ResolvedRoute> routes = MangoModuleRoutes.routes(resolver, List.of(paths),
                List.of());

        assertThat(routes).extracting(MangoGatewayRoutes.ResolvedRoute::paths)
                .containsExactly(List.of("/system/events/**"), List.of("/system/**"));
    }

    @Test
    void failsFastWhenModuleResolutionFails() {
        ModuleInfoResolver resolver = module -> {
            throw new IllegalStateException("Mango module mango-file is served by both a and b");
        };
        ModulePathProvider paths = () -> Map.of("mango-file", "/file");

        assertThatThrownBy(() -> MangoModuleRoutes.routes(resolver, List.of(paths), List.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("mango-file")
                .hasMessageContaining("served by both");
    }

    @Test
    void returnsEmptyWithoutResolverOrMetadata() {
        assertThat(MangoModuleRoutes.routes(null, List.of(() -> Map.of("mango-file", "/file")), List.of()))
                .isEmpty();
        assertThat(MangoModuleRoutes.routes(module -> Optional.empty(), List.of(), List.of())).isEmpty();
    }
}
