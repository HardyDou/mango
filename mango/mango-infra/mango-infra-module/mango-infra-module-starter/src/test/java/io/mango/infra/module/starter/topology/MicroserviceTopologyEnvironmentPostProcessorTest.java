package io.mango.infra.module.starter.topology;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class MicroserviceTopologyEnvironmentPostProcessorTest {

    private final MicroserviceTopologyEnvironmentPostProcessor processor =
            new MicroserviceTopologyEnvironmentPostProcessor();

    @Test
    void expandsServicesModulesRoutesAndToken() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.microservice.token", "dev-token")
                .withProperty("mango.microservice.services.mango-platform-app", "http://127.0.0.1:18081")
                .withProperty("mango.microservice.services.baohan-risk-backend", "http://127.0.0.1:5555")
                .withProperty("mango.microservice.modules.baohan-riskcontrol", "baohan-risk-backend")
                .withProperty("mango.microservice.routes[0].paths[0]", "/baohan/riskcontrol/**")
                .withProperty("mango.microservice.routes[0].paths[1]", "/baohan/**")
                .withProperty("mango.microservice.routes[0].service", "baohan-risk-backend");

        processor.postProcessEnvironment(environment, null);

        assertThat(environment.getProperty("mango.web.inner.token")).isEqualTo("dev-token");
        assertThat(environment.getProperty(
                "spring.cloud.discovery.client.simple.instances.mango-platform-app[0].uri"))
                .isEqualTo("http://127.0.0.1:18081");
        assertThat(environment.getProperty("mango.module.module-service.modules.baohan-riskcontrol.service-name"))
                .isEqualTo("baohan-risk-backend");
        assertThat(environment.getProperty("mango.gateway.routes[0].id")).isEqualTo("topology-0");
        assertThat(environment.getProperty("mango.gateway.routes[0].uri")).isEqualTo("http://127.0.0.1:5555");
        assertThat(environment.getProperty("mango.gateway.routes[0].paths[0]")).isEqualTo("/baohan/riskcontrol/**");
        assertThat(environment.getProperty("mango.gateway.routes[0].paths[1]")).isEqualTo("/baohan/**");
    }

    @Test
    void explicitLowLevelPropertyWins() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.microservice.token", "dev-token")
                .withProperty("mango.web.inner.token", "explicit-token");

        processor.postProcessEnvironment(environment, null);

        assertThat(environment.getProperty("mango.web.inner.token")).isEqualTo("explicit-token");
    }

    @Test
    void doesNothingWhenTopologyAbsent() {
        MockEnvironment environment = new MockEnvironment();

        processor.postProcessEnvironment(environment, null);

        Map<String, Object> generated = environment.getPropertySources().contains(
                MicroserviceTopologyEnvironmentPostProcessor.PROPERTY_SOURCE_NAME)
                ? Map.of("present", "yes") : Map.of();
        assertThat(generated).isEmpty();
    }
}
