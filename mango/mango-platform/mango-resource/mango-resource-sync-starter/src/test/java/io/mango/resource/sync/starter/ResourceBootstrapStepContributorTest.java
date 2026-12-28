package io.mango.resource.sync.starter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.mango.common.result.R;
import io.mango.infra.bootstrap.api.BootstrapExecutionContext;
import io.mango.infra.bootstrap.api.BootstrapPhase;
import io.mango.infra.bootstrap.api.BootstrapStep;
import io.mango.infra.persistence.api.module.PersistenceModuleEnablement;
import io.mango.resource.api.ResourceDeclarationApi;
import io.mango.resource.api.command.RegisterResourceDeclarationsCommand;
import io.mango.resource.api.enums.ResourceApplyMode;
import io.mango.resource.api.enums.ResourceFieldType;
import io.mango.resource.support.ResourceProvider;
import io.mango.resource.support.config.ResourceRegistryProperties;
import io.mango.resource.support.declaration.ResourceDeclarationCollector;
import io.mango.resource.support.declaration.ResourceDeclarationCanonicalizer;
import io.mango.resource.support.model.ResourceDeclaration;
import io.mango.resource.support.model.ResourceField;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResourceBootstrapStepContributorTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void contributesRequiredAndFinalizeStepsWithGenerationFence() throws Exception {
        ResourceDeclaration second = declaration("resource-2", "module-b");
        ResourceDeclaration first = declaration("resource-1", "module-a");
        ResourceRegistryProperties properties = new ResourceRegistryProperties();
        properties.getRemote().setAppCode("app");
        properties.getRemote().setServiceCode("service");
        List<RegisterResourceDeclarationsCommand> commands = new ArrayList<>();
        ResourceDeclarationApi api = command -> {
            commands.add(command);
            return R.ok(true);
        };
        ResourceBootstrapStepContributor contributor = new ResourceBootstrapStepContributor(
                properties, collector(() -> List.of(second, first)), api,
                new ResourceManifestSerializer(),
                new ResourceDeclarationCanonicalizer(objectMapper), "fallback");

        List<BootstrapStep> steps = contributor.contributeSteps();

        assertThat(steps).extracting(BootstrapStep::code)
                .containsExactly("RESOURCE_REQUIRED", "RESOURCE_FINALIZE");
        assertThat(steps).extracting(BootstrapStep::phase)
                .containsExactly(BootstrapPhase.EXPAND, BootstrapPhase.FINALIZE);
        assertThat(steps.get(0).optionalDependencies()).containsExactly("FLYWAY_EXPAND");
        assertThat(steps.get(1).dependencies()).containsExactly("RESOURCE_REQUIRED");

        steps.get(0).execute(context(BootstrapPhase.EXPAND));
        steps.get(1).execute(context(BootstrapPhase.FINALIZE));

        assertThat(commands).extracting(RegisterResourceDeclarationsCommand::getApplyMode)
                .containsExactly(ResourceApplyMode.EXPAND, ResourceApplyMode.FINALIZE);
        assertThat(commands).allSatisfy(command -> {
            assertThat(command.getAppCode()).isEqualTo("app");
            assertThat(command.getServiceCode()).isEqualTo("service");
            assertThat(command.getModuleCodes()).containsExactly("module-a", "module-b");
            assertThat(command.getEnvironmentKey()).isEqualTo("test");
            assertThat(command.getGeneration()).isEqualTo(8L);
            assertThat(command.getManifestFingerprint()).isEqualTo("f".repeat(64));
            assertThat(command.getFencingToken()).isEqualTo(13L);
            assertThat(command.getModuleManifests()).extracting(
                    io.mango.resource.api.command.ResourceModuleManifestCommand::getModuleCode)
                    .containsExactly("module-a", "module-b");
            assertThat(command.getModuleManifests()).allSatisfy(module ->
                    assertThat(module.getModuleHash()).matches("[0-9a-f]{64}"));
        });
        JsonNode declarations = objectMapper.readTree(commands.get(0).getDeclarations());
        assertThat(declarations).extracting(node -> node.get("id").asText())
                .containsExactly("resource-1", "resource-2");
    }

    @Test
    void omitsDisabledResourceCapabilityAndRejectsFailedPublication() {
        ResourceRegistryProperties disabled = new ResourceRegistryProperties();
        disabled.setEnabled(false);
        ResourceBootstrapStepContributor disabledContributor = new ResourceBootstrapStepContributor(
                disabled, collector(() -> List.of(declaration("resource-1", "module-a"))),
                command -> R.ok(true), new ResourceManifestSerializer(),
                new ResourceDeclarationCanonicalizer(objectMapper), "app");
        assertThat(disabledContributor.contributeSteps()).isEmpty();

        ResourceRegistryProperties enabled = new ResourceRegistryProperties();
        ResourceBootstrapStepContributor failingContributor = new ResourceBootstrapStepContributor(
                enabled, collector(() -> List.of(declaration("resource-1", "module-a"))),
                command -> R.fail("target unavailable"), new ResourceManifestSerializer(),
                new ResourceDeclarationCanonicalizer(objectMapper), "app");
        BootstrapStep required = failingContributor.contributeSteps().get(0);

        assertThatThrownBy(() -> required.execute(context(BootstrapPhase.EXPAND)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Resource bootstrap did not complete")
                .hasMessageContaining("target unavailable");
    }

    @Test
    void fingerprintUsesSemanticContentInsteadOfPhysicalResourceDescription() {
        ResourceDeclaration exploded = declaration("resource-1", "module-a");
        exploded.setSource("file [/workspace/target/classes/META-INF/mango/resources/module.yml]");
        ResourceDeclaration nested = exploded.copy();
        nested.setSource("URL [jar:nested:/app.jar/!BOOT-INF/lib/module.jar!/META-INF/mango/resources/module.yml]");

        String explodedFingerprint = fingerprintMaterial(exploded);
        String nestedFingerprint = fingerprintMaterial(nested);
        nested.setName("changed");

        assertThat(nestedFingerprint).isEqualTo(explodedFingerprint);
        assertThat(fingerprintMaterial(nested)).isNotEqualTo(explodedFingerprint);
    }

    @Test
    void bootstrapAndRuntimeHostMappersProduceSameStepFingerprintMaterial() {
        ResourceDeclaration declaration = declaration("resource-1", "module-a");
        ResourceField tenantId = new ResourceField();
        tenantId.setType(ResourceFieldType.LONG);
        tenantId.setValue(9_007_199_254_740_993L);
        declaration.putField("tenantId", tenantId);
        SimpleModule webLongSerialization = new SimpleModule()
                .addSerializer(Long.class, ToStringSerializer.instance)
                .addSerializer(Long.TYPE, ToStringSerializer.instance);

        String bootstrapMaterial = fingerprintMaterial(declaration, new ObjectMapper());
        String runtimeMaterial = fingerprintMaterial(
                declaration, new ObjectMapper().registerModule(webLongSerialization));

        assertThat(runtimeMaterial).isEqualTo(bootstrapMaterial);
    }

    @Test
    void packagedManifestIsPreferredWithoutCallingRuntimeProviders() {
        String packaged = """
                {"schemaVersion":1,"modules":[{
                  "moduleCode":"packaged-module",
                  "moduleHash":"%s",
                  "dependencies":[],
                  "declarationCount":1,
                  "declarations":[{"invalid":"left opaque until receipt check"}]
                }]}
                """.formatted("b".repeat(64));
        ResourceManifestArtifactLoader loader = new ResourceManifestArtifactLoader(
                objectMapper, resourceLoader(packaged));
        List<RegisterResourceDeclarationsCommand> commands = new ArrayList<>();
        ResourceProvider forbiddenProvider = () -> {
            throw new AssertionError("Runtime provider must not be called when packaged manifest exists");
        };
        ResourceBootstrapStepContributor contributor = new ResourceBootstrapStepContributor(
                new ResourceRegistryProperties(), collector(forbiddenProvider), command -> {
                    commands.add(command);
                    return R.ok(true);
                }, new ResourceManifestSerializer(),
                new ResourceDeclarationCanonicalizer(objectMapper), loader, "app");

        List<BootstrapStep> steps = contributor.contributeSteps();
        steps.get(0).execute(context(BootstrapPhase.EXPAND));

        assertThat(steps.get(0).fingerprintMaterial())
                .contains("packaged-module=" + "b".repeat(64));
        assertThat(commands).singleElement().satisfies(command -> {
            assertThat(command.getDeclarations()).isEqualTo("[]");
            assertThat(command.getModuleManifests()).singleElement().satisfies(module ->
                    assertThat(module.getDeclarations()).contains("left opaque until receipt check"));
        });
    }

    @Test
    void failsWhenServedModuleDependsOnModuleNoApplicationOwns() {
        ResourceBootstrapStepContributor contributor = contributorWithDependency(Set.of());

        assertThatThrownBy(contributor::contributeSteps)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Mango resource sync mismatch")
                .hasMessageContaining("Packaged module information depends on [system]")
                .hasMessageContaining("allow-missing-dependencies=true");
    }

    @Test
    void acceptsDependencyOwnedByTopology() {
        ResourceBootstrapStepContributor contributor = contributorWithDependency(Set.of("system"));

        assertThat(contributor.contributeSteps()).extracting(BootstrapStep::code)
                .contains("RESOURCE_REQUIRED");
    }

    private ResourceBootstrapStepContributor contributorWithDependency(Set<String> ownedElsewhere) {
        String manifest = """
                {"schemaVersion":1,"modules":[
                  {"moduleCode":"information","moduleHash":"%s","dependencies":["system"],
                   "declarationCount":1,"declarations":[{"id":"9201"}]}
                ]}
                """.formatted("e".repeat(64));
        ResourceManifestArtifactLoader loader = new ResourceManifestArtifactLoader(
                objectMapper, resourceLoader(manifest));
        return new ResourceBootstrapStepContributor(new ResourceRegistryProperties(), collector(List::of),
                command -> R.ok(true), new ResourceManifestSerializer(),
                new ResourceDeclarationCanonicalizer(objectMapper), loader, null, "app",
                List.of("information"), ownedElsewhere, false);
    }

    @Test
    void skipsPackagedManifestOfDisabledModule() {
        String manifest = """
                {"schemaVersion":1,"modules":[
                  {"moduleCode":"integration","moduleHash":"%s","dependencies":[],
                   "declarationCount":1,"declarations":[{"id":"9101"}]},
                  {"moduleCode":"system","moduleHash":"%s","dependencies":[],
                   "declarationCount":1,"declarations":[{"id":"9102"}]}
                ]}
                """.formatted("c".repeat(64), "d".repeat(64));
        ResourceManifestArtifactLoader loader = new ResourceManifestArtifactLoader(
                objectMapper, resourceLoader(manifest));
        ResourceRegistryProperties properties = new ResourceRegistryProperties();
        properties.getRemote().setAppCode("app");
        properties.getRemote().setServiceCode("service");
        List<RegisterResourceDeclarationsCommand> commands = new ArrayList<>();
        ResourceBootstrapStepContributor contributor = new ResourceBootstrapStepContributor(
                properties, collector(List::of), command -> {
            commands.add(command);
            return R.ok(true);
        }, new ResourceManifestSerializer(), new ResourceDeclarationCanonicalizer(objectMapper), loader,
                new DisabledModules("integration", "集成模块未启用"), "app");

        List<BootstrapStep> steps = contributor.contributeSteps();
        steps.get(0).execute(context(BootstrapPhase.EXPAND));

        assertThat(commands).singleElement().satisfies(command ->
                assertThat(command.getModuleManifests()).singleElement().satisfies(module ->
                        assertThat(module.getModuleCode()).isEqualTo("system")));
    }

    private record DisabledModules(String disabledModule, String reason) implements PersistenceModuleEnablement {

        @Override
        public boolean isEnabled(String moduleCode) {
            return !disabledModule.equals(moduleCode);
        }

        @Override
        public Optional<String> skipReason(String moduleCode) {
            return disabledModule.equals(moduleCode) ? Optional.of(reason) : Optional.empty();
        }
    }

    private String fingerprintMaterial(ResourceDeclaration declaration) {
        return fingerprintMaterial(declaration, objectMapper);
    }

    private String fingerprintMaterial(ResourceDeclaration declaration, ObjectMapper hostObjectMapper) {
        ResourceRegistryProperties properties = new ResourceRegistryProperties();
        ResourceBootstrapStepContributor contributor = new ResourceBootstrapStepContributor(
                properties, collector(() -> List.of(declaration)), command -> R.ok(true), new ResourceManifestSerializer(),
                new ResourceDeclarationCanonicalizer(hostObjectMapper), "app");
        return contributor.contributeSteps().get(0).fingerprintMaterial();
    }

    private static ResourceDeclarationCollector collector(ResourceProvider provider) {
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        beans.registerSingleton("resourceProvider", provider);
        return new ResourceDeclarationCollector(beans.getBeanProvider(ResourceProvider.class));
    }

    private static ResourceLoader resourceLoader(String content) {
        return new ResourceLoader() {
            @Override
            public Resource getResource(String location) {
                return new ByteArrayResource(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }

            @Override
            public ClassLoader getClassLoader() {
                return ResourceBootstrapStepContributorTest.class.getClassLoader();
            }
        };
    }

    private static ResourceDeclaration declaration(String id, String moduleCode) {
        ResourceDeclaration declaration = new ResourceDeclaration();
        declaration.setId(id);
        declaration.setVersion(1);
        declaration.setResourceType("WORKFLOW_DEFINITION");
        declaration.setModuleCode(moduleCode);
        declaration.setBizKey(id);
        declaration.setName(id);
        return declaration;
    }

    private static BootstrapExecutionContext context(BootstrapPhase phase) {
        return new BootstrapExecutionContext("execution", "test", "release", "revision",
                8L, "f".repeat(64), 13L, phase);
    }
}
