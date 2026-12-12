package io.mango.infra.module.starter.topology;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ModuleSelfDeclarationEnvironmentPostProcessorTest {

    @Test
    void joinsModuleNamesWithCommaAndKeepsOrder() {
        assertThat(ModuleSelfDeclarationEnvironmentPostProcessor.joinModuleNames(
                List.of("mango-file", "mango-payment", "mango-system")))
                .isEqualTo("mango-file,mango-payment,mango-system");
    }

    @Test
    void skipsBlanksAndDuplicates() {
        assertThat(ModuleSelfDeclarationEnvironmentPostProcessor.joinModuleNames(
                List.of("mango-file", " ", "mango-file", "mango-payment")))
                .isEqualTo("mango-file,mango-payment");
    }
}
