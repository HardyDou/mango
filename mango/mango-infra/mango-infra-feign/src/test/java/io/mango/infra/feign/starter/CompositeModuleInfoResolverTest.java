package io.mango.infra.feign.starter;

import io.mango.infra.module.api.ModuleInfo;
import io.mango.infra.module.api.ModuleInfoResolver;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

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
}
