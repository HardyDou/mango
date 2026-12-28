package io.mango.infra.feign.starter;

import io.mango.infra.module.api.ModuleInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class DiscoveryModuleInfoResolverTest {

    private static ServiceInstance instance(String service, String declaredModules) {
        Map<String, String> metadata = declaredModules == null
                ? Map.of()
                : Map.of(DiscoveryModuleInfoResolver.MODULES_METADATA_KEY, declaredModules);
        return new DefaultServiceInstance(service + "-1", service, "127.0.0.1", 8081, false, metadata);
    }

    private static ServiceInstance instanceWithContracts(String service, String declaredModules, String contracts) {
        Map<String, String> metadata = new LinkedHashMap<>();
        if (declaredModules != null) {
            metadata.put(DiscoveryModuleInfoResolver.MODULES_METADATA_KEY, declaredModules);
        }
        if (contracts != null) {
            metadata.put(DiscoveryModuleInfoResolver.CONTRACTS_METADATA_KEY, contracts);
        }
        return new DefaultServiceInstance(service + "-1", service, "127.0.0.1", 8081, false, metadata);
    }

    private static ObjectProvider<DiscoveryClient> provider(DiscoveryClient... clients) {
        List<DiscoveryClient> list = List.of(clients);
        return new ObjectProvider<>() {
            @Override
            public DiscoveryClient getObject(Object... args) {
                return list.get(0);
            }

            @Override
            public DiscoveryClient getIfAvailable() {
                return list.isEmpty() ? null : list.get(0);
            }

            @Override
            public DiscoveryClient getIfUnique() {
                return getIfAvailable();
            }

            @Override
            public DiscoveryClient getObject() {
                return list.get(0);
            }

            @Override
            public Stream<DiscoveryClient> orderedStream() {
                return list.stream();
            }
        };
    }

    private static DiscoveryClient client(Map<String, List<ServiceInstance>> services) {
        return new DiscoveryClient() {
            @Override
            public String description() {
                return "test";
            }

            @Override
            public List<ServiceInstance> getInstances(String serviceId) {
                return services.getOrDefault(serviceId, List.of());
            }

            @Override
            public List<String> getServices() {
                return new ArrayList<>(services.keySet());
            }
        };
    }

    @Test
    void resolvesEveryModuleDeclaredByOneService() {
        Map<String, List<ServiceInstance>> services = new LinkedHashMap<>();
        services.put("mango-platform-app",
                List.of(instance("mango-platform-app", "mango-file,mango-payment,mango-system")));
        DiscoveryModuleInfoResolver resolver = new DiscoveryModuleInfoResolver(provider(client(services)), 30);

        assertThat(resolver.resolve("mango-file").orElseThrow().serviceName()).isEqualTo("mango-platform-app");
        assertThat(resolver.resolve("mango-payment").orElseThrow().serviceName()).isEqualTo("mango-platform-app");
        assertThat(resolver.resolve("mango-file").orElseThrow().source()).isEqualTo("discovery");
    }

    @Test
    void resolvesModuleHostedByItsOwnService() {
        Map<String, List<ServiceInstance>> services = new LinkedHashMap<>();
        services.put("mango-platform-app", List.of(instance("mango-platform-app", "mango-authorization")));
        services.put("mango-file-app", List.of(instance("mango-file-app", "mango-file")));
        DiscoveryModuleInfoResolver resolver = new DiscoveryModuleInfoResolver(provider(client(services)), 30);

        assertThat(resolver.resolve("mango-file").orElseThrow().serviceName()).isEqualTo("mango-file-app");
        assertThat(resolver.resolve("mango-authorization").orElseThrow().serviceName())
                .isEqualTo("mango-platform-app");
    }

    @Test
    void deterministicallySelectsOneOwnerWhenTwoServicesOfferTheSameModule() {
        Map<String, List<ServiceInstance>> services = new LinkedHashMap<>();
        services.put("mango-platform-app", List.of(instance("mango-platform-app", "mango-file")));
        services.put("mango-file-app", List.of(instance("mango-file-app", "mango-file")));
        DiscoveryModuleInfoResolver resolver = new DiscoveryModuleInfoResolver(provider(client(services)), 30);

        assertThat(resolver.resolve("mango-file").orElseThrow().serviceName()).isEqualTo("mango-file-app");

        Map<String, List<ServiceInstance>> reversed = new LinkedHashMap<>();
        reversed.put("mango-file-app", List.of(instance("mango-file-app", "mango-file")));
        reversed.put("mango-platform-app", List.of(instance("mango-platform-app", "mango-file")));
        DiscoveryModuleInfoResolver reversedResolver = new DiscoveryModuleInfoResolver(provider(client(reversed)), 30);

        assertThat(reversedResolver.resolve("mango-file").orElseThrow().serviceName())
                .isEqualTo("mango-file-app");
    }

    @Test
    void appliesContextPathDeclaredAlongsideTheModule() {
        Map<String, String> metadata = Map.of(
                DiscoveryModuleInfoResolver.MODULES_METADATA_KEY, "mango-file,mango-system",
                DiscoveryModuleInfoResolver.MODULE_PATHS_METADATA_KEY, "mango-file=/file,mango-system=/system");
        ServiceInstance instance = new DefaultServiceInstance("mango-platform-app-1", "mango-platform-app",
                "127.0.0.1", 8081, false, metadata);
        Map<String, List<ServiceInstance>> services = new LinkedHashMap<>();
        services.put("mango-platform-app", List.of(instance));

        DiscoveryModuleInfoResolver resolver = new DiscoveryModuleInfoResolver(provider(client(services)), 30);
        ModuleInfo info = resolver.resolve("mango-file").orElseThrow();

        assertThat(info.serviceName()).isEqualTo("mango-platform-app");
        assertThat(info.contextPath()).isEmpty();
        assertThat(resolver.modulePaths()).containsEntry("mango-file", "/file")
                .containsEntry("mango-system", "/system");
    }

    @Test
    void keepsCommaSeparatedPathsWithinOneModuleEntry() {
        Map<String, String> metadata = Map.of(
                DiscoveryModuleInfoResolver.MODULES_METADATA_KEY, "mango-org,mango-payment",
                DiscoveryModuleInfoResolver.MODULE_PATHS_METADATA_KEY,
                "mango-org=/org,/post,mango-payment=/payment,/openapi/pay");
        ServiceInstance instance = new DefaultServiceInstance("mango-platform-app-1", "mango-platform-app",
                "127.0.0.1", 8081, false, metadata);
        Map<String, List<ServiceInstance>> services = new LinkedHashMap<>();
        services.put("mango-platform-app", List.of(instance));

        DiscoveryModuleInfoResolver resolver = new DiscoveryModuleInfoResolver(provider(client(services)), 30);

        assertThat(resolver.modulePaths())
                .containsEntry("mango-org", "/org,/post")
                .containsEntry("mango-payment", "/payment,/openapi/pay");
    }

    @Test
    void appliesServiceContextPathDeclaredByTheInstance() {
        Map<String, String> metadata = Map.of(
                DiscoveryModuleInfoResolver.MODULES_METADATA_KEY, "mango-file",
                DiscoveryModuleInfoResolver.MODULE_PATHS_METADATA_KEY, "mango-file=/file",
                DiscoveryModuleInfoResolver.CONTEXT_PATH_METADATA_KEY, "/plt");
        ServiceInstance instance = new DefaultServiceInstance("mango-platform-app-1", "mango-platform-app",
                "127.0.0.1", 8081, false, metadata);
        Map<String, List<ServiceInstance>> services = new LinkedHashMap<>();
        services.put("mango-platform-app", List.of(instance));

        ModuleInfo info = new DiscoveryModuleInfoResolver(provider(client(services)), 30)
                .resolve("mango-file").orElseThrow();

        assertThat(info.contextPath()).isEqualTo("/plt");
        assertThat(info.runtimeBasePath()).isEqualTo("/plt");
    }

    @Test
    void returnsEmptyWithoutRegistryOrMetadata() {
        assertThat(new DiscoveryModuleInfoResolver(provider(), 30).resolve("mango-file")).isEmpty();

        Map<String, List<ServiceInstance>> services = new LinkedHashMap<>();
        services.put("mango-platform-app", List.of(instance("mango-platform-app", null)));
        assertThat(new DiscoveryModuleInfoResolver(provider(client(services)), 30).resolve("mango-file")).isEmpty();
    }

    @Test
    void servesFromCacheUntilInvalidated() {
        Map<String, List<ServiceInstance>> services = new LinkedHashMap<>();
        services.put("mango-platform-app", List.of(instance("mango-platform-app", "mango-file")));
        DiscoveryModuleInfoResolver resolver = new DiscoveryModuleInfoResolver(provider(client(services)), 60);

        assertThat(resolver.resolve("mango-payment")).isEmpty();

        services.put("mango-platform-app", List.of(instance("mango-platform-app", "mango-file,mango-payment")));
        assertThat(resolver.resolve("mango-payment")).isEmpty();

        resolver.invalidate();
        assertThat(resolver.resolve("mango-payment")).isPresent();
    }

    @Test
    void exposesContractVersionsFromInstanceMetadata() {
        DiscoveryModuleInfoResolver resolver = new DiscoveryModuleInfoResolver(
                provider(client(Map.of("mango-file-app",
                        List.of(instanceWithContracts("mango-file-app", "mango-file", "mango-file=3"))))), 30);

        assertThat(resolver.contractVersions()).containsEntry("mango-file", "3");
    }
}
