package io.mango.infra.feign.starter;

import io.mango.infra.module.api.ModuleInfoResolver;
import org.springframework.beans.factory.ObjectProvider;

import java.util.function.Supplier;

/**
 * 多个 ModuleInfoResolver 并存时（例如都标了 primary）避免 getIfAvailable 抛歧义异常。
 */
final class ModuleInfoResolverSuppliers {

    private ModuleInfoResolverSuppliers() {
    }

    static Supplier<ModuleInfoResolver> prefer(Supplier<ModuleInfoResolver> preferred,
                                               ObjectProvider<ModuleInfoResolver> fallback) {
        return () -> {
            ModuleInfoResolver resolver = preferred.get();
            if (resolver != null) {
                return resolver;
            }
            try {
                return fallback.getIfAvailable();
            } catch (RuntimeException e) {
                return null;
            }
        };
    }
}
