package io.mango.infra.module.starter.topology;

import io.mango.infra.module.starter.ModuleMetadataLoader;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MicroserviceTopologyValidatorTest {

    private static final ModuleMetadataLoader LOADER = new ModuleMetadataLoader() {
        @Override
        public List<ModuleMetadata> load() {
            return List.of(new ModuleMetadata("information", "/information", "test"),
                    new ModuleMetadata("riskcontrol", "/riskcontrol", "test"));
        }
    };

    @Test
    void passesWhenEveryPackagedModuleIsMappedAndEveryServiceIsDeclared() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.microservice.services.information-app", "http://127.0.0.1:8084")
                .withProperty("mango.microservice.services.risk-app", "http://127.0.0.1:5555")
                .withProperty("mango.microservice.modules.information", "information-app")
                .withProperty("mango.microservice.modules.riskcontrol", "risk-app");

        assertThatCode(() -> new MicroserviceTopologyValidator(environment, LOADER).afterSingletonsInstantiated())
                .doesNotThrowAnyException();
    }

    @Test
    void strictModeFailsWhenPackagedModuleHasNoOwner() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.microservice.services.information-app", "http://127.0.0.1:8084")
                .withProperty("mango.microservice.modules.information", "information-app")
                .withProperty("mango.microservice.strict", "true");

        assertThatThrownBy(() -> new MicroserviceTopologyValidator(environment, LOADER)
                .afterSingletonsInstantiated())
                .hasMessageContaining("microservice topology mismatch")
                .hasMessageContaining("riskcontrol");
    }

    @Test
    void strictModeFailsWhenModulePointsToUndeclaredService() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.microservice.services.information-app", "http://127.0.0.1:8084")
                .withProperty("mango.microservice.modules.information", "information-app")
                .withProperty("mango.microservice.modules.riskcontrol", "missing-service")
                .withProperty("mango.microservice.strict", "true");

        assertThatThrownBy(() -> new MicroserviceTopologyValidator(environment, LOADER)
                .afterSingletonsInstantiated())
                .hasMessageContaining("missing-service");
    }

    @Test
    void nonStrictModeOnlyWarns() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.microservice.modules.riskcontrol", "missing-service");

        assertThatCode(() -> new MicroserviceTopologyValidator(environment, LOADER).afterSingletonsInstantiated())
                .doesNotThrowAnyException();
    }

    @Test
    void skipsWhenTopologyIsNotConfigured() {
        assertThatCode(() -> new MicroserviceTopologyValidator(new MockEnvironment(), LOADER)
                .afterSingletonsInstantiated()).doesNotThrowAnyException();
    }
}
