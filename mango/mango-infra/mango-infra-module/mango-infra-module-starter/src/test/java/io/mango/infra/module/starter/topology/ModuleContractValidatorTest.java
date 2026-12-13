package io.mango.infra.module.starter.topology;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.mango.infra.module.api.ModuleContractProvider;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ModuleContractValidatorTest {

    private static ModuleContractDeclarationLoader declarations(Map<String, String> declared) {
        return new ModuleContractDeclarationLoader() {
            @Override
            public Map<String, String> load() {
                return declared;
            }
        };
    }

    private static ObjectProvider<ModuleContractProvider> providers(Map<String, String> available) {
        List<ModuleContractProvider> list = List.of((ModuleContractProvider) () -> available);
        return new ObjectProvider<>() {
            @Override
            public ModuleContractProvider getObject(Object... args) {
                return list.get(0);
            }

            @Override
            public ModuleContractProvider getIfAvailable() {
                return list.get(0);
            }

            @Override
            public java.util.stream.Stream<ModuleContractProvider> orderedStream() {
                return list.stream();
            }
        };
    }

    @Test
    void acceptsMatchingContractVersions() {
        Map<String, String> declared = new LinkedHashMap<>();
        declared.put("mango-file", "1");

        ModuleContractValidator validator = new ModuleContractValidator(
                declarations(declared), providers(Map.of("mango-file", "1")), true);

        assertThatCode(validator::afterSingletonsInstantiated).doesNotThrowAnyException();
    }

    @Test
    void failsOnMismatchInStrictMode() {
        Map<String, String> declared = new LinkedHashMap<>();
        declared.put("mango-file", "2");

        ModuleContractValidator validator = new ModuleContractValidator(
                declarations(declared), providers(Map.of("mango-file", "1")), true);

        assertThatThrownBy(validator::afterSingletonsInstantiated)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("module mango-file declares contract 2")
                .hasMessageContaining("reports 1");
    }

    @Test
    void onlyWarnsOnMismatchByDefault() {
        Map<String, String> declared = new LinkedHashMap<>();
        declared.put("mango-file", "2");

        ModuleContractValidator validator = new ModuleContractValidator(
                declarations(declared), providers(Map.of("mango-file", "1")), false);

        assertThatCode(validator::afterSingletonsInstantiated).doesNotThrowAnyException();
    }

    @Test
    void ignoresDeclarationsThatNoInstanceReports() {
        Map<String, String> declared = new LinkedHashMap<>();
        declared.put("mango-payment", "1");

        ModuleContractValidator validator = new ModuleContractValidator(
                declarations(declared), providers(Map.of()), true);

        assertThatCode(validator::afterSingletonsInstantiated).doesNotThrowAnyException();
    }

    @Test
    void skipsWhenNothingIsDeclared() {
        ModuleContractValidator validator = new ModuleContractValidator(
                declarations(Map.of()), providers(Map.of("mango-file", "1")), true);

        assertThatCode(validator::afterSingletonsInstantiated).doesNotThrowAnyException();
    }
}
