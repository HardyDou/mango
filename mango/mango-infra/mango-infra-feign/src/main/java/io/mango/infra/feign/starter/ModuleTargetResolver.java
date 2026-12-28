package io.mango.infra.feign.starter;

import io.mango.infra.module.api.ModuleInfoResolver;
import org.springframework.beans.factory.ObjectProvider;

import java.net.URI;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Resolves Mango module names to real service targets for Feign calls.
 */
public class ModuleTargetResolver {

    private final Supplier<ModuleInfoResolver> resolverSupplier;

    public ModuleTargetResolver(ObjectProvider<ModuleInfoResolver> resolverProvider) {
        this.resolverSupplier = resolverProvider::getIfAvailable;
    }

    public ModuleTargetResolver(ModuleInfoResolver resolver) {
        this.resolverSupplier = () -> resolver;
    }

    public ModuleTargetResolver(Supplier<ModuleInfoResolver> resolverSupplier) {
        this.resolverSupplier = resolverSupplier;
    }

    /**
     * Resolve the deployment service URI of a Mango module.
     *
     * @param moduleName Mango module name.
     * @return service URI if module metadata exists.
     */
    public Optional<URI> resolveServiceUri(String moduleName) {
        return resolveModuleBaseUri(moduleName);
    }

    /**
     * Resolve the deployment service URI including configured context path.
     *
     * @param moduleName Mango module name.
     * @return service URI with context path if module metadata exists.
     */
    public Optional<URI> resolveModuleBaseUri(String moduleName) {
        if (moduleName == null || moduleName.isBlank()) {
            return Optional.empty();
        }
        ModuleInfoResolver resolver = resolverSupplier.get();
        if (resolver == null) {
            return Optional.empty();
        }
        return resolver.resolve(moduleName.trim())
                .map(moduleInfo -> URI.create("http://" + moduleInfo.serviceName() + moduleInfo.contextPath()));
    }

}
