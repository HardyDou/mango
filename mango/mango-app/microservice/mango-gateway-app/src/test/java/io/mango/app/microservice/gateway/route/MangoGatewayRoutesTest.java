package io.mango.app.microservice.gateway.route;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 网关路由合并规则。
 *
 * @author hardy
 */
class MangoGatewayRoutesTest {

    private final MockEnvironment environment = new MockEnvironment();

    private static final List<MangoGatewayRoutes.ResolvedRoute> DEFAULTS = List.of(
            new MangoGatewayRoutes.ResolvedRoute("mango-public-0", "lb://mango-platform-app",
                    List.of("/captcha/**"), "PUBLIC"),
            new MangoGatewayRoutes.ResolvedRoute("mango-module-mango-file", "lb://mango-platform-app",
                    List.of("/file/**"), null),
            new MangoGatewayRoutes.ResolvedRoute("mango-module-mango-system", "lb://mango-platform-app",
                    List.of("/system/**"), null));

    @Test
    void keepsEveryPlatformPrefixSoBusinessModulesNeverFourOhFour() {
        List<MangoGatewayRoutes.ResolvedRoute> routes =
                MangoGatewayRoutes.resolve(empty(environment), environment, DEFAULTS);

        assertThat(routes).extracting(MangoGatewayRoutes.ResolvedRoute::id)
                .containsExactly("mango-public-0", "mango-module-mango-file", "mango-module-mango-system");
        assertThat(routes).extracting(MangoGatewayRoutes.ResolvedRoute::uri)
                .containsOnly("lb://mango-platform-app");
        assertThat(routes).filteredOn(route -> "PUBLIC".equals(route.accessMode()))
                .extracting(MangoGatewayRoutes.ResolvedRoute::id).containsExactly("mango-public-0");
    }

    @Test
    void resolvesAddressPlaceholders() {
        List<MangoGatewayRoutes.ResolvedRoute> routes =
                MangoGatewayRoutes.resolve(empty(environment), environment, DEFAULTS);

        MangoGatewayRouteProperties properties = new MangoGatewayRouteProperties();
        properties.setRoutes(List.of(route("baohan-claim", "${MANGO_CLAIM_APP_URI:http://localhost:8085}",
                List.of("/claim/**"), null)));

        assertThat(uriOf(MangoGatewayRoutes.resolve(properties, environment, DEFAULTS), "baohan-claim"))
                .isEqualTo("http://localhost:8085");
    }

    @Test
    void appendsBusinessRouteInDeclarationOrder() {
        MangoGatewayRouteProperties properties = new MangoGatewayRouteProperties();
        properties.setRoutes(List.of(route("baohan-claim", "${MANGO_CLAIM_APP_URI:http://localhost:8085}",
                List.of("/claim/**"), null)));

        List<MangoGatewayRoutes.ResolvedRoute> routes = MangoGatewayRoutes.resolve(properties, environment, DEFAULTS);

        assertThat(routes).hasSize(4);
        assertThat(routes.get(3).id()).isEqualTo("baohan-claim");
        assertThat(uriOf(routes, "baohan-claim")).isEqualTo("http://localhost:8085");
    }

    @Test
    void overridesDefaultRouteWithSameId() {
        MangoGatewayRouteProperties properties = new MangoGatewayRouteProperties();
        properties.setRoutes(List.of(route("mango-module-mango-file", "lb://mango-file-app",
                List.of("/file/**"), "LOGIN")));

        List<MangoGatewayRoutes.ResolvedRoute> routes = MangoGatewayRoutes.resolve(properties, environment, DEFAULTS);

        assertThat(routes).hasSize(3);
        assertThat(uriOf(routes, "mango-module-mango-file")).isEqualTo("lb://mango-file-app");
        assertThat(pathsOf(routes, "mango-module-mango-file")).containsExactly("/file/**");
        assertThat(routes.get(1).accessMode()).isEqualTo("LOGIN");
    }

    @Test
    void disablesDefaultRoute() {
        MangoGatewayRouteProperties properties = new MangoGatewayRouteProperties();
        MangoGatewayRouteProperties.Route disabled = route("mango-module-mango-system", "unused",
                List.of("/x/**"), null);
        disabled.setEnabled(false);
        properties.setRoutes(List.of(disabled));

        List<MangoGatewayRoutes.ResolvedRoute> routes = MangoGatewayRoutes.resolve(properties, environment, DEFAULTS);

        assertThat(routes).extracting(MangoGatewayRoutes.ResolvedRoute::id)
                .doesNotContain("mango-module-mango-system");
    }

    @Test
    void canDropPlatformDefaultsEntirely() {
        MangoGatewayRouteProperties properties = new MangoGatewayRouteProperties();
        properties.setIncludeDefaults(false);
        properties.setRoutes(List.of(route("baohan-claim", "http://localhost:8085", List.of("/claim/**"), null)));

        assertThat(MangoGatewayRoutes.resolve(properties, environment, DEFAULTS))
                .extracting(MangoGatewayRoutes.ResolvedRoute::id)
                .containsExactly("baohan-claim");
    }

    @Test
    void rejectsIncompleteRouteDeclaration() {
        MangoGatewayRouteProperties properties = new MangoGatewayRouteProperties();

        properties.setRoutes(List.of(route("", "http://localhost:8085", List.of("/claim/**"), null)));
        assertThatThrownBy(() -> MangoGatewayRoutes.resolve(properties, environment, DEFAULTS))
                .hasMessageContaining("缺少 id");

        properties.setRoutes(List.of(route("baohan-claim", " ", List.of("/claim/**"), null)));
        assertThatThrownBy(() -> MangoGatewayRoutes.resolve(properties, environment, DEFAULTS))
                .hasMessageContaining("缺少 uri: baohan-claim");

        properties.setRoutes(List.of(route("baohan-claim", "http://localhost:8085", List.of(), null)));
        assertThatThrownBy(() -> MangoGatewayRoutes.resolve(properties, environment, DEFAULTS))
                .hasMessageContaining("缺少 paths: baohan-claim");
    }

    private static MangoGatewayRouteProperties empty(MockEnvironment environment) {
        MangoGatewayRouteProperties properties = new MangoGatewayRouteProperties();
        assertThat(environment).isNotNull();
        return properties;
    }

    private static MangoGatewayRouteProperties.Route route(String id, String uri, List<String> paths,
                                                           String accessMode) {
        MangoGatewayRouteProperties.Route route = new MangoGatewayRouteProperties.Route();
        route.setId(id);
        route.setUri(uri);
        route.setPaths(paths);
        route.setAccessMode(accessMode);
        return route;
    }

    private static List<String> pathsOf(List<MangoGatewayRoutes.ResolvedRoute> routes, String id) {
        return routes.stream().filter(route -> id.equals(route.id())).findFirst()
                .orElseThrow(() -> new AssertionError("route not found: " + id)).paths();
    }

    private static String uriOf(List<MangoGatewayRoutes.ResolvedRoute> routes, String id) {
        return routes.stream().filter(route -> id.equals(route.id())).findFirst()
                .orElseThrow(() -> new AssertionError("route not found: " + id)).uri();
    }
}
