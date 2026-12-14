package io.mango.infra.module.starter.topology;

import io.mango.infra.module.starter.ModuleMetadataLoader;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ModuleSelfDeclarationEnvironmentPostProcessorTest {

    @Test
    void joinsModuleNamesWithCommaAndKeepsOrder() {
        assertThat(ModuleSelfDeclarationEnvironmentPostProcessor.joinModuleNames(
                List.of("mango-file", "mango-payment", "mango-system")))
                .isEqualTo("mango-file,mango-payment,mango-system");
    }

    @Test
    void joinsModuleContractsWithEqualsAndSkipsBlankNames() {
        Map<String, String> contracts = new java.util.LinkedHashMap<>();
        contracts.put("mango-file", "2");
        contracts.put(" ", "9");
        contracts.put("mango-system", "1");

        assertThat(ModuleSelfDeclarationEnvironmentPostProcessor.joinModuleContracts(contracts))
                .isEqualTo("mango-file=2,mango-system=1");
    }

    @Test
    void joinsModulePathsWithEqualsAndSkipsEmptyPaths() {
        Map<String, String> declared = new java.util.LinkedHashMap<>();
        declared.put("mango-file", "/file");
        declared.put("mango-system", "");
        declared.put("mango-payment", "/payment");

        assertThat(ModuleSelfDeclarationEnvironmentPostProcessor.joinModulePaths(declared))
                .isEqualTo("mango-file=/file,mango-payment=/payment");
    }

    @Test
    void normalizesServiceContextPath() {
        assertThat(ModuleSelfDeclarationEnvironmentPostProcessor.normalizeContextPath("/plt/")).isEqualTo("/plt");
        assertThat(ModuleSelfDeclarationEnvironmentPostProcessor.normalizeContextPath("plt")).isEqualTo("/plt");
        assertThat(ModuleSelfDeclarationEnvironmentPostProcessor.normalizeContextPath("/")).isEmpty();
        assertThat(ModuleSelfDeclarationEnvironmentPostProcessor.normalizeContextPath(null)).isEmpty();
    }

    @Test
    void skipsBlanksAndDuplicates() {
        assertThat(ModuleSelfDeclarationEnvironmentPostProcessor.joinModuleNames(
                List.of("mango-file", " ", "mango-file", "mango-payment")))
                .isEqualTo("mango-file,mango-payment");
    }

    @Test
    void keepsNamesOnlyWhenManifestExceedsMetadataBudget() {
        List<ModuleMetadataLoader.ModuleMetadata> modules = new java.util.ArrayList<>();
        for (int index = 0; index < 60; index++) {
            modules.add(module("mango-module-" + index, "/a-rather-long-module-path-" + index));
        }

        Map<String, Object> metadata = ModuleSelfDeclarationEnvironmentPostProcessor.declaredMetadata(modules, "");

        assertThat(metadata).containsKey(ModuleSelfDeclarationEnvironmentPostProcessor.METADATA_KEY);
        assertThat(metadata).doesNotContainKey(ModuleSelfDeclarationEnvironmentPostProcessor.PATHS_METADATA_KEY);
        assertThat(metadata).doesNotContainKey(ModuleSelfDeclarationEnvironmentPostProcessor.CONTRACTS_METADATA_KEY);
        assertThat(((String) metadata.get(ModuleSelfDeclarationEnvironmentPostProcessor.METADATA_KEY)))
                .startsWith("mango-module-0,mango-module-1");
    }

    @Test
    void omitsPathsThatMatchModuleShortName() {
        List<ModuleMetadataLoader.ModuleMetadata> modules = List.of(
                module("mango-file", "/file"), module("mango-system", "/system"));

        Map<String, Object> metadata = ModuleSelfDeclarationEnvironmentPostProcessor.declaredMetadata(modules, "/plt");

        assertThat(metadata).doesNotContainKey(ModuleSelfDeclarationEnvironmentPostProcessor.PATHS_METADATA_KEY);
        assertThat(metadata.get(ModuleSelfDeclarationEnvironmentPostProcessor.CONTRACTS_METADATA_KEY))
                .isEqualTo("mango-file=1,mango-system=1");
        assertThat(metadata.get(ModuleSelfDeclarationEnvironmentPostProcessor.CONTEXT_PATH_METADATA_KEY))
                .isEqualTo("/plt");
    }

    @Test
    void keepsPathsThatDifferFromModuleShortName() {
        List<ModuleMetadataLoader.ModuleMetadata> modules = List.of(
                module("mango-org", "/org,/post"), module("mango-file", "/file"));

        Map<String, Object> metadata = ModuleSelfDeclarationEnvironmentPostProcessor.declaredMetadata(modules, "/");

        assertThat(metadata.get(ModuleSelfDeclarationEnvironmentPostProcessor.PATHS_METADATA_KEY))
                .isEqualTo("mango-org=/org,/post");
    }

    private static ModuleMetadataLoader.ModuleMetadata module(String name, String path) {
        return new ModuleMetadataLoader.ModuleMetadata(name, path, "test");
    }

    @Test
    void keepsBusinessModulePathsWhenInfraModulesExceedBudget() {
        List<ModuleMetadataLoader.ModuleMetadata> modules = new ArrayList<>();
        for (int index = 0; index < 30; index++) {
            modules.add(module("mango-infra-module-" + index, "/infra-module-" + index));
        }
        modules.add(module("mango-file-preview", "/preview"));

        Map<String, Object> metadata = ModuleSelfDeclarationEnvironmentPostProcessor.declaredMetadata(modules, "/");

        String paths = String.valueOf(metadata.get(ModuleSelfDeclarationEnvironmentPostProcessor.PATHS_METADATA_KEY));
        assertThat(paths).contains("mango-file-preview=/preview");
    }
}
