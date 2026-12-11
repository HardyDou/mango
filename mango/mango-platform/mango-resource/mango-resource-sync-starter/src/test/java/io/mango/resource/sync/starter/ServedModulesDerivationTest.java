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
