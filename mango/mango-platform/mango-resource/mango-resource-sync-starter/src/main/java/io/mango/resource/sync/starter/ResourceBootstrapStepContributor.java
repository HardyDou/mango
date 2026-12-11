package io.mango.resource.sync.starter;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.mango.common.result.R;
import io.mango.infra.bootstrap.api.BootstrapExecutionContext;
import io.mango.infra.bootstrap.api.BootstrapPhase;
import io.mango.infra.bootstrap.api.BootstrapStep;
import io.mango.infra.bootstrap.api.BootstrapStepContributor;
import io.mango.infra.bootstrap.api.BootstrapStepResult;
import io.mango.infra.persistence.api.module.PersistenceModuleEnablement;
import io.mango.resource.api.ResourceDeclarationApi;
import io.mango.resource.api.command.RegisterResourceDeclarationsCommand;
import io.mango.resource.api.enums.ResourceApplyMode;
import io.mango.resource.support.config.ResourceRegistryProperties;
import io.mango.resource.support.declaration.ResourceDeclarationCollector;
import io.mango.resource.support.declaration.ResourceDeclarationCanonicalizer;
import io.mango.resource.support.declaration.ResourceModuleHasher;
import io.mango.resource.api.command.ResourceModuleManifestCommand;
import io.mango.resource.support.model.ResourceDeclaration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ResourceBootstrapStepContributor implements BootstrapStepContributor {

    private static final Logger LOG = LoggerFactory.getLogger(ResourceBootstrapStepContributor.class);

    private final ResourceRegistryProperties properties;
    private final ResourceDeclarationCollector collector;
    private final ResourceDeclarationApi declarationApi;
    private final ResourceManifestSerializer manifestSerializer;
    private final ResourceDeclarationCanonicalizer canonicalizer;
    private final ResourceManifestArtifactLoader artifactLoader;
    private final PersistenceModuleEnablement moduleEnablement;
    private final String applicationName;
    /**
     * 本应用提供的模块编码（支持 {@code prefix*} 前缀匹配）；为空表示不限制。
     */
    private final List<String> servedModules;

    public ResourceBootstrapStepContributor(ResourceRegistryProperties properties,
                                            ResourceDeclarationCollector collector,
                                            ResourceDeclarationApi declarationApi,
                                            ResourceManifestSerializer manifestSerializer,
                                            ResourceDeclarationCanonicalizer canonicalizer,
                                            String applicationName) {
        this(properties, collector, declarationApi, manifestSerializer, canonicalizer, null, null, applicationName);
    }

    public ResourceBootstrapStepContributor(ResourceRegistryProperties properties,
                                            ResourceDeclarationCollector collector,
                                            ResourceDeclarationApi declarationApi,
                                            ResourceManifestSerializer manifestSerializer,
                                            ResourceDeclarationCanonicalizer canonicalizer,
                                            ResourceManifestArtifactLoader artifactLoader,
                                            String applicationName) {
        this(properties, collector, declarationApi, manifestSerializer, canonicalizer, artifactLoader, null,
                applicationName);
    }

    @SuppressFBWarnings(value = "EI_EXPOSE_REP2",
            justification = "The contributor intentionally retains Spring-managed configuration and collaborators")
    public ResourceBootstrapStepContributor(ResourceRegistryProperties properties,
                                            ResourceDeclarationCollector collector,
                                            ResourceDeclarationApi declarationApi,
                                            ResourceManifestSerializer manifestSerializer,
                                            ResourceDeclarationCanonicalizer canonicalizer,
                                            ResourceManifestArtifactLoader artifactLoader,
                                            PersistenceModuleEnablement moduleEnablement,
                                            String applicationName) {
        this(properties, collector, declarationApi, manifestSerializer, canonicalizer, artifactLoader,
                moduleEnablement, applicationName, List.of());
    }

    @SuppressFBWarnings(value = "EI_EXPOSE_REP2",
            justification = "The contributor intentionally retains Spring-managed configuration and collaborators")
    public ResourceBootstrapStepContributor(ResourceRegistryProperties properties,
                                            ResourceDeclarationCollector collector,
                                            ResourceDeclarationApi declarationApi,
                                            ResourceManifestSerializer manifestSerializer,
                                            ResourceDeclarationCanonicalizer canonicalizer,
                                            ResourceManifestArtifactLoader artifactLoader,
                                            PersistenceModuleEnablement moduleEnablement,
                                            String applicationName,
                                            List<String> servedModules) {
        this.servedModules = servedModules == null ? List.of() : List.copyOf(servedModules);
        this.properties = properties;
        this.collector = collector;
        this.declarationApi = declarationApi;
        this.manifestSerializer = manifestSerializer;
        this.canonicalizer = canonicalizer;
        this.artifactLoader = artifactLoader;
        this.moduleEnablement = moduleEnablement;
        this.applicationName = applicationName;
    }

    @Override
    public List<BootstrapStep> contributeSteps() {
        PreparedDeclarations prepared = prepare();
        if (!properties.isEnabled() || prepared.declarationCount() == 0 && prepared.moduleCodes().isEmpty()) {
            return List.of();
        }
        return List.of(new ResourceStep("RESOURCE_REQUIRED", BootstrapPhase.EXPAND,
                        ResourceApplyMode.EXPAND, Set.of(), Set.of("FLYWAY_EXPAND"), prepared),
                new ResourceStep("RESOURCE_FINALIZE", BootstrapPhase.FINALIZE,
                        ResourceApplyMode.FINALIZE, Set.of("RESOURCE_REQUIRED"), Set.of(), prepared));
    }

    @Override
    public boolean supportsResourceBaselineBuild() {
        return true;
    }

    private PreparedDeclarations prepare() {
        if (artifactLoader != null) {
            var packaged = artifactLoader.load();
            if (packaged.isPresent()) {
                List<ResourceModuleManifestCommand> modules = enabledModules(packaged.get());
                List<String> moduleCodes = modules.stream()
                        .map(ResourceModuleManifestCommand::getModuleCode).sorted().toList();
                List<String> semanticInventory = modules.stream()
                        .map(module -> module.getModuleCode() + "=" + module.getModuleHash()).toList();
                int declarationCount = modules.stream()
                        .mapToInt(ResourceModuleManifestCommand::getDeclarationCount).sum();
                LOG.debug("Mango resource bootstrap build manifest loaded: modules={}, declarations={}",
                        moduleCodes, declarationCount);
                return new PreparedDeclarations(declarationCount, moduleCodes, "[]", modules,
                        semanticInventory);
            }
        }
        List<ResourceDeclaration> declarations = collector.collectBootstrap().stream()
                .sorted(Comparator.comparing(ResourceDeclaration::getId))
                .toList();
        List<String> moduleCodes = collector.managedBootstrapModuleCodes(declarations).stream().sorted().toList();
        List<ResourceModuleManifestCommand> moduleManifests = enabledModules(manifestSerializer.moduleManifests(
                declarations, moduleCodes, collector.managedBootstrapModuleDependencies(),
                new ResourceModuleHasher(canonicalizer)));
        List<String> semanticInventory = moduleManifests.stream()
                .map(module -> module.getModuleCode() + "=" + module.getModuleHash())
                .toList();
        PreparedDeclarations prepared = new PreparedDeclarations(declarations.size(), moduleCodes,
                manifestSerializer.serialize(declarations), moduleManifests, semanticInventory);
        LOG.debug("Mango resource bootstrap manifest computed: modules={}, declarations={}",
                prepared.moduleCodes(), prepared.declarationCount());
        return prepared;
    }

    private List<ResourceModuleManifestCommand> enabledModules(List<ResourceModuleManifestCommand> modules) {
        List<ResourceModuleManifestCommand> served = modules.stream()
                .filter(module -> servedByThisApplication(module.getModuleCode()))
                .toList();
        modules.stream()
                .filter(module -> !servedByThisApplication(module.getModuleCode()))
                .forEach(module -> LOG.info("Skipping packaged resource manifest of module served by another "
                                + "application: module={}, declarations={}, served={}",
                        module.getModuleCode(), module.getDeclarationCount(), servedModules));
        modules = served;
        if (moduleEnablement == null) {
            return modules;
        }
        List<ResourceModuleManifestCommand> enabled = modules.stream()
                .filter(module -> moduleEnablement.isEnabled(module.getModuleCode()))
                .toList();
        modules.stream()
                .filter(module -> !moduleEnablement.isEnabled(module.getModuleCode()))
                .forEach(module -> LOG.warn("Skipping packaged resource manifest of disabled module: module={}, "
                                + "declarations={}, reason={}", module.getModuleCode(), module.getDeclarationCount(),
                        moduleEnablement.skipReason(module.getModuleCode())
                                .orElse("(skip-reason not configured)")));
        return enabled;
    }

    private boolean servedByThisApplication(String moduleCode) {
        if (servedModules.isEmpty()) {
            return true;
        }
        for (String pattern : servedModules) {
            if (pattern.endsWith("*")
                    ? moduleCode.startsWith(pattern.substring(0, pattern.length() - 1))
                    : pattern.equals(moduleCode)) {
                return true;
            }
        }
        return false;
    }

    private String appCode() {
        return StringUtils.hasText(properties.getRemote().getAppCode())
                ? properties.getRemote().getAppCode().trim() : requireApplicationName();
    }

    private String serviceCode() {
        return StringUtils.hasText(properties.getRemote().getServiceCode())
                ? properties.getRemote().getServiceCode().trim() : requireApplicationName();
    }

    private String requireApplicationName() {
        if (!StringUtils.hasText(applicationName)) {
            throw new IllegalStateException("Resource bootstrap application name is required");
        }
        return applicationName.trim();
    }

    private final class ResourceStep implements BootstrapStep {

        private final String code;
        private final BootstrapPhase phase;
        private final ResourceApplyMode applyMode;
        private final Set<String> dependencies;
        private final Set<String> optionalDependencies;
        private final PreparedDeclarations prepared;

        private ResourceStep(String code, BootstrapPhase phase, ResourceApplyMode applyMode,
                             Set<String> dependencies, Set<String> optionalDependencies,
                             PreparedDeclarations prepared) {
            this.code = code;
            this.phase = phase;
            this.applyMode = applyMode;
            this.dependencies = dependencies;
            this.optionalDependencies = optionalDependencies;
            this.prepared = prepared;
        }

        @Override
        public String code() {
            return code;
        }

        @Override
        public BootstrapPhase phase() {
            return phase;
        }

        @Override
        public Set<String> dependencies() {
            return dependencies;
        }

        @Override
        public Set<String> optionalDependencies() {
            return optionalDependencies;
        }

        @Override
        public String fingerprintMaterial() {
            return "resource-v2|" + applyMode + "|" + appCode() + "|" + serviceCode() + "|"
                    + prepared.moduleCodes() + "|inventory=" + prepared.semanticInventory();
        }

        @Override
        public BootstrapStepResult execute(BootstrapExecutionContext context) {
            RegisterResourceDeclarationsCommand command = new RegisterResourceDeclarationsCommand();
            command.setAppCode(appCode());
            command.setServiceCode(serviceCode());
            command.setModuleCodes(prepared.moduleCodes());
            command.setDeclarations(prepared.json());
            command.setModuleManifests(prepared.moduleManifests());
            command.setEnvironmentKey(context.environmentKey());
            command.setGeneration(context.generation());
            command.setManifestFingerprint(context.manifestFingerprint());
            command.setFencingToken(context.fencingToken());
            command.setApplyMode(applyMode);
            R<Boolean> response = declarationApi.registerDeclarations(command);
            if (response == null || !response.isSuccess() || !Boolean.TRUE.equals(response.getData())) {
                throw new IllegalStateException("Resource bootstrap did not complete: mode=" + applyMode
                        + ", response=" + (response == null ? "null" : response.getMsg()));
            }
            return new BootstrapStepResult("Resource " + applyMode + " synchronized",
                    Map.of("declarations", prepared.declarationCount(),
                            "managedModules", prepared.moduleCodes().size()));
        }
    }

    private record PreparedDeclarations(
            int declarationCount,
            List<String> moduleCodes,
            String json,
            List<ResourceModuleManifestCommand> moduleManifests,
            List<String> semanticInventory) {
    }
}
