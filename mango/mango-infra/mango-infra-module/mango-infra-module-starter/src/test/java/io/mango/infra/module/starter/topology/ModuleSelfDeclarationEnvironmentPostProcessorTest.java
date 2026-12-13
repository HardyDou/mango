package io.mango.infra.module.starter.topology;

import org.junit.jupiter.api.Test;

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
}
