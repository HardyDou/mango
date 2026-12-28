package io.mango.infra.feign.starter;

import io.mango.infra.module.api.ModuleInfo;
import io.mango.infra.module.api.ModuleInfoResolver;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class CompositeModuleFallbackWarnTest {

    @Test
    void discoveryWinsBeforeConfiguredFallback() {
        ModuleInfoResolver discovery = module -> "mango-file".equals(module)
                ? Optional.of(new ModuleInfo(module, "mango-file-app", "", "/", "discovery"))
                : Optional.empty();
        ConfiguredModuleInfoResolver configured = configured(Map.of("mango.microservice.modules.mango-file",
                "mango-platform-app"));
        CompositeModuleInfoResolver resolver = new CompositeModuleInfoResolver(List.of(discovery), configured);

        assertThat(resolver.resolve("mango-file").orElseThrow().serviceName()).isEqualTo("mango-file-app");
        assertThat(resolver.resolve("mango-file").orElseThrow().source()).isEqualTo("discovery");
    }

    @Test
    void fallsBackToConfiguredWhenNoDynamicSourceKnowsTheModule() {
        ConfiguredModuleInfoResolver configured = configured(Map.of(
                "mango.microservice.modules.mango-payment", "mango-platform-app",
                "mango.microservice.module-paths.mango-payment", "/payment"));
        CompositeModuleInfoResolver resolver = new CompositeModuleInfoResolver(List.of(module -> Optional.empty()),
                configured);

        ModuleInfo info = resolver.resolve("mango-payment").orElseThrow();
        assertThat(info.serviceName()).isEqualTo("mango-platform-app");
        assertThat(info.source()).isEqualTo("configured");
    }

    @Test
    void returnsEmptyWhenNobodyKnowsTheModule() {
        CompositeModuleInfoResolver resolver = new CompositeModuleInfoResolver(List.of(module -> Optional.empty()),
                configured(Map.of()));

        assertThat(resolver.resolve("mango-unknown")).isEmpty();
    }

    private static ConfiguredModuleInfoResolver configured(Map<String, String> properties) {
        return new Binder(new MapConfigurationPropertySource(properties))
                .bind("mango.microservice", ConfiguredModuleInfoResolver.class)
                .orElseGet(ConfiguredModuleInfoResolver::new);
    }
}
