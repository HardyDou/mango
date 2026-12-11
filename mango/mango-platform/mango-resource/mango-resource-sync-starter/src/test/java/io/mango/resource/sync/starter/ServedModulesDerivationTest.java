package io.mango.resource.sync.starter;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ServedModulesDerivationTest {

    @Test
    void derivesModulesMappedToThisApplication() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.microservice.modules.riskcontrol", "risk-app")
                .withProperty("mango.microservice.modules.mango-resource", "mango-platform-app")
                .withProperty("mango.microservice.modules.guarantee", "risk-app");

        assertThat(ResourceSyncAutoConfiguration.resolveServedModules(environment, "risk-app", List.of()))
                .containsExactly("guarantee", "riskcontrol");
    }

    @Test
    void derivesShortModuleCodeForMangoPrefixedModuleName() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.microservice.modules.mango-file", "mango-file-app");

        // 资源清单里的模块码是短名（file），拓扑键是模块名（mango-file），两者都要能匹配
        assertThat(ResourceSyncAutoConfiguration.resolveServedModules(environment, "mango-file-app", List.of()))
                .containsExactly("file", "mango-file");
    }

    @Test
    void explicitConfigurationWinsOverDerivation() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.microservice.modules.riskcontrol", "risk-app");

        assertThat(ResourceSyncAutoConfiguration.resolveServedModules(environment, "risk-app", List.of("custom")))
                .containsExactly("custom");
    }

    @Test
    void returnsEmptyWhenTopologyDoesNotMapThisApplication() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.microservice.modules.mango-resource", "mango-platform-app");

        assertThat(ResourceSyncAutoConfiguration.resolveServedModules(environment, "risk-app", List.of()))
                .isEmpty();
        assertThat(ResourceSyncAutoConfiguration.resolveServedModules(environment, "", List.of()))
                .isEmpty();
        assertThat(ResourceSyncAutoConfiguration.resolveServedModules(new MockEnvironment(), "risk-app",
                List.of())).isEmpty();
    }
}
