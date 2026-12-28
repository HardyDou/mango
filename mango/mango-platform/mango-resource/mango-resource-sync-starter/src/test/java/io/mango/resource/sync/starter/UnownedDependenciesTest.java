package io.mango.resource.sync.starter;

import io.mango.resource.api.command.ResourceModuleManifestCommand;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class UnownedDependenciesTest {

    private static ResourceModuleManifestCommand module(String code, String... dependencies) {
        ResourceModuleManifestCommand command = new ResourceModuleManifestCommand();
        command.setModuleCode(code);
        command.setModuleHash("a".repeat(64));
        command.setDeclarations("[]");
        command.setDeclarationCount(1);
        command.setDependencies(List.of(dependencies));
        return command;
    }

    @Test
    void reportsDependencyThatNeitherThisApplicationNorTopologyOwns() {
        List<String> messages = ResourceBootstrapStepContributor.unownedDependencies(
                List.of(module("guarantee", "file", "system")), Set.of(), List.of("guarantee*"));

        assertThat(messages).hasSize(1);
        assertThat(messages.get(0)).contains("Packaged module guarantee depends on [file, system]")
                .contains("mango.resource.sync.modules=[guarantee*]");
    }

    @Test
    void acceptsDependencyOwnedByAnotherApplication() {
        assertThat(ResourceBootstrapStepContributor.unownedDependencies(
                List.of(module("guarantee", "file")), Set.of("file", "mango-file"), List.of("guarantee*")))
                .isEmpty();
    }

    @Test
    void acceptsDependencyServedByThisApplication() {
        assertThat(ResourceBootstrapStepContributor.unownedDependencies(
                List.of(module("guarantee", "file"), module("file")), Set.of(), List.of("guarantee*")))
                .isEmpty();
    }

    @Test
    void resolvesModulesServedByOtherServices() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("mango.microservice.modules.guarantee", "baohan-system-backend")
                .withProperty("mango.microservice.modules.mango-file", "mango-file-app")
                .withProperty("mango.microservice.modules.mango-system", "mango-platform-app");

        assertThat(ResourceSyncAutoConfiguration.resolveModulesServedElsewhere(
                environment, "baohan-system-backend"))
                .containsExactlyInAnyOrder("mango-file", "file", "mango-system", "system");
    }
}
