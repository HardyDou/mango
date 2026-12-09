package io.mango.resource.starter.remote;

import io.mango.infra.module.api.ModuleInfo;
import io.mango.resource.api.vo.ModuleDeploymentVO;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class RemoteModuleInfoResolverTest {

    private static final ModuleInfo LOCAL_INFO =
            new ModuleInfo("mango-resource", "mango-monolith-app", "", "/resource", "metadata");

    @Test
    void resolve_shouldPreferLocalModuleInfoWithoutCallingCenter() {
        RecordingClient client = new RecordingClient(List.of(new ModuleDeploymentVO("mango-resource", "other")));
        RemoteModuleInfoResolver resolver = new RemoteModuleInfoResolver(
                name -> "mango-resource".equals(name) ? Optional.of(LOCAL_INFO) : Optional.empty(),
                client, Duration.ofMinutes(1));

        assertThat(resolver.resolve("mango-resource")).contains(LOCAL_INFO);
        assertThat(client.requests).isEmpty();
    }

    @Test
    void resolve_shouldResolveRemoteModuleFromCenter() {
        RecordingClient client = new RecordingClient(List.of(new ModuleDeploymentVO("mango-system", "mango-platform-app")));
        RemoteModuleInfoResolver resolver = new RemoteModuleInfoResolver(
                name -> Optional.empty(), client, Duration.ofMinutes(1));

        Optional<ModuleInfo> resolved = resolver.resolve("mango-system");

        assertThat(resolved).isPresent();
        assertThat(resolved.get().serviceName()).isEqualTo("mango-platform-app");
        assertThat(resolved.get().source()).isEqualTo("resource-center");
        assertThat(client.requests).containsExactly(List.of("mango-system"));
    }

    @Test
    void resolve_shouldMatchShortModuleCodeFromCenter() {
        RecordingClient client = new RecordingClient(List.of(new ModuleDeploymentVO("system", "mango-platform-app")));
        RemoteModuleInfoResolver resolver = new RemoteModuleInfoResolver(
                name -> Optional.empty(), client, Duration.ofMinutes(1));

        Optional<ModuleInfo> resolved = resolver.resolve("mango-system");

        assertThat(resolved).isPresent();
        assertThat(resolved.get().serviceName()).isEqualTo("mango-platform-app");
    }

    @Test
    void resolve_shouldCacheCenterAnswerWithinTtl() {
        RecordingClient client = new RecordingClient(List.of(new ModuleDeploymentVO("mango-system", "mango-platform-app")));
        RemoteModuleInfoResolver resolver = new RemoteModuleInfoResolver(
                name -> Optional.empty(), client, Duration.ofMinutes(1));

        resolver.resolve("mango-system");
        resolver.resolve("mango-system");

        assertThat(client.requests).hasSize(1);
    }

    @Test
    void resolve_shouldFallBackToLocalWhenCenterFails() {
        RecordingClient client = new RecordingClient(List.of());
        client.failure = new IllegalStateException("connection refused");
        RemoteModuleInfoResolver resolver = new RemoteModuleInfoResolver(
                name -> Optional.empty(), client, Duration.ofMinutes(1));

        assertThat(resolver.resolve("mango-system")).isEmpty();
    }

    @Test
    void resolve_shouldIgnoreBlankModuleName() {
        RecordingClient client = new RecordingClient(List.of());
        RemoteModuleInfoResolver resolver = new RemoteModuleInfoResolver(name -> Optional.empty(), client,
                Duration.ofMinutes(1));

        assertThat(resolver.resolve(" ")).isEmpty();
        assertThat(client.requests).isEmpty();
    }

    private static String shortName(String moduleCode) {
        return moduleCode.startsWith("mango-") ? moduleCode.substring("mango-".length()) : moduleCode;
    }

    private static final class RecordingClient implements ModuleDeploymentClient {

        private final List<ModuleDeploymentVO> deployments;
        private final List<List<String>> requests = new ArrayList<>();
        private RuntimeException failure;

        private RecordingClient(List<ModuleDeploymentVO> deployments) {
            this.deployments = deployments;
        }

        @Override
        public List<ModuleDeploymentVO> findDeployments(Collection<String> moduleCodes) {
            requests.add(List.copyOf(moduleCodes));
            if (failure != null) {
                throw failure;
            }
            return deployments.stream()
                    .filter(item -> moduleCodes.stream()
                            .map(RemoteModuleInfoResolverTest::shortName)
                            .anyMatch(code -> code.equals(shortName(item.getModuleCode()))))
                    .toList();
        }
    }
}
