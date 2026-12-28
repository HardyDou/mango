package io.mango.infra.module.starter.topology;

import io.mango.infra.module.starter.ModuleMetadataLoader;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MicroserviceTopologyValidatorTest {

    private static final ModuleMetadataLoader RISKCONTROL_LOADER = new ModuleMetadataLoader() {
        @Override
        public List<ModuleMetadata> load() {
            return List.of(new ModuleMetadata("mango-riskcontrol", "/baohan/riskcontrol", "test"));
        }
    };

    private static final ModuleMetadataLoader EMPTY_LOADER = new ModuleMetadataLoader() {
        @Override
        public List<ModuleMetadata> load() {
            return List.of();
        }
    };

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
                .withProperty("mango.microservice.modules.riskcontrol", "risk-app")
                .withProperty("mango.web.inner.token", "internal-token");

        assertThatCode(() -> new MicroserviceTopologyValidator(environment, LOADER).afterSingletonsInstantiated())
                .doesNotThrowAnyException();
    }

    @Test
    void failsWhenServiceAddressIsNotAnAbsoluteHttpUri() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.microservice.services.information-app", "127.0.0.1:8084")
                .withProperty("mango.microservice.modules.information", "information-app")
                .withProperty("mango.web.inner.token", "internal-token");

        assertThatThrownBy(() -> new MicroserviceTopologyValidator(environment, LOADER).afterSingletonsInstantiated())
                .hasMessageContaining("必须是 http(s) 绝对地址")
                .hasMessageContaining("information-app");
    }

    @Test
    void failsWhenTopologyIsDeclaredWithoutInternalCallToken() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.microservice.services.information-app", "http://127.0.0.1:8084")
                .withProperty("mango.microservice.modules.information", "information-app");

        assertThatThrownBy(() -> new MicroserviceTopologyValidator(environment, LOADER).afterSingletonsInstantiated())
                .hasMessageContaining("没有内部调用令牌");
    }

    @Test
    void failsWhenServedModulePatternMatchesNoPackagedModule() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.resource.sync.modules", "guarantee*");

        assertThatThrownBy(() -> new MicroserviceTopologyValidator(environment, LOADER).afterSingletonsInstantiated())
                .hasMessageContaining("guarantee*")
                .hasMessageContaining("没有匹配到本应用打包的任何模块");
    }

    @Test
    void acceptsServedModulePatternThatMatchesAPackagedModule() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.resource.sync.modules", "information,riskcontrol");

        assertThatCode(() -> new MicroserviceTopologyValidator(environment, LOADER).afterSingletonsInstantiated())
                .doesNotThrowAnyException();
    }

    @Test
    void strictModeFailsWhenPackagedModuleHasNoOwner() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.microservice.services.information-app", "http://127.0.0.1:8084")
                .withProperty("mango.microservice.modules.information", "information-app")
                .withProperty("mango.web.inner.token", "internal-token")
                .withProperty("mango.microservice.strict", "true");

        assertThatThrownBy(() -> new MicroserviceTopologyValidator(environment, LOADER)
                .afterSingletonsInstantiated())
                .hasMessageContaining("microservice topology mismatch")
                .hasMessageContaining("riskcontrol");
    }

    @Test
    void acceptsServedModulePatternWrittenAsShortModuleCode() {
        // 模块名是 mango-riskcontrol，配置里常用短模块码 riskcontrol*
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.microservice.services.mango-platform-app", "http://127.0.0.1:8081")
                .withProperty("mango.microservice.modules.mango-riskcontrol", "mango-platform-app")
                .withProperty("mango.web.inner.token", "test-token")
                .withProperty("mango.resource.sync.modules", "riskcontrol*");

        assertThatCode(() -> new MicroserviceTopologyValidator(environment, RISKCONTROL_LOADER)
                .afterSingletonsInstantiated()).doesNotThrowAnyException();
    }

    @Test
    void strictModeFailsWhenModulePointsToUndeclaredService() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.microservice.services.information-app", "http://127.0.0.1:8084")
                .withProperty("mango.microservice.modules.information", "information-app")
                .withProperty("mango.microservice.modules.riskcontrol", "missing-service")
                .withProperty("mango.web.inner.token", "internal-token")
                .withProperty("mango.microservice.strict", "true");

        assertThatThrownBy(() -> new MicroserviceTopologyValidator(environment, LOADER)
                .afterSingletonsInstantiated())
                .hasMessageContaining("missing-service");
    }

    @Test
    void nonStrictModeOnlyWarnsAboutUndeclaredServiceWhenNoAddressIsExplicit() {
        // 未显式声明 services 时视为走服务发现，引用未声明的服务只提示不失败。
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.microservice.modules.riskcontrol", "missing-service")
                .withProperty("mango.web.inner.token", "internal-token");

        assertThatCode(() -> new MicroserviceTopologyValidator(environment, LOADER).afterSingletonsInstantiated())
                .doesNotThrowAnyException();
    }

    @Test
    void acceptsTopologyWithoutTokenWhenNoModuleIsPackagedInThisProcess() {
        // 网关这类无模块进程不参与声明登记，缺令牌只提示。
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.microservice.services.business-app", "http://127.0.0.1:8082")
                .withProperty("mango.microservice.modules.mango-system", "business-app");

        assertThatCode(() -> new MicroserviceTopologyValidator(environment, EMPTY_LOADER)
                .afterSingletonsInstantiated()).doesNotThrowAnyException();
    }

    @Test
    void skipsWhenTopologyIsNotConfigured() {
        assertThatCode(() -> new MicroserviceTopologyValidator(new MockEnvironment(), LOADER)
                .afterSingletonsInstantiated()).doesNotThrowAnyException();
    }

    @Test
    void acceptsUndeclaredServiceWhenDiscoveryIsEnabled() {
        // 开启服务发现时地址来自注册中心，模块指向的服务不必写进 mango.microservice.services
        MockEnvironment environment = new MockEnvironment()
                .withProperty("spring.cloud.discovery.enabled", "true")
                .withProperty("mango.microservice.services.mango-platform-app", "http://127.0.0.1:8081")
                .withProperty("mango.microservice.modules.mango-file", "mango-file-app")
                .withProperty("mango.microservice.modules.mango-information", "mango-platform-app")
                .withProperty("mango.microservice.modules.mango-riskcontrol", "mango-platform-app")
                .withProperty("mango.web.inner.token", "test-token")
                .withProperty("mango.microservice.strict", "true");

        assertThatCode(() -> new MicroserviceTopologyValidator(environment, LOADER)
                .afterSingletonsInstantiated()).doesNotThrowAnyException();
    }
}
