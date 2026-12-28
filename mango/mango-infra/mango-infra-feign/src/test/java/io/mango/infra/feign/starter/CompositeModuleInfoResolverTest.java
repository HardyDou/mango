package io.mango.infra.feign.starter;

import io.mango.infra.module.api.ModuleInfo;
import io.mango.infra.module.api.ModuleInfoResolver;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CompositeModuleInfoResolverTest {

    private ConfiguredModuleInfoResolver configured() {
        ConfiguredModuleInfoResolver configured = new ConfiguredModuleInfoResolver();
        configured.setModules(Map.of("mango-authorization", "mango-platform-app"));
        return configured;
    }

    @Test
    void prefersDelegateWhenItResolves() {
        ModuleInfoResolver dynamic = name -> Optional.of(
                new ModuleInfo(name, "mango-file-app", "", "/", "registry"));
        CompositeModuleInfoResolver resolver = new CompositeModuleInfoResolver(List.of(dynamic), configured());

        assertThat(resolver.resolve("mango-authorization").orElseThrow().serviceName())
                .isEqualTo("mango-file-app");
    }

    @Test
    void fallsBackToConfigurationWhenDelegateIsEmpty() {
        ModuleInfoResolver dynamic = name -> Optional.empty();
        CompositeModuleInfoResolver resolver = new CompositeModuleInfoResolver(List.of(dynamic), configured());

        ModuleInfo info = resolver.resolve("mango-authorization").orElseThrow();

        assertThat(info.serviceName()).isEqualTo("mango-platform-app");
        assertThat(info.source()).isEqualTo("configured");
    }

    @Test
    void skipsDelegateThatThrows() {
        ModuleInfoResolver broken = name -> {
            throw new IllegalStateException("registry unreachable");
        };
        CompositeModuleInfoResolver resolver = new CompositeModuleInfoResolver(List.of(broken), configured());

        assertThat(resolver.resolve("mango-authorization").orElseThrow().serviceName())
                .isEqualTo("mango-platform-app");
    }

    @Test
    void returnsEmptyWhenNobodyKnowsTheModule() {
        CompositeModuleInfoResolver resolver = new CompositeModuleInfoResolver(
                List.of(name -> Optional.empty()), configured());

        assertThat(resolver.resolve("mango-unknown")).isEmpty();
    }

    @Test
    void keepsFirstSourceAndWarnsWhenSourcesDisagree() {
        ModuleInfoResolver discovery = module -> Optional.of(
                new ModuleInfo(module, "mango-file-app", "", "/", "discovery"));
        ModuleInfoResolver configuredSource = module -> Optional.of(
                new ModuleInfo(module, "mango-platform-app", "", "/", "configured"));
        CompositeModuleInfoResolver resolver = new CompositeModuleInfoResolver(
                List.of(discovery, configuredSource), null, false);

        assertThat(resolver.resolve("mango-file")).map(ModuleInfo::serviceName).contains("mango-file-app");
    }

    @Test
    void failsWhenStrictAndSourcesDisagree() {
        ModuleInfoResolver discovery = module -> Optional.of(
                new ModuleInfo(module, "mango-file-app", "", "/", "discovery"));
        ModuleInfoResolver center = module -> Optional.of(
                new ModuleInfo(module, "mango-platform-app", "", "/", "resource-center"));
        CompositeModuleInfoResolver resolver = new CompositeModuleInfoResolver(
                List.of(discovery, center), null, true);

        assertThatThrownBy(() -> resolver.resolve("mango-file"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("mango-file")
                .hasMessageContaining("discovery->mango-file-app")
                .hasMessageContaining("resource-center->mango-platform-app");
    }

    @Test
    void acceptsAgreementBetweenSourcesInStrictMode() {
        ModuleInfoResolver discovery = module -> Optional.of(
                new ModuleInfo(module, "mango-file-app", "", "/", "discovery"));
        ModuleInfoResolver center = module -> Optional.of(
                new ModuleInfo(module, "mango-file-app", "", "/", "resource-center"));
        CompositeModuleInfoResolver resolver = new CompositeModuleInfoResolver(
                List.of(discovery, center), null, true);

        assertThat(resolver.resolve("mango-file")).map(ModuleInfo::serviceName).contains("mango-file-app");
    }
}
