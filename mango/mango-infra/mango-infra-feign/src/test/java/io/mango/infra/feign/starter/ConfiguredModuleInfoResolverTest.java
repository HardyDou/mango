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
    void appliesConfiguredContextPath() {
        ConfiguredModuleInfoResolver resolver = new ConfiguredModuleInfoResolver();
        resolver.setModules(Map.of("guarantee", "baohan-system"));
        resolver.setModulePaths(Map.of("guarantee", "/guarantee"));

        ModuleInfo info = resolver.resolve("guarantee").orElseThrow();

        assertThat(info.serviceName()).isEqualTo("baohan-system");
        assertThat(info.contextPath()).isEqualTo("/guarantee");
        assertThat(info.runtimeBasePath()).isEqualTo("/guarantee");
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
