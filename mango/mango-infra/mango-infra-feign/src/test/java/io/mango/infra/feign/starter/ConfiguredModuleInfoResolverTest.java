package io.mango.infra.feign.starter;

import io.mango.infra.module.api.ModuleInfo;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class ConfiguredModuleInfoResolverTest {

    @Test
    void resolvesConfiguredModuleToServiceName() {
        ConfiguredModuleInfoResolver resolver = new ConfiguredModuleInfoResolver();
        resolver.setModules(Map.of("mango-authorization", "mango-platform-app"));

        Optional<ModuleInfo> info = resolver.resolve("mango-authorization");

        assertThat(info).isPresent();
        assertThat(info.get().serviceName()).isEqualTo("mango-platform-app");
        assertThat(info.get().contextPath()).isEmpty();
        assertThat(info.get().source()).isEqualTo("configured");
    }

    @Test
    void appliesConfiguredContextPathOnlyWhenDeployedUnderABase() {
        ConfiguredModuleInfoResolver resolver = new ConfiguredModuleInfoResolver();
        resolver.setModules(Map.of("guarantee", "baohan-system", "mango-file", "mango-file-app"));
        resolver.setModulePaths(Map.of("guarantee", "/guarantee", "mango-file", "/file"));
        resolver.setContextPaths(Map.of("mango-file", "/plt"));

        ModuleInfo guarantee = resolver.resolve("guarantee").orElseThrow();
        assertThat(guarantee.serviceName()).isEqualTo("baohan-system");
        assertThat(guarantee.contextPath()).isEmpty();
        assertThat(guarantee.runtimeBasePath()).isEqualTo("/");

        ModuleInfo file = resolver.resolve("mango-file").orElseThrow();
        assertThat(file.contextPath()).isEqualTo("/plt");
        assertThat(file.runtimeBasePath()).isEqualTo("/plt");
    }

    @Test
    void exposesModulePathsForGatewayRoutes() {
        ConfiguredModuleInfoResolver resolver = new ConfiguredModuleInfoResolver();
        resolver.setModulePaths(Map.of("mango-file", "/file", "mango-system", "/system"));

        assertThat(resolver.modulePaths()).containsEntry("mango-file", "/file")
                .containsEntry("mango-system", "/system");
    }

    @Test
    void returnsEmptyForUnknownOrBlankModule() {
        ConfiguredModuleInfoResolver resolver = new ConfiguredModuleInfoResolver();
        resolver.setModules(Map.of("mango-file", "mango-file-app"));

        assertThat(resolver.resolve("mango-information")).isEmpty();
        assertThat(resolver.resolve("  ")).isEmpty();
        assertThat(resolver.resolve(null)).isEmpty();
    }
}
