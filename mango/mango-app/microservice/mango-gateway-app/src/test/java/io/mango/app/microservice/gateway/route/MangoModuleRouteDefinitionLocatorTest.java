package io.mango.app.microservice.gateway.route;

import io.mango.infra.module.api.ModuleInfo;
import io.mango.infra.module.api.ModuleInfoResolver;
import io.mango.infra.module.api.ModulePathProvider;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.event.RefreshRoutesEvent;
import org.springframework.mock.env.MockEnvironment;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 模块路由快照的重建行为。
 */
class MangoModuleRouteDefinitionLocatorTest {

    private final Map<String, String> modules = new LinkedHashMap<>();

    private final ModuleInfoResolver resolver = moduleName ->
            Optional.ofNullable(modules.get(moduleName))
                    .map(service -> new ModuleInfo(moduleName, service, "/", "/", "discovery"));

    private final ModulePathProvider pathProvider = () -> Map.of("mango-file", "/file");

    private final List<Object> events = new ArrayList<>();

    private final MangoGatewayRouteProperties properties = new MangoGatewayRouteProperties();

    @Test
    void refresh_picksUpServiceThatAppearsAfterStartup() {
        MangoModuleRouteDefinitionLocator locator = new MangoModuleRouteDefinitionLocator(properties,
                new MockEnvironment(), resolver, List.of(pathProvider), events::add, 0);
        assertThat(locator.currentDefinitions()).isEmpty();

        modules.put("mango-file", "mango-file-app");
        assertThat(locator.refresh()).isEqualTo(1);

        assertThat(locator.currentDefinitions()).singleElement()
                .satisfies(definition -> {
                    assertThat(definition.getId()).isEqualTo("mango-module-mango-file");
                    assertThat(definition.getUri()).hasToString("lb://mango-file-app");
                });
        assertThat(events).anyMatch(RefreshRoutesEvent.class::isInstance);
        locator.close();
    }

    @Test
    void refresh_keepsPreviousSnapshotWhenRebuildIsEmpty() {
        modules.put("mango-file", "mango-file-app");
        MangoModuleRouteDefinitionLocator locator = new MangoModuleRouteDefinitionLocator(properties,
                new MockEnvironment(), resolver, List.of(pathProvider), events::add, 0);
        assertThat(locator.currentDefinitions()).hasSize(1);
        int eventsBefore = events.size();

        modules.clear();
        assertThat(locator.refresh()).isEqualTo(1);
        assertThat(locator.currentDefinitions()).hasSize(1);
        assertThat(events).hasSize(eventsBefore);
        locator.close();
    }

    @Test
    void refresh_keepsPreviousSnapshotWhenResolutionFails() {
        AtomicBoolean fail = new AtomicBoolean(false);
        ModuleInfoResolver flaky = moduleName -> {
            if (fail.get()) {
                throw new IllegalStateException("resource center unavailable");
            }
            return Optional.ofNullable(modules.get(moduleName))
                    .map(service -> new ModuleInfo(moduleName, service, "/", "/", "discovery"));
        };
        modules.put("mango-file", "mango-file-app");
        MangoModuleRouteDefinitionLocator locator = new MangoModuleRouteDefinitionLocator(properties,
                new MockEnvironment(), flaky, List.of(pathProvider), events::add, 0);
        assertThat(locator.currentDefinitions()).hasSize(1);

        fail.set(true);
        assertThat(locator.refresh()).isEqualTo(1);
        assertThat(locator.currentDefinitions()).hasSize(1);
        locator.close();
    }
}
