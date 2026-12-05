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

    private final MockEnvironment environment = new MockEnvironment()
            .withProperty("MANGO_PLATFORM_APP_URI", "http://platform:8081")
            .withProperty("MANGO_INFORMATION_APP_URI", "http://information:8084");

    @Test
    void keepsEveryPlatformPrefixSoBusinessModulesNeverFourOhFour() {
        List<MangoGatewayRoutes.ResolvedRoute> routes =
                MangoGatewayRoutes.resolve(empty(environment), environment);

        assertThat(routes).extracting(MangoGatewayRoutes.ResolvedRoute::id)
                .containsExactly("mango-captcha-public", "mango-information-public",
                        "mango-information-app", "mango-platform-app", "mango-business-app");
        assertThat(pathsOf(routes, "mango-platform-app")).contains(
                "/auth/**", "/system/**", "/authorization/**", "/resource/**", "/workflow/**",
                "/cms/**", "/notice/**", "/template/**", "/job/**", "/openapi/**", "/realtime/**");
        assertThat(pathsOf(routes, "mango-information-app")).containsExactly("/information/**");
        assertThat(routes).filteredOn(route -> "PUBLIC".equals(route.accessMode()))
                .extracting(MangoGatewayRoutes.ResolvedRoute::id)
                .containsExactly("mango-captcha-public", "mango-information-public");
    }

    @Test
    void resolvesAddressPlaceholders() {
        List<MangoGatewayRoutes.ResolvedRoute> routes =
                MangoGatewayRoutes.resolve(empty(environment), environment);

        assertThat(uriOf(routes, "mango-platform-app")).isEqualTo("http://platform:8081");
        assertThat(uriOf(routes, "mango-information-app")).isEqualTo("http://information:8084");
        assertThat(uriOf(routes, "mango-business-app")).isEqualTo("http://localhost:8082");
    }

    @Test
    void appendsBusinessRouteInDeclarationOrder() {
        MangoGatewayRouteProperties properties = new MangoGatewayRouteProperties();
        properties.setRoutes(List.of(route("baohan-claim", "${MANGO_CLAIM_APP_URI:http://localhost:8085}",
                List.of("/claim/**"), null)));

        List<MangoGatewayRoutes.ResolvedRoute> routes = MangoGatewayRoutes.resolve(properties, environment);

        assertThat(routes).hasSize(6);
        assertThat(routes.get(5).id()).isEqualTo("baohan-claim");
        assertThat(uriOf(routes, "baohan-claim")).isEqualTo("http://localhost:8085");
    }

    @Test
    void overridesDefaultRouteWithSameId() {
        MangoGatewayRouteProperties properties = new MangoGatewayRouteProperties();
        properties.setRoutes(List.of(route("mango-business-app", "lb://baohan-risk",
                List.of("/biz/**"), "LOGIN")));

        List<MangoGatewayRoutes.ResolvedRoute> routes = MangoGatewayRoutes.resolve(properties, environment);

        assertThat(routes).hasSize(5);
        assertThat(uriOf(routes, "mango-business-app")).isEqualTo("lb://baohan-risk");
        assertThat(pathsOf(routes, "mango-business-app")).containsExactly("/biz/**");
        assertThat(routes.get(4).accessMode()).isEqualTo("LOGIN");
    }

    @Test
    void disablesDefaultRoute() {
        MangoGatewayRouteProperties properties = new MangoGatewayRouteProperties();
        MangoGatewayRouteProperties.Route disabled = route("mango-information-app", "unused", List.of("/x/**"), null);
        disabled.setEnabled(false);
        properties.setRoutes(List.of(disabled));

        List<MangoGatewayRoutes.ResolvedRoute> routes = MangoGatewayRoutes.resolve(properties, environment);

        assertThat(routes).extracting(MangoGatewayRoutes.ResolvedRoute::id)
                .doesNotContain("mango-information-app");
    }

    @Test
    void canDropPlatformDefaultsEntirely() {
        MangoGatewayRouteProperties properties = new MangoGatewayRouteProperties();
        properties.setIncludeDefaults(false);
        properties.setRoutes(List.of(route("baohan-claim", "http://localhost:8085", List.of("/claim/**"), null)));

        assertThat(MangoGatewayRoutes.resolve(properties, environment))
                .extracting(MangoGatewayRoutes.ResolvedRoute::id)
                .containsExactly("baohan-claim");
    }

    @Test
    void rejectsIncompleteRouteDeclaration() {
        MangoGatewayRouteProperties properties = new MangoGatewayRouteProperties();

        properties.setRoutes(List.of(route("", "http://localhost:8085", List.of("/claim/**"), null)));
        assertThatThrownBy(() -> MangoGatewayRoutes.resolve(properties, environment))
                .hasMessageContaining("缺少 id");

        properties.setRoutes(List.of(route("baohan-claim", " ", List.of("/claim/**"), null)));
        assertThatThrownBy(() -> MangoGatewayRoutes.resolve(properties, environment))
                .hasMessageContaining("缺少 uri: baohan-claim");

        properties.setRoutes(List.of(route("baohan-claim", "http://localhost:8085", List.of(), null)));
        assertThatThrownBy(() -> MangoGatewayRoutes.resolve(properties, environment))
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
