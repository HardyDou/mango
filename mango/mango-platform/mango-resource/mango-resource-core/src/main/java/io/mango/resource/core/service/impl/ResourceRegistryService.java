package io.mango.resource.core.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.mango.common.exception.DependencyNotReadyException;
import io.mango.common.result.Require;
import io.mango.infra.bootstrap.api.BootstrapGenerationFence;
import io.mango.infra.bootstrap.api.BootstrapWriteAuthority;
import io.mango.resource.api.command.RegisterResourceDeclarationsCommand;
import io.mango.resource.api.command.ResourceModuleManifestCommand;
import io.mango.resource.api.enums.ResourceApplyMode;
import io.mango.resource.api.enums.ResourceCode;
import io.mango.resource.support.ResourceHandler;
import io.mango.resource.support.ResourceTypes;
import io.mango.resource.support.ResourceBaselinePolicy;
import io.mango.resource.support.ResourceTargetDispatcher;
import io.mango.resource.api.enums.ResourceFieldType;
import io.mango.resource.api.enums.ResourceStatus;
import io.mango.resource.api.enums.ResourceOwnership;
import io.mango.resource.api.enums.ResourceSyncMode;
import io.mango.resource.api.enums.ResourceSyncDisposition;
import io.mango.resource.api.enums.ResourceExecutionPhase;
import io.mango.resource.core.service.IResourceRegistryService;
import io.mango.resource.core.sync.ResourceContentHasher;
import io.mango.resource.core.validation.ResourceRegistryAssertions;
import io.mango.resource.core.sync.ResourceRegistryLock;
import io.mango.resource.core.sync.ResourceRegistryRepository;
import io.mango.resource.core.sync.ResourceRegistryRepository.ResourceRegistrySnapshot;
import io.mango.resource.core.sync.ResourceRegistryRow;
import io.mango.resource.core.sync.ResourceModuleReceiptRepository;
import io.mango.resource.core.diagnostic.ResourceModuleSyncStatusRegistry;
import io.mango.resource.core.diagnostic.ResourceModuleSyncStatusRegistry.ModuleObservation;
import io.mango.resource.support.model.ResourceDeclaration;
import io.mango.resource.support.model.ResourceField;
import io.mango.resource.support.model.ResourceSyncContext;
import io.mango.resource.support.model.ResourceSyncResult;
import io.mango.resource.support.config.ResourceRegistryProperties;
import io.mango.resource.support.declaration.ResourceDeclarationCollector;
import io.mango.resource.support.execution.ResourceHandlerInvoker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.SmartLifecycle;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.lang.management.ManagementFactory;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * 资源注册同步服务。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResourceRegistryService implements IResourceRegistryService, SmartLifecycle {

    private static final String LOCAL_APP_CODE = "local";
    private static final String LOCAL_SERVICE_CODE = "local";

    private final ResourceRegistryProperties properties;
    private final ResourceDeclarationCollector collector;
    private final ObjectProvider<ResourceHandler> handlers;
    private final ObjectProvider<ResourceTargetDispatcher> targetDispatchers;
    private final ResourceContentHasher hasher;
    private final ResourceRegistryRepository repository;
    private final ResourceModuleReceiptRepository moduleReceiptRepository;
    private final ResourceRegistryLock lock;
    private final ObjectMapper objectMapper;
    private final ResourceModuleSyncStatusRegistry moduleSyncStatusRegistry;
    private final ObjectProvider<BootstrapGenerationFence> generationFences;
    private final ResourceHandlerInvoker handlerInvoker = new ResourceHandlerInvoker();
    private final Object lifecycleMonitor = new Object();
    private volatile boolean running = true;
    private int inFlightOperations;

    private enum VisitState {
        VISITING,
        VISITED
    }

    @Override
    public void sync() {
        sync(false);
    }

    @Override
    public void sync(boolean force) {
        if (!beginOperation()) {
            log.info("Mango resource registry sync skipped: application is shutting down");
            return;
        }
        try {
            syncWhileRunning(force);
        } finally {
            endOperation();
        }
    }

    private void syncWhileRunning(boolean force) {
        invalidateDiagnosticStatus("RESOURCE_SYNC_ATTEMPT_STARTED");
        try {
            if (!properties.isEnabled()) {
                invalidateDiagnosticStatus("RESOURCE_SYNC_DISABLED");
                log.info("Mango resource registry sync disabled");
                return;
            }
            String owner = resolveOwner();
            ResourceRegistryLock.LeaseSession lease = lock.tryLock(
                    owner, properties.getLockTtlSeconds()).orElse(null);
            if (lease == null) {
                invalidateDiagnosticStatus("RESOURCE_SYNC_LOCK_NOT_ACQUIRED");
                log.info("Mango resource registry sync skipped: lock is held by another instance");
                return;
            }
            try {
                doSync(force);
            } finally {
                lease.close();
            }
        } catch (RuntimeException exception) {
            failObservedDiagnosticStatus("RESOURCE_SYNC_FAILED");
            Require.rethrow(exception);
        }
    }

    boolean syncRemote(List<ResourceDeclaration> declarations) {
        return syncRemote(LOCAL_APP_CODE, LOCAL_SERVICE_CODE, declarations);
    }

    boolean syncRemote(String appCode, String serviceCode, List<ResourceDeclaration> declarations) {
        return syncRemote(appCode, serviceCode, List.of(), declarations);
    }

    boolean syncRemote(String appCode, String serviceCode, List<String> managedModuleCodes,
                       List<ResourceDeclaration> declarations) {
        return syncRemote(appCode, serviceCode, managedModuleCodes, declarations, true);
    }

    boolean syncRemote(String appCode, String serviceCode, List<String> managedModuleCodes,
                       List<ResourceDeclaration> declarations, boolean disableMissingResources) {
        return syncRemote(appCode, serviceCode, managedModuleCodes, declarations,
                disableMissingResources, false, false);
    }

    private boolean syncRemote(String appCode, String serviceCode, List<String> managedModuleCodes,
                               List<ResourceDeclaration> declarations, boolean disableMissingResources,
                               boolean reclaimUnknownOwnership, boolean physicalDelete) {
        if (!beginOperation()) {
            log.info("Mango resource registry remote sync deferred: application is shutting down");
            return false;
        }
        try {
            return syncRemoteWhileRunning(appCode, serviceCode, managedModuleCodes, declarations,
                    disableMissingResources, reclaimUnknownOwnership, physicalDelete);
        } finally {
            endOperation();
        }
    }

    private boolean syncRemoteWhileRunning(String appCode, String serviceCode, List<String> managedModuleCodes,
                                           List<ResourceDeclaration> declarations,
                                           boolean disableMissingResources,
                                           boolean reclaimUnknownOwnership,
                                           boolean physicalDelete) {
        invalidateDiagnosticStatus("RESOURCE_SYNC_ATTEMPT_STARTED");
        try {
            requireText(appCode, "Resource remote appCode is required");
            requireText(serviceCode, "Resource remote serviceCode is required");
            if (!properties.isEnabled()) {
                invalidateDiagnosticStatus("RESOURCE_SYNC_DISABLED");
                log.info("Mango resource registry remote sync disabled");
                return true;
            }
            String owner = resolveOwner();
            ResourceRegistryLock.LeaseSession lease = lock.tryLock(
                    owner, properties.getLockTtlSeconds()).orElse(null);
            if (lease == null) {
                invalidateDiagnosticStatus("RESOURCE_SYNC_LOCK_NOT_ACQUIRED");
                log.info("Mango resource registry remote sync deferred: lock is held by another instance");
                return false;
            }
            try {
                doSync(appCode.trim(), serviceCode.trim(), declarations, managedModuleCodes, false,
                        disableMissingResources, reclaimUnknownOwnership, physicalDelete);
                return true;
            } finally {
                lease.close();
            }
        } catch (RuntimeException exception) {
            failObservedDiagnosticStatus("RESOURCE_SYNC_FAILED");
            return Require.rethrow(exception);
        }
    }

    @Override
    public Boolean registerDeclarations(RegisterResourceDeclarationsCommand command) {
        RegisterResourceDeclarationsCommand validatedCommand = Require.nonNull(
                command, ResourceCode.RESOURCE_INVALID, "资源声明注册命令不能为空");
        Require.notBlank(validatedCommand.getAppCode(), ResourceCode.RESOURCE_INVALID, "来源应用不能为空");
        Require.notBlank(validatedCommand.getServiceCode(), ResourceCode.RESOURCE_INVALID, "来源服务不能为空");
        if (!StringUtils.hasText(validatedCommand.getEnvironmentKey())
                && validatedCommand.getGeneration() == null
                && validatedCommand.getFencingToken() == null) {
            return registerParticipantDeclarations(validatedCommand);
        }
        Require.notBlank(validatedCommand.getEnvironmentKey(), ResourceCode.RESOURCE_INVALID,
                "Bootstrap 环境标识不能为空");
        long validatedGeneration = Require.nonNull(
                validatedCommand.getGeneration(), ResourceCode.RESOURCE_INVALID, "Release generation 不能为空");
        Require.isTrue(validatedGeneration > 0, ResourceCode.RESOURCE_INVALID, "Release generation 必须大于0");
        Require.notBlank(validatedCommand.getManifestFingerprint(), ResourceCode.RESOURCE_INVALID,
                "Manifest fingerprint 不能为空");
        long fencingToken = Require.nonNull(
                validatedCommand.getFencingToken(), ResourceCode.RESOURCE_INVALID, "Fencing token 不能为空");
        ResourceApplyMode validatedApplyMode = Require.nonNull(
                validatedCommand.getApplyMode(), ResourceCode.RESOURCE_INVALID, "Resource apply mode 不能为空");
        BootstrapGenerationFence generationFence = Require.nonNull(
                generationFences.getIfAvailable(), ResourceCode.RESOURCE_INVALID, "Bootstrap generation fence 未启用");
        BootstrapWriteAuthority writeAuthority = new BootstrapWriteAuthority(
                validatedCommand.getEnvironmentKey(), validatedGeneration, validatedCommand.getManifestFingerprint(),
                fencingToken);
        generationFence.assertAuthoritative(writeAuthority);
        if (!validatedCommand.getModuleManifests().isEmpty()
                && validatedApplyMode != ResourceApplyMode.EVENTUAL) {
            return registerModuleManifests(validatedCommand, validatedApplyMode, generationFence, writeAuthority);
        }
        List<ResourceDeclaration> declarations = parseDeclarations(validatedCommand.getDeclarations());
        List<String> moduleCodes = validatedCommand.getModuleCodes() == null
                ? List.of() : List.copyOf(validatedCommand.getModuleCodes());
        Require.isTrue(!declarations.isEmpty() || !moduleCodes.isEmpty(),
                ResourceCode.RESOURCE_INVALID, "资源声明和管理模块不能同时为空");
        List<ResourceDeclaration> selectedDeclarations = selectDeclarations(declarations, validatedApplyMode);
        boolean synchronizedNow = syncRemote(
                validatedCommand.getAppCode(), validatedCommand.getServiceCode(), moduleCodes, selectedDeclarations,
                validatedApplyMode == ResourceApplyMode.FINALIZE,
                validatedApplyMode == ResourceApplyMode.FINALIZE,
                validatedApplyMode == ResourceApplyMode.FINALIZE);
        if (!synchronizedNow) {
            return Boolean.FALSE;
        }
        log.info("Mango resource remote declarations registered: appCode={}, serviceCode={}, count={}",
                validatedCommand.getAppCode(), validatedCommand.getServiceCode(), declarations.size());
        return Boolean.TRUE;
    }

    /**
     * 参与方应用（没有 Bootstrap 写权限，例如无库的独立服务）注册自己的声明：只做增量登记，
     * 不参与代际、不做缺失回收；调用方身份由内部调用令牌保证。
     */
    private Boolean registerParticipantDeclarations(RegisterResourceDeclarationsCommand command) {
        List<String> moduleCodes = command.getModuleCodes() == null
                ? List.of() : List.copyOf(command.getModuleCodes());
        Require.isTrue(!moduleCodes.isEmpty(), ResourceCode.RESOURCE_INVALID,
                "参与方注册必须声明自己管理的模块");
        ResourceApplyMode applyMode = command.getApplyMode() == null
                ? ResourceApplyMode.EXPAND : command.getApplyMode();
        Require.isTrue(applyMode == ResourceApplyMode.EXPAND || applyMode == ResourceApplyMode.EVENTUAL,
                ResourceCode.RESOURCE_INVALID, "参与方注册只支持 EXPAND 或 EVENTUAL 模式");
        List<ResourceDeclaration> declarations = parseDeclarations(command.getDeclarations());
        List<ResourceDeclaration> selected = selectDeclarations(declarations, applyMode);
        boolean synchronizedNow = syncRemote(command.getAppCode(), command.getServiceCode(), moduleCodes,
                selected, false, false, false);
        if (synchronizedNow) {
            log.info("Mango resource declarations registered by participant: appCode={}, serviceCode={}, "
                    + "modules={}, count={}", command.getAppCode(), command.getServiceCode(), moduleCodes,
                    selected.size());
        }
        return synchronizedNow;
    }

    private Boolean registerModuleManifests(RegisterResourceDeclarationsCommand command,
                                            ResourceApplyMode applyMode,
                                            BootstrapGenerationFence generationFence,
                                            BootstrapWriteAuthority writeAuthority) {
        if (!beginOperation()) {
            log.info("Mango resource module coordination deferred: application is shutting down");
            return Boolean.FALSE;
        }
        try {
            return registerModuleManifestsWhileRunning(command, applyMode, generationFence, writeAuthority);
        } finally {
            endOperation();
        }
    }

    private Boolean registerModuleManifestsWhileRunning(RegisterResourceDeclarationsCommand command,
                                                        ResourceApplyMode applyMode,
                                                        BootstrapGenerationFence generationFence,
                                                        BootstrapWriteAuthority writeAuthority) {
        invalidateDiagnosticStatus("RESOURCE_SYNC_ATTEMPT_STARTED");
        if (!properties.isEnabled()) {
            invalidateDiagnosticStatus("RESOURCE_SYNC_DISABLED");
            log.info("Mango resource module coordination disabled");
            return Boolean.TRUE;
        }
        List<ResourceModuleManifestCommand> orderedModules =
                orderModuleManifests(command.getModuleManifests(), moduleReceiptRepository.registeredModuleCodes());
        String owner = resolveOwner();
        ResourceRegistryLock.LeaseSession lease = lock.tryLock(
                owner, properties.getLockTtlSeconds()).orElse(null);
        if (lease == null) {
            invalidateDiagnosticStatus("RESOURCE_SYNC_LOCK_NOT_ACQUIRED");
            log.info("Mango resource module coordination deferred: lock is held by another instance");
            return Boolean.FALSE;
        }
        try {
            long startedNanos = System.nanoTime();
            List<FinalizeModuleWork> finalizeWorks = new ArrayList<>();
            ModuleProcessingSummary summary = processPendingModules(
                    command, applyMode, generationFence, writeAuthority, orderedModules, finalizeWorks);
            int skipped = summary.skipped();
            int applied = summary.applied();
            if (applyMode == ResourceApplyMode.FINALIZE) {
                // Only after the whole snapshot is known to be applicable may the second pass
                // reclaim omitted resources.
                for (FinalizeModuleWork work : finalizeWorks) {
                    generationFence.assertAuthoritative(writeAuthority);
                    ResourceModuleManifestCommand module = work.module();
                    doSync(command.getAppCode(), command.getServiceCode(), work.declarations(),
                            List.of(module.getModuleCode()), false, true, true, true);
                }
                // Do not write any new FINALIZED receipt until every module cleanup has succeeded.
                for (FinalizeModuleWork work : finalizeWorks) {
                    generationFence.assertAuthoritative(writeAuthority);
                    ResourceModuleManifestCommand module = work.module();
                    if (!work.receiptSatisfied()) {
                        moduleReceiptRepository.recordSuccess(
                                command.getEnvironmentKey(), command.getAppCode(), command.getServiceCode(),
                                module.getModuleCode(), module.getModuleHash(), command.getGeneration(),
                                command.getManifestFingerprint(), applyMode, module.getDeclarationCount());
                        applied++;
                        log.info("Mango resource module applied: module={}, mode={}, declarations={}, hash={}, durationMs={}",
                                module.getModuleCode(), applyMode, module.getDeclarationCount(), module.getModuleHash(),
                                elapsedMillis(startedNanos));
                    } else {
                        skipped++;
                        log.info("Mango resource module reconciled from receipt: module={}, mode={}, hash={}, durationMs={}",
                                module.getModuleCode(), applyMode, module.getModuleHash(),
                                elapsedMillis(startedNanos));
                    }
                }
            }
            log.info("Mango resource module coordination complete: mode={}, modules={}, applied={}, skipped={}, durationMs={}",
                    applyMode, orderedModules.size(), applied, skipped, elapsedMillis(startedNanos));
            return Boolean.TRUE;
        } catch (RuntimeException exception) {
            failObservedDiagnosticStatus("RESOURCE_SYNC_FAILED");
            return Require.rethrow(exception);
        } finally {
            lease.close();
        }
    }

    private ModuleProcessingSummary processPendingModules(
            RegisterResourceDeclarationsCommand command,
            ResourceApplyMode applyMode,
            BootstrapGenerationFence generationFence,
            BootstrapWriteAuthority writeAuthority,
            List<ResourceModuleManifestCommand> orderedModules,
            List<FinalizeModuleWork> finalizeWorks) {
        int skipped = 0;
        int applied = 0;
        List<ResourceModuleManifestCommand> pending = new ArrayList<>(orderedModules);
        while (!pending.isEmpty()) {
            List<ResourceModuleManifestCommand> deferred = new ArrayList<>();
            DependencyNotReadyException deferredFailure = null;
            boolean progressed = false;
            for (ResourceModuleManifestCommand module : pending) {
                ModuleProcessingResult result = processModule(
                        command, applyMode, generationFence, writeAuthority, module, finalizeWorks);
                if (result.deferred()) {
                    deferred.add(module);
                    if (deferredFailure == null) {
                        deferredFailure = result.failure();
                    }
                } else {
                    progressed = true;
                    skipped += result.skipped() ? 1 : 0;
                    applied += result.applied() ? 1 : 0;
                }
            }
            if (deferred.isEmpty()) {
                break;
            }
            if (!progressed) {
                return Require.rethrow(deferredFailure);
            }
            pending = deferred;
        }
        return new ModuleProcessingSummary(skipped, applied);
    }

    private ModuleProcessingResult processModule(
            RegisterResourceDeclarationsCommand command,
            ResourceApplyMode applyMode,
            BootstrapGenerationFence generationFence,
            BootstrapWriteAuthority writeAuthority,
            ResourceModuleManifestCommand module,
            List<FinalizeModuleWork> finalizeWorks) {
        generationFence.assertAuthoritative(writeAuthority);
        long moduleStartedNanos = System.nanoTime();
        try {
            List<ResourceDeclaration> declarations = applyMode == ResourceApplyMode.FINALIZE
                    ? parseDeclarations(module.getDeclarations()) : null;
            if (declarations != null) {
                validateModuleManifest(module, declarations);
            }
            boolean receiptSatisfied = moduleReceiptRepository.isSatisfied(
                    command.getEnvironmentKey(), command.getAppCode(), command.getServiceCode(),
                    module.getModuleCode(), module.getModuleHash(), applyMode);
            if (applyMode != ResourceApplyMode.FINALIZE && receiptSatisfied) {
                log.info("Mango resource module skipped: module={}, mode={}, hash={}, durationMs={}",
                        module.getModuleCode(), applyMode, module.getModuleHash(), elapsedMillis(moduleStartedNanos));
                return new ModuleProcessingResult(false, true, false, null);
            }
            if (declarations == null) {
                declarations = parseDeclarations(module.getDeclarations());
                validateModuleManifest(module, declarations);
            }
            List<ResourceDeclaration> selectedDeclarations = selectDeclarations(declarations, applyMode);
            if (applyMode == ResourceApplyMode.FINALIZE) {
                // Defer all missing-resource cleanup until every module in this FINALIZE snapshot has synchronized.
                if (!receiptSatisfied) {
                    doSync(command.getAppCode(), command.getServiceCode(), selectedDeclarations,
                            List.of(module.getModuleCode()), false, false);
                }
                finalizeWorks.add(new FinalizeModuleWork(module, selectedDeclarations, receiptSatisfied));
                return new ModuleProcessingResult(false, false, false, null);
            }
            doSync(command.getAppCode(), command.getServiceCode(), selectedDeclarations,
                    List.of(module.getModuleCode()), false, false);
            generationFence.assertAuthoritative(writeAuthority);
            moduleReceiptRepository.recordSuccess(
                    command.getEnvironmentKey(), command.getAppCode(), command.getServiceCode(),
                    module.getModuleCode(), module.getModuleHash(), command.getGeneration(),
                    command.getManifestFingerprint(), applyMode, declarations.size());
            log.info("Mango resource module applied: module={}, mode={}, declarations={}, hash={}, durationMs={}",
                    module.getModuleCode(), applyMode, declarations.size(), module.getModuleHash(),
                    elapsedMillis(moduleStartedNanos));
            return new ModuleProcessingResult(false, false, true, null);
        } catch (DependencyNotReadyException exception) {
            log.info("Mango resource module deferred until dependency is ready: module={}, reason={}",
                    module.getModuleCode(), exception.getMessage());
            return new ModuleProcessingResult(true, false, false, exception);
        }
    }

    private record ModuleProcessingSummary(int skipped, int applied) {
    }

    private record ModuleProcessingResult(boolean deferred, boolean skipped, boolean applied,
                                          DependencyNotReadyException failure) {
    }

    private record FinalizeModuleWork(ResourceModuleManifestCommand module,
                                       List<ResourceDeclaration> declarations,
                                       boolean receiptSatisfied) {
    }

    private void validateModuleManifest(ResourceModuleManifestCommand module,
                                        List<ResourceDeclaration> declarations) {
        Require.isTrue(module.getDeclarationCount() == declarations.size(), ResourceCode.RESOURCE_INVALID,
                "Resource 模块声明数量不匹配: " + module.getModuleCode());
        Require.isTrue(declarations.stream().allMatch(
                        declaration -> module.getModuleCode().equals(declaration.getModuleCode())),
                ResourceCode.RESOURCE_INVALID, "Resource 声明不属于模块: " + module.getModuleCode());
        String actualHash = hasher.moduleHash(module.getModuleCode(), module.getDependencies(), declarations);
        Require.isTrue(actualHash.equals(module.getModuleHash()), ResourceCode.RESOURCE_INVALID,
                "Resource 模块 Hash 不匹配: " + module.getModuleCode());
    }

    private List<ResourceModuleManifestCommand> orderModuleManifests(
            List<ResourceModuleManifestCommand> manifests, Set<String> installedModules) {
        Map<String, ResourceModuleManifestCommand> byCode = new LinkedHashMap<>();
        for (ResourceModuleManifestCommand manifest : manifests) {
            Require.notNull(manifest, ResourceCode.RESOURCE_INVALID, "Resource 模块清单不能为空");
            requireText(manifest.getModuleCode(), "Resource moduleCode is required");
            Require.isTrue(manifest.getModuleHash() != null && manifest.getModuleHash().matches("[0-9a-f]{64}"),
                    ResourceCode.RESOURCE_INVALID, "Resource moduleHash is invalid: " + manifest.getModuleCode());
            Require.isTrue(manifest.getDeclarationCount() >= 0, ResourceCode.RESOURCE_INVALID,
                    "Resource declarationCount is invalid: " + manifest.getModuleCode());
            requireText(manifest.getDeclarations(), "Resource module declarations are required: "
                    + manifest.getModuleCode());
            ResourceModuleManifestCommand previous = byCode.put(manifest.getModuleCode(), manifest);
            Require.isTrue(previous == null, ResourceCode.RESOURCE_CONFLICT,
                    "Resource module manifest duplicated: " + manifest.getModuleCode());
        }
        List<ResourceModuleManifestCommand> ordered = new ArrayList<>();
        Map<String, VisitState> states = new HashMap<>();
        byCode.keySet().stream().sorted().forEach(moduleCode -> visitModule(
                moduleCode, byCode, installedModules, states, ordered, new ArrayList<>()));
        return ordered;
    }

    private void visitModule(String moduleCode,
                             Map<String, ResourceModuleManifestCommand> byCode,
                             Set<String> installedModules,
                             Map<String, VisitState> states,
                             List<ResourceModuleManifestCommand> ordered,
                             List<String> path) {
        VisitState state = states.get(moduleCode);
        if (state == VisitState.VISITED) {
            return;
        }
        if (state == VisitState.VISITING) {
            path.add(moduleCode);
            Require.isTrue(false, ResourceCode.RESOURCE_CONFLICT,
                    "Resource 模块依赖存在循环: " + String.join(" -> ", path));
        }
        states.put(moduleCode, VisitState.VISITING);
        path.add(moduleCode);
        ResourceModuleManifestCommand module = byCode.get(moduleCode);
        module.getDependencies().stream().distinct().sorted()
                .forEach(dependency -> {
                    // 依赖可能属于另一个服务（微服务拓扑），那种情况只要同环境里已装好即可，不在本次负载里排。
                    Require.isTrue(byCode.containsKey(dependency) || installedModules.contains(dependency),
                            ResourceCode.RESOURCE_INVALID,
                            "Resource 模块依赖缺失: " + moduleCode + " -> " + dependency);
                    if (byCode.containsKey(dependency)) {
                        visitModule(dependency, byCode, installedModules, states, ordered, new ArrayList<>(path));
                    }
                });
        states.put(moduleCode, VisitState.VISITED);
        ordered.add(module);
    }

    private static long elapsedMillis(long startedNanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos);
    }

    private List<ResourceDeclaration> selectDeclarations(
            List<ResourceDeclaration> declarations, ResourceApplyMode applyMode) {
        return declarations.stream().filter(declaration -> switch (applyMode) {
            case EXPAND -> declaration.getExecutionPhase() == null
                    || declaration.getExecutionPhase() == ResourceExecutionPhase.BOOTSTRAP_REQUIRED;
            case EVENTUAL -> declaration.getExecutionPhase() == ResourceExecutionPhase.RUNTIME_EVENTUAL;
            case FINALIZE -> declaration.getExecutionPhase() != ResourceExecutionPhase.MANUAL;
        }).toList();
    }

    @Override
    public void deleteResource(String resourceId, boolean physical) {
        Require.notBlank(resourceId, ResourceCode.RESOURCE_INVALID, "Resource id is required");
        if (!beginOperation()) {
            log.info("Mango resource registry delete skipped: application is shutting down, resourceId={}",
                    resourceId);
            return;
        }
        try {
            deleteResourceWhileRunning(resourceId, physical);
        } finally {
            endOperation();
        }
    }

    @Override
    public String createManagedResource(ResourceDeclaration declaration) {
        ResourceDeclaration validated = Require.nonNull(
                declaration, ResourceCode.RESOURCE_INVALID, "资源声明不能为空");
        if (!beginOperation()) {
            log.info("Mango resource managed create deferred: application is shutting down");
            return null;
        }
        try {
            return createManagedResourceWhileRunning(validated);
        } finally {
            endOperation();
        }
    }

    private String createManagedResourceWhileRunning(ResourceDeclaration declaration) {
        invalidateDiagnosticStatus("RESOURCE_SYNC_ATTEMPT_STARTED");
        if (!properties.isEnabled()) {
            invalidateDiagnosticStatus("RESOURCE_SYNC_DISABLED");
            log.info("Mango resource managed create disabled");
            return null;
        }
        String owner = resolveOwner();
        ResourceRegistryLock.LeaseSession lease = lock.tryLock(
                owner, properties.getLockTtlSeconds()).orElse(null);
        if (lease == null) {
            invalidateDiagnosticStatus("RESOURCE_SYNC_LOCK_NOT_ACQUIRED");
            log.info("Mango resource managed create skipped: lock is held by another instance");
            return null;
        }
        try {
            applySource(declaration, LOCAL_APP_CODE, LOCAL_SERVICE_CODE);
            validateRequired(declaration);
            Require.notNull(declaration.getSyncMode(), ResourceCode.RESOURCE_INVALID,
                    "资源同步模式不能为空: " + declaration.getId());
            Require.notNull(declaration.getStatus(), ResourceCode.RESOURCE_INVALID,
                    "资源状态不能为空: " + declaration.getId());
            Map<String, ResourceHandler> handlerMap = loadHandlers();
            ResourceRegistryRow existing = repository.findByTypeAndBizKey(
                    declaration.getResourceType(), declaration.getBizKey());
            ResourceRegistryAssertions.requireNull(existing, ResourceCode.RESOURCE_CONFLICT,
                    "资源已存在: " + declaration.getResourceType() + ":" + declaration.getBizKey());
            ResourceSyncResult result = upsertSingleTarget(declaration, handlerMap);
            Require.notNull(result, ResourceCode.RESOURCE_SYNC_FAILED,
                    "资源处理器未返回同步结果: " + declaration.getId());
            assertOperationCanContinue();
            String hash = hasher.hash(declaration);
            Long rowId = repository.insert(declaration, hash, result.getTargetId(), result.getTargetTable());
            repository.updateOwnership(repository.findByResourceId(declaration.getId()),
                    ResourceOwnership.MANUAL_TAKEOVER);
            repository.insertSyncLog(rowId, "CREATE", "SUCCESS", result.getMessage());
            repository.insertChangeLog(rowId, "CREATE", null, toJson(declaration));
            log.info("Mango resource managed record created: resourceId={}, type={}, bizKey={}",
                    declaration.getId(), declaration.getResourceType(), declaration.getBizKey());
            return declaration.getId();
        } catch (RuntimeException exception) {
            failObservedDiagnosticStatus("RESOURCE_SYNC_FAILED");
            return Require.rethrow(exception);
        } finally {
            lease.close();
        }
    }

    @Override
    public void updateResourceSyncMode(String resourceId, ResourceSyncMode syncMode) {
        Require.notBlank(resourceId, ResourceCode.RESOURCE_INVALID, "Resource id is required");
        Require.notNull(syncMode, ResourceCode.RESOURCE_INVALID, "Resource sync mode is required");
        if (!beginOperation()) {
            log.info("Mango resource sync mode update deferred: application is shutting down");
            return;
        }
        try {
            updateResourceSyncModeWhileRunning(resourceId, syncMode);
        } finally {
            endOperation();
        }
    }

    private void updateResourceSyncModeWhileRunning(String resourceId, ResourceSyncMode syncMode) {
        if (!properties.isEnabled()) {
            log.info("Mango resource sync mode update skipped: registry disabled, resourceId={}", resourceId);
            return;
        }
        String owner = resolveOwner();
        ResourceRegistryLock.LeaseSession lease = lock.tryLock(
                owner, properties.getLockTtlSeconds()).orElse(null);
        if (lease == null) {
            log.info("Mango resource sync mode update skipped: lock is held by another instance");
            return;
        }
        try {
            ResourceRegistryRow row = repository.findByResourceId(resourceId);
            Require.notNull(row, ResourceCode.RESOURCE_NOT_FOUND, "资源注册记录不存在: " + resourceId);
            String before = toJson(row);
            repository.updateSyncMode(row, syncMode.name());
            repository.updateOwnership(row, syncMode == ResourceSyncMode.SYNC_ONCE
                    ? ResourceOwnership.MANUAL_TAKEOVER : ResourceOwnership.RESOURCE_MANAGED);
            ResourceRegistryRow updated = repository.findByResourceId(resourceId);
            repository.insertSyncLog(row.getId(), "SYNC_MODE", "SUCCESS",
                    "Resource sync mode is " + syncMode.name());
            repository.insertChangeLog(row.getId(), "SYNC_MODE", before, toJson(updated));
        } finally {
            lease.close();
        }
    }

    private void deleteResourceWhileRunning(String resourceId, boolean physical) {
        Require.notBlank(resourceId, ResourceCode.RESOURCE_INVALID, "Resource id is required");
        if (!properties.isEnabled()) {
            log.info("Mango resource registry delete skipped: registry disabled, resourceId={}", resourceId);
            return;
        }
        String owner = resolveOwner();
        ResourceRegistryLock.LeaseSession lease = lock.tryLock(owner, properties.getLockTtlSeconds()).orElse(null);
        if (lease == null) {
            log.info("Mango resource registry delete skipped: lock is held by another instance");
            return;
        }
        try {
            doDeleteResource(resourceId, physical);
        } finally {
            lease.close();
        }
    }

    private void doSync(boolean force) {
        Map<String, ResourceHandler> handlerMap = loadHandlers();
        List<ResourceDeclaration> declarations = dedupeLocalDeclarations(collector.collect());
        doSync(LOCAL_APP_CODE, LOCAL_SERVICE_CODE, declarations, handlerMap,
                collector.managedModuleCodes(declarations), force);
    }

    private void doSync(String appCode, String serviceCode, List<ResourceDeclaration> declarations,
                        List<String> managedModuleCodes, boolean force, boolean disableMissingResources) {
        doSync(appCode, serviceCode, declarations, managedModuleCodes, force, disableMissingResources,
                false, false);
    }

    private void doSync(String appCode, String serviceCode, List<ResourceDeclaration> declarations,
                        List<String> managedModuleCodes, boolean force, boolean disableMissingResources,
                        boolean reclaimUnknownOwnership, boolean physicalDelete) {
        Map<String, ResourceHandler> handlerMap = loadHandlers();
        List<ResourceDeclaration> safeDeclarations = declarations;
        if (safeDeclarations == null) {
            safeDeclarations = List.of();
        }
        Set<String> modules = new HashSet<>(declarationModuleCodes(safeDeclarations));
        if (managedModuleCodes != null) {
            managedModuleCodes.stream()
                    .filter(StringUtils::hasText)
                    .map(String::trim)
                    .forEach(modules::add);
        }
        doSync(appCode, serviceCode, safeDeclarations, handlerMap, modules, force, disableMissingResources,
                reclaimUnknownOwnership, physicalDelete);
    }

    private void doSync(String appCode, String serviceCode, List<ResourceDeclaration> declarations,
                        Map<String, ResourceHandler> handlerMap,
                        Set<String> managedModuleCodes, boolean force) {
        doSync(appCode, serviceCode, declarations, handlerMap, managedModuleCodes, force, true);
    }

    private void doSync(String appCode, String serviceCode, List<ResourceDeclaration> declarations,
                        Map<String, ResourceHandler> handlerMap,
                        Set<String> managedModuleCodes, boolean force, boolean disableMissingResources) {
        doSync(appCode, serviceCode, declarations, handlerMap, managedModuleCodes, force,
                disableMissingResources, false, false);
    }

    private void doSync(String appCode, String serviceCode, List<ResourceDeclaration> declarations,
                        Map<String, ResourceHandler> handlerMap,
                        Set<String> managedModuleCodes, boolean force, boolean disableMissingResources,
                        boolean reclaimUnknownOwnership, boolean physicalDelete) {
        assertOperationCanContinue();
        declarations.forEach(declaration -> applySource(declaration, appCode, serviceCode));
        Map<String, ModuleObservation> observations = observeDeclarations(declarations);
        recordDiagnosticRunning(observations, managedModuleCodes);
        try {
            validateDeclarations(declarations);
            ResourceRegistrySnapshot registrySnapshot = repository.loadSnapshot(declarations);
            List<ResourceDeclaration> effectiveDeclarations =
                    excludeManagedShadowedDeclarations(declarations, registrySnapshot);
            validateRegistryConflicts(effectiveDeclarations, registrySnapshot);
            Set<String> seenResourceIds = new HashSet<>();
            Set<String> seenBizKeys = new HashSet<>();
            List<ResourceDeclaration> activeDeclarations = new ArrayList<>();
            for (ResourceDeclaration declaration : effectiveDeclarations) {
                assertOperationCanContinue();
                seenResourceIds.add(declaration.getId());
                seenBizKeys.add(resourceIdentity(declaration.getResourceType(), declaration.getBizKey()));
                if (isDeprecated(declaration)) {
                    syncDeprecated(declaration, force, registrySnapshot);
                } else if (isDisabled(declaration)) {
                    syncOne(declaration, handlerMap, force, registrySnapshot);
                } else {
                    activeDeclarations.add(declaration);
                }
            }
            syncActiveBatch(activeDeclarations, handlerMap, force, registrySnapshot);
            if (disableMissingResources) {
                disableMissing(appCode, serviceCode, managedModuleCodes, seenResourceIds, seenBizKeys,
                        declaredCountByModule(effectiveDeclarations), handlerMap,
                        reclaimUnknownOwnership, physicalDelete, reclaimUnknownOwnership && physicalDelete);
            }
            observeDiagnosticCompletion(observations, declarations, handlerMap);
            log.info("Mango resource registry sync complete: declarations={}, effective={}",
                    declarations.size(), effectiveDeclarations.size());
        } catch (RuntimeException exception) {
            recordDiagnosticFailure(observations, "RESOURCE_SYNC_FAILED");
            Require.rethrow(exception);
        }
    }

    private Map<String, ModuleObservation> observeDeclarations(List<ResourceDeclaration> declarations) {
        try {
            return moduleSyncStatusRegistry.observations(declarations);
        } catch (RuntimeException observationFailure) {
            log.warn("Mango resource synchronization diagnostic observation failed before synchronization",
                    observationFailure);
            return Map.of();
        }
    }

    private void observeDiagnosticCompletion(
            Map<String, ModuleObservation> observations,
            List<ResourceDeclaration> declarations,
            Map<String, ResourceHandler> handlerMap) {
        if (observations.isEmpty()) {
            return;
        }
        try {
            ResourceRegistrySnapshot completedSnapshot = repository.loadSnapshot(declarations);
            moduleSyncStatusRegistry.complete(
                    observations,
                    completedSnapshot,
                    declaration -> handlerMap.containsKey(declaration.getResourceType())
                            || targetDispatcher(declaration) != null);
        } catch (RuntimeException observationFailure) {
            recordDiagnosticUnknown(observations, "RESOURCE_SYNC_OBSERVATION_FAILED");
            log.warn("Mango resource synchronization succeeded but diagnostic observation failed",
                    observationFailure);
        }
    }

    private void invalidateDiagnosticStatus(String reasonCode) {
        try {
            moduleSyncStatusRegistry.invalidateObserved(reasonCode);
        } catch (RuntimeException observationFailure) {
            log.warn("Mango resource diagnostic invalidation failed: reasonCode={}",
                    reasonCode, observationFailure);
        }
    }

    private void recordDiagnosticRunning(
            Map<String, ModuleObservation> observations,
            Set<String> managedModuleCodes) {
        try {
            moduleSyncStatusRegistry.running(observations, managedModuleCodes);
        } catch (RuntimeException observationFailure) {
            log.warn("Mango resource diagnostic running state update failed", observationFailure);
        }
    }

    private void recordDiagnosticFailure(Map<String, ModuleObservation> observations, String reasonCode) {
        try {
            moduleSyncStatusRegistry.failed(observations, reasonCode);
        } catch (RuntimeException observationFailure) {
            log.warn("Mango resource diagnostic failure state update failed: reasonCode={}",
                    reasonCode, observationFailure);
        }
    }

    private void failObservedDiagnosticStatus(String reasonCode) {
        try {
            moduleSyncStatusRegistry.failedObserved(reasonCode);
        } catch (RuntimeException observationFailure) {
            log.warn("Mango resource observed diagnostic failure state update failed: reasonCode={}",
                    reasonCode, observationFailure);
        }
    }

    private void recordDiagnosticUnknown(Map<String, ModuleObservation> observations, String reasonCode) {
        try {
            moduleSyncStatusRegistry.unknown(observations, reasonCode);
        } catch (RuntimeException observationFailure) {
            log.warn("Mango resource diagnostic unknown state update failed: reasonCode={}",
                    reasonCode, observationFailure);
        }
    }

    private void applySource(ResourceDeclaration declaration, String appCode, String serviceCode) {
        if (!StringUtils.hasText(declaration.getAppCode())) {
            declaration.setAppCode(appCode);
        }
        if (!StringUtils.hasText(declaration.getServiceCode())) {
            declaration.setServiceCode(serviceCode);
        }
    }

    private Map<String, ResourceHandler> loadHandlers() {
        Map<String, ResourceHandler> handlerMap = new HashMap<>();
        for (ResourceHandler handler : handlers) {
            ResourceHandler previous = handlerMap.put(handler.resourceType(), handler);
            Require.isTrue(previous == null, ResourceCode.RESOURCE_CONFLICT,
                    "资源处理器重复: " + handler.resourceType());
        }
        return handlerMap;
    }

    private List<ResourceDeclaration> dedupeLocalDeclarations(List<ResourceDeclaration> declarations) {
        if (declarations == null || declarations.size() < 2) {
            return declarations;
        }
        Map<String, List<ResourceDeclaration>> byId = new LinkedHashMap<>();
        for (ResourceDeclaration declaration : declarations) {
            byId.computeIfAbsent(declaration.getId(), key -> new ArrayList<>()).add(declaration);
        }
        List<ResourceDeclaration> deduped = new ArrayList<>();
        for (List<ResourceDeclaration> group : byId.values()) {
            deduped.addAll(resolvePhaseDuplicates(group));
        }
        return deduped;
    }

    private List<ResourceDeclaration> resolvePhaseDuplicates(List<ResourceDeclaration> group) {
        if (group.size() == 1) {
            return group;
        }
        Set<ResourceExecutionPhase> phases = new HashSet<>();
        for (ResourceDeclaration declaration : group) {
            phases.add(executionPhase(declaration));
        }
        if (phases.size() == 1) {
            return group;
        }
        ResourceExecutionPhase winner = highestPriorityPhase(phases);
        List<ResourceDeclaration> winners = new ArrayList<>();
        for (ResourceDeclaration declaration : group) {
            if (executionPhase(declaration) == winner) {
                winners.add(declaration);
            }
        }
        return winners;
    }

    private ResourceExecutionPhase highestPriorityPhase(Set<ResourceExecutionPhase> phases) {
        ResourceExecutionPhase highest = ResourceExecutionPhase.MANUAL;
        for (ResourceExecutionPhase phase : phases) {
            if (phasePriority(phase) < phasePriority(highest)) {
                highest = phase;
            }
        }
        return highest;
    }

    private ResourceExecutionPhase executionPhase(ResourceDeclaration declaration) {
        return declaration.getExecutionPhase() == null
                ? ResourceExecutionPhase.BOOTSTRAP_REQUIRED
                : declaration.getExecutionPhase();
    }

    private int phasePriority(ResourceExecutionPhase phase) {
        return switch (phase) {
            case BOOTSTRAP_REQUIRED -> 0;
            case RUNTIME_EVENTUAL -> 1;
            case MANUAL -> 2;
        };
    }

    private void validateDeclarations(List<ResourceDeclaration> declarations) {
        Set<String> ids = new HashSet<>();
        Set<String> bizKeys = new HashSet<>();
        List<String> conflicts = new ArrayList<>();
        for (ResourceDeclaration declaration : declarations) {
            validateRequired(declaration);
            if (!ids.add(declaration.getId())) {
                conflicts.add("Duplicate resource id: " + declaration.getId());
            }
            String bizKey = declaration.getResourceType() + ":" + declaration.getBizKey();
            if (!bizKeys.add(bizKey)) {
                conflicts.add("Duplicate resource type and bizKey: " + bizKey);
            }
        }
        failOnConflicts(conflicts);
    }

    private List<ResourceDeclaration> excludeManagedShadowedDeclarations(
            List<ResourceDeclaration> declarations, ResourceRegistrySnapshot registrySnapshot) {
        List<ResourceDeclaration> effective = new ArrayList<>();
        for (ResourceDeclaration declaration : declarations) {
            ResourceRegistryRow rowByBizKey = registrySnapshot.findByTypeAndBizKey(
                    declaration.getResourceType(), declaration.getBizKey());
            if (rowByBizKey != null && !declaration.getId().equals(rowByBizKey.getResourceId())
                    && isManagedSyncMode(rowByBizKey.getSyncMode())) {
                log.info("Mango resource system declaration skipped by managed record: resourceType={}, bizKey={}, managedId={}, declarationId={}",
                        declaration.getResourceType(), declaration.getBizKey(),
                        rowByBizKey.getResourceId(), declaration.getId());
                continue;
            }
            effective.add(declaration);
        }
        return effective;
    }


    /**
     * 判断登记行归属：人工接管与未知来源的行不得被声明覆盖或停用。
     * 未知来源的行在声明能证明归属（同来源应用/服务/模块）时升级为 Resource 管理。
     */
    private boolean adoptOrRejectOwnership(ResourceRegistryRow row, ResourceDeclaration declaration) {
        if (row == null) {
            return true;
        }
        ResourceOwnership ownership = row.getOwnership() == null
                ? ResourceOwnership.UNKNOWN : row.getOwnership();
        if (ownership == ResourceOwnership.MANUAL_TAKEOVER) {
            repository.insertSyncLog(row.getId(), "SKIP", "SKIPPED", "Resource ownership is MANUAL_TAKEOVER");
            log.info("Mango resource skipped by manual takeover: resourceType={}, resourceId={}",
                    row.getResourceType(), row.getResourceId());
            return false;
        }
        if (ownership != ResourceOwnership.UNKNOWN) {
            return true;
        }
        if (!sameIdentity(row, declaration)) {
            repository.insertSyncLog(row.getId(), "SKIP", "SKIPPED",
                    "Resource ownership is UNKNOWN and the declaration identity differs");
            log.warn("Mango resource skipped by unknown ownership: resourceType={}, resourceId={}",
                    row.getResourceType(), row.getResourceId());
            return false;
        }
        if (!sameSource(row, declaration)) {
            log.warn("Mango resource ownership adopted across drifted source: resourceType={}, resourceId={}, "
                            + "registryAppCode={}, declaredAppCode={}, registryModule={}, declaredModule={}",
                    row.getResourceType(), row.getResourceId(), row.getAppCode(), declaration.getAppCode(),
                    row.getModuleCode(), declaration.getModuleCode());
        }
        repository.updateOwnership(row, ResourceOwnership.RESOURCE_MANAGED);
        row.setOwnership(ResourceOwnership.RESOURCE_MANAGED);
        log.info("Mango resource ownership adopted as RESOURCE_MANAGED: resourceType={}, resourceId={}",
                row.getResourceType(), row.getResourceId());
        return true;
    }

    private boolean sameIdentity(ResourceRegistryRow row, ResourceDeclaration declaration) {
        return Objects.equals(row.getResourceId(), declaration.getId())
                && Objects.equals(row.getResourceType(), declaration.getResourceType())
                && Objects.equals(row.getBizKey(), declaration.getBizKey());
    }

    private boolean sameSource(ResourceRegistryRow row, ResourceDeclaration declaration) {
        return Objects.equals(row.getAppCode(), declaration.getAppCode())
                && Objects.equals(row.getServiceCode(), declaration.getServiceCode())
                && Objects.equals(row.getModuleCode(), declaration.getModuleCode());
    }

    private boolean isManagedSyncMode(ResourceSyncMode syncMode) {
        return syncMode == ResourceSyncMode.SYNC_ONCE;
    }

    private void validateRegistryConflicts(List<ResourceDeclaration> declarations,
                                           ResourceRegistrySnapshot registrySnapshot) {
        List<String> conflicts = new ArrayList<>();
        for (ResourceDeclaration declaration : declarations) {
            ResourceRegistryRow rowByBizKey = registrySnapshot.findByTypeAndBizKey(
                    declaration.getResourceType(), declaration.getBizKey());
            // 同来源同 bizKey 但 resourceId 不同是历史输入漂移，按 bizKey 视为同一资源并在原行更新；
            // 只有不同来源应用/服务占用同一 bizKey 才是真冲突。
            if (rowByBizKey != null && !declaration.getId().equals(rowByBizKey.getResourceId())
                    && !sameSource(rowByBizKey, declaration)) {
                conflicts.add(registryConflictMessage(declaration, rowByBizKey));
            }
        }
        failOnConflicts(conflicts);
    }

    private String registryConflictMessage(ResourceDeclaration declaration, ResourceRegistryRow row) {
        return "Resource bizKey already registered by another id: "
                + declaration.getResourceType() + ":" + declaration.getBizKey()
                + "; existing={resourceId=" + row.getResourceId()
                + ", appCode=" + row.getAppCode()
                + ", serviceCode=" + row.getServiceCode()
                + ", syncMode=" + row.getSyncMode() + "}"
                + "; declared={resourceId=" + declaration.getId()
                + ", appCode=" + declaration.getAppCode()
                + ", serviceCode=" + declaration.getServiceCode() + "}";
    }

    private void validateRequired(ResourceDeclaration declaration) {
        requireText(declaration.getId(), "Resource id is required");
        requireText(declaration.getAppCode(), "Resource appCode is required: " + declaration.getId());
        requireText(declaration.getServiceCode(), "Resource serviceCode is required: " + declaration.getId());
        requireText(declaration.getResourceType(), "Resource type is required: " + declaration.getId());
        requireText(declaration.getModuleCode(), "Resource moduleCode is required: " + declaration.getId());
        requireText(declaration.getBizKey(), "Resource bizKey is required: " + declaration.getId());
        requireText(declaration.getTargetModule(), "Resource targetModule is required: " + declaration.getId());
        Require.isTrue(declaration.getVersion() != null && declaration.getVersion() > 0,
                ResourceCode.RESOURCE_INVALID, "资源版本必须为正数: " + declaration.getId());
        Require.isTrue(declaration.getId().matches("\\d+"), ResourceCode.RESOURCE_INVALID,
                "资源ID必须是雪花算法数字字符串: " + declaration.getId());
    }

    private void requireText(String value, String message) {
        Require.notBlank(value, ResourceCode.RESOURCE_INVALID, message);
    }

    private void conflict(String message) {
        failOnConflicts(List.of(message));
    }

    /**
     * 一次性报告全部资源登记冲突。
     *
     * <p>历史库常见多条身份漂移同时存在。逐条 fail-fast 会让运维每修一条就重启一次；
     * 这里聚合为一份可执行清单，失败语义不变（仍然 fail-closed，不修改任何数据）。
     *
     * @param conflicts 冲突描述；为空时直接返回
     */
    private void failOnConflicts(List<String> conflicts) {
        if (conflicts.isEmpty()) {
            return;
        }
        if (!properties.isFailOnConflict()) {
            conflicts.forEach(log::warn);
            return;
        }
        Require.isTrue(false, ResourceCode.RESOURCE_CONFLICT, aggregatedConflictMessage(conflicts));
    }

    private String aggregatedConflictMessage(List<String> conflicts) {
        if (conflicts.size() == 1) {
            return conflicts.get(0);
        }
        StringBuilder message = new StringBuilder("Mango resource registry found ")
                .append(conflicts.size())
                .append(" conflicts; resolve all of them before the next sync:")
                .append(System.lineSeparator());
        for (int index = 0; index < conflicts.size(); index++) {
            message.append("  ").append(index + 1).append(". ").append(conflicts.get(index))
                    .append(System.lineSeparator());
        }
        message.append("Remediation steps: mango/mango-platform/mango-resource/README.md section 14");
        return message.toString();
    }

    private void syncDeprecated(ResourceDeclaration declaration, boolean force,
                                ResourceRegistrySnapshot registrySnapshot) {
        String hash = hasher.hash(declaration);
        ResourceRegistryRow row = findDeclarationRow(declaration, registrySnapshot);
        validateVersion(row, declaration);
        if (!adoptOrRejectOwnership(row, declaration)) {
            return;
        }
        if (!force && isUnchanged(row, declaration, hash)) {
            return;
        }
        if (row != null && row.getSyncMode() != ResourceSyncMode.SYNC_ALWAYS) {
            repository.insertSyncLog(row.getId(), "SKIP", "SKIPPED", "Resource sync mode is " + row.getSyncMode());
            return;
        }
        if (row == null) {
            Long rowId = repository.insert(declaration, hash, null, null);
            repository.insertSyncLog(rowId, "CREATE", "SUCCESS", "Resource declaration is deprecated");
            repository.insertChangeLog(rowId, "CREATE", null, toJson(declaration));
        } else {
            repository.update(row, declaration, hash, row.getTargetId(), row.getTargetTable());
            repository.insertSyncLog(row.getId(), "UPDATE", "SUCCESS", "Resource declaration is deprecated");
            repository.insertChangeLog(row.getId(), "UPDATE", toJson(row), toJson(declaration));
        }
    }

    /**
     * 查找声明对应的登记行：身份以 bizKey 为准。
     *
     * <p>存量库的 resourceId 由历史输入写入（与当前 {@code stableResourceId} 不可复现），只按 id 查找会认不出同一资源，
     * 表现为每轮同步"删旧行、插新行"。bizKey 是读写两侧共享的可读键，故优先按它定位，找不到再回落到 id。
     */
    private ResourceRegistryRow findDeclarationRow(ResourceDeclaration declaration,
                                                   ResourceRegistrySnapshot registrySnapshot) {
        ResourceRegistryRow row = registrySnapshot.findByTypeAndBizKey(
                declaration.getResourceType(), declaration.getBizKey());
        return row == null ? registrySnapshot.findByResourceId(declaration.getId()) : row;
    }

    private void syncOne(ResourceDeclaration declaration, Map<String, ResourceHandler> handlerMap, boolean force,
                         ResourceRegistrySnapshot registrySnapshot) {
        String hash = hasher.hash(declaration);
        ResourceRegistryRow row = registrySnapshot.findByResourceId(declaration.getId());
        validateVersion(row, declaration);
        if (!adoptOrRejectOwnership(row, declaration)) {
            return;
        }
        if (!force && isUnchanged(row, declaration, hash)) {
            return;
        }
        if (row != null && row.getSyncMode() != ResourceSyncMode.SYNC_ALWAYS) {
            repository.insertSyncLog(row.getId(), "SKIP", "SKIPPED", "Resource sync mode is " + row.getSyncMode());
            return;
        }
        ResourceSyncResult result;
        if (isDisabled(declaration)) {
            result = disableTarget(declaration, handlerMap);
        } else {
            result = upsertSingleTarget(declaration, handlerMap);
        }
        assertOperationCanContinue();
        if (row == null) {
            Long rowId = repository.insert(declaration, hash, result.getTargetId(), result.getTargetTable());
            repository.insertSyncLog(rowId, "CREATE", "SUCCESS", result.getMessage());
            repository.insertChangeLog(rowId, "CREATE", null, toJson(declaration));
        } else {
            repository.update(row, declaration, hash, result.getTargetId(), result.getTargetTable());
            repository.insertSyncLog(row.getId(), "UPDATE", "SUCCESS", result.getMessage());
            repository.insertChangeLog(row.getId(), "UPDATE", toJson(row), toJson(declaration));
        }
    }

    private void syncActiveBatch(List<ResourceDeclaration> declarations, Map<String, ResourceHandler> handlerMap,
                                 boolean force, ResourceRegistrySnapshot registrySnapshot) {
        Map<String, List<ResourceDeclaration>> allDeclarationsByType = new LinkedHashMap<>();
        Map<String, List<ResourceDeclaration>> declarationsByType = new LinkedHashMap<>();
        for (ResourceDeclaration declaration : declarations) {
            ResourceHandler handler = handlerMap.get(declaration.getResourceType());
            if (properties.isBaselineBuildEnabled()
                    && (handler == null
                    || handler.baselinePolicy() == ResourceBaselinePolicy.ENVIRONMENT_REQUIRED)) {
                log.info("Mango resource deferred until baseline restore: resourceId={}, resourceType={}, reason={}",
                        declaration.getId(), declaration.getResourceType(),
                        handler == null ? "non-local-target" : "environment-required");
                continue;
            }
            prepareActiveDeclaration(
                    declaration, force, registrySnapshot, allDeclarationsByType, declarationsByType);
        }
        for (String resourceType : orderResourceTypesForSync(declarationsByType, handlerMap)) {
            assertOperationCanContinue();
            List<ResourceDeclaration> changedDeclarations = declarationsByType.get(resourceType);
            ResourceHandler handler = handlerMap.get(resourceType);
            Require.isTrue(handler != null || canDispatchAll(changedDeclarations),
                    ResourceCode.RESOURCE_NOT_FOUND, "未找到资源处理器: " + resourceType);
            List<ResourceDeclaration> completeBatch = allDeclarationsByType.get(resourceType);
            Map<String, ResourceSyncContext> syncContexts = syncContexts(
                    changedDeclarations, registrySnapshot);
            Map<String, ResourceSyncResult> results = syncActiveBatchByTarget(
                    handler,
                    changedDeclarations,
                    completeBatch,
                    syncContexts);
            for (ResourceDeclaration declaration : changedDeclarations) {
                assertOperationCanContinue();
                ResourceSyncResult result = results.get(declaration.getId());
                Require.notNull(result, ResourceCode.RESOURCE_SYNC_FAILED,
                        "资源处理器未返回同步结果: " + declaration.getId());
                saveActiveSyncResult(
                        declaration, result, syncContexts.get(declaration.getId()), registrySnapshot);
            }
        }
    }

    private void prepareActiveDeclaration(ResourceDeclaration declaration, boolean force,
                                          ResourceRegistrySnapshot registrySnapshot,
                                          Map<String, List<ResourceDeclaration>> allDeclarationsByType,
                                          Map<String, List<ResourceDeclaration>> declarationsByType) {
        assertOperationCanContinue();
        String hash = hasher.hash(declaration);
        ResourceRegistryRow row = findDeclarationRow(declaration, registrySnapshot);
        validateVersion(row, declaration);
        if (!adoptOrRejectOwnership(row, declaration)) {
            return;
        }
        ResourceDeclaration effectiveDeclaration = declaration;
        if (row != null) {
            effectiveDeclaration = withEffectiveSyncMode(declaration, row.getSyncMode());
        }
        allDeclarationsByType.computeIfAbsent(declaration.getResourceType(), key -> new ArrayList<>())
                .add(effectiveDeclaration);
        if (!adoptOrRejectOwnership(row, declaration)) {
            return;
        }
        if (!force && isUnchanged(row, declaration, hash)) {
            return;
        }
        if (shouldPreserveInitOnlyTarget(row, declaration)) {
            skipInitOnlyTargetUpdate(row, declaration, hash);
            return;
        }
        if (row != null && row.getSyncMode() != ResourceSyncMode.SYNC_ALWAYS) {
            repository.insertSyncLog(row.getId(), "SKIP", "SKIPPED",
                    "Resource sync mode is " + row.getSyncMode());
            return;
        }
        declarationsByType.computeIfAbsent(declaration.getResourceType(), key -> new ArrayList<>())
                .add(declaration);
    }

    private List<String> orderResourceTypesForSync(Map<String, List<ResourceDeclaration>> declarationsByType,
                                                   Map<String, ResourceHandler> handlerMap) {
        Set<String> activeTypes = declarationsByType.keySet();
        Map<String, VisitState> states = new HashMap<>();
        List<String> orderedTypes = new ArrayList<>();
        List<String> path = new ArrayList<>();
        for (String resourceType : declarationsByType.keySet()) {
            visitResourceType(resourceType, activeTypes, handlerMap, states, path, orderedTypes);
        }
        return orderedTypes;
    }

    private void visitResourceType(String resourceType, Set<String> activeTypes,
                                   Map<String, ResourceHandler> handlerMap,
                                   Map<String, VisitState> states,
                                   List<String> path,
                                   List<String> orderedTypes) {
        VisitState state = states.get(resourceType);
        if (state == VisitState.VISITED) {
            return;
        }
        Require.isTrue(state != VisitState.VISITING, ResourceCode.RESOURCE_CONFLICT,
                "资源类型依赖存在循环: " + cyclePath(path, resourceType));
        states.put(resourceType, VisitState.VISITING);
        path.add(resourceType);
        ResourceHandler handler = handlerMap.get(resourceType);
        List<String> dependencyTypes = List.of();
        if (handler != null) {
            dependencyTypes = handler.dependsOnResourceTypes();
        }
        if (dependencyTypes != null) {
            for (String dependencyType : dependencyTypes) {
                if (StringUtils.hasText(dependencyType) && activeTypes.contains(dependencyType.trim())) {
                    visitResourceType(dependencyType.trim(), activeTypes, handlerMap, states, path, orderedTypes);
                }
            }
        }
        path.remove(path.size() - 1);
        states.put(resourceType, VisitState.VISITED);
        orderedTypes.add(resourceType);
    }

    private String cyclePath(List<String> path, String repeatedType) {
        int start = path.indexOf(repeatedType);
        List<String> cycle = new ArrayList<>(path.subList(Math.max(start, 0), path.size()));
        cycle.add(repeatedType);
        return String.join(" -> ", cycle);
    }

    private void validateVersion(ResourceRegistryRow row, ResourceDeclaration declaration) {
        if (row == null || declaration.getVersion() == null || row.getResourceVersion() == null) {
            return;
        }
        Require.isTrue(declaration.getVersion() >= row.getResourceVersion(), ResourceCode.RESOURCE_CONFLICT,
                "资源声明版本不允许回退: " + declaration.getId() + " current=" + row.getResourceVersion()
                        + ", incoming=" + declaration.getVersion());
    }

    private void doDeleteResource(String resourceId, boolean physical) {
        ResourceRegistryRow row = repository.findByResourceId(resourceId);
        Require.notNull(row, ResourceCode.RESOURCE_NOT_FOUND, "资源注册记录不存在: " + resourceId);
        Map<String, ResourceHandler> handlerMap = loadHandlers();
        ResourceDeclaration declaration = fromRow(row);
        ResourceSyncResult result;
        if (physical) {
            result = deleteTarget(declaration, handlerMap);
        } else {
            result = disableTarget(declaration, handlerMap);
        }
        assertOperationCanContinue();
        repository.updateStatusAndSyncMode(row, ResourceStatus.REMOVED.name(),
                ResourceSyncMode.SYNC_ONCE.name(), row.getSourceHash());
        repository.updateOwnership(row, ResourceOwnership.MANUAL_TAKEOVER);
        String changeType = "DISABLE";
        if (physical) {
            changeType = "DELETE";
        }
        repository.insertSyncLog(row.getId(), changeType, "SUCCESS", result.getMessage());
        repository.insertChangeLog(row.getId(), changeType, toJson(row), toJson(declaration));
    }

    private void saveActiveSyncResult(ResourceDeclaration declaration, ResourceSyncResult result,
                                      ResourceSyncContext syncContext,
                                      ResourceRegistrySnapshot registrySnapshot) {
        String hash = hasher.hash(declaration);
        ResourceRegistryRow row = findDeclarationRow(declaration, registrySnapshot);
        ResourceSyncDisposition disposition = result.getDisposition() == null
                ? ResourceSyncDisposition.APPLIED : result.getDisposition();
        if (disposition == ResourceSyncDisposition.PRESERVED || disposition == ResourceSyncDisposition.SKIPPED) {
            if (row == null) {
                // 跨引入点升级的老库：目标行是历史种子数据，Registry 里还没有这条记录。
                // 按 PRESERVED 补建 Registry 行（不动目标数据），否则启动直接失败。
                Long adoptedRowId;
                try {
                    adoptedRowId = repository.insert(
                            declaration, hash, result.getTargetId(), result.getTargetTable(), null);
                } catch (DuplicateKeyException exception) {
                    // 启动同步由分布式租约串行化，这里是跨越租约失效的兜底：另一实例已补建。
                    // 重读不到同一 resourceId 说明撞的是业务键唯一键，属真冲突，必须报出来。
                    ResourceRegistryRow adoptedRow = repository.findByResourceId(declaration.getId());
                    ResourceRegistryRow bizKeyOwner = adoptedRow == null
                            ? repository.findByTypeAndBizKey(
                                    declaration.getResourceType(), declaration.getBizKey())
                            : null;
                    Require.notNull(adoptedRow, ResourceCode.RESOURCE_SYNC_FAILED,
                            "资源注册记录唯一键冲突: resourceId=" + declaration.getId()
                                    + "，bizKey " + declaration.getBizKey() + " 已被 resourceId="
                                    + (bizKeyOwner == null ? "未知" : bizKeyOwner.getResourceId()) + " 占用");
                    repository.insertSyncLog(adoptedRow.getId(), disposition.name(), disposition.name(),
                            result.getMessage());
                    return;
                }
                repository.insertSyncLog(adoptedRowId, "ADOPT", disposition.name(), result.getMessage());
                repository.insertChangeLog(adoptedRowId, "ADOPT", null, toJson(declaration));
                return;
            }
            repository.insertSyncLog(row.getId(), disposition.name(), disposition.name(), result.getMessage());
            return;
        }
        Require.isTrue(disposition == ResourceSyncDisposition.APPLIED, ResourceCode.RESOURCE_SYNC_FAILED,
                "资源处理器不能返回失败结果，必须抛出异常: " + declaration.getId());
        LocalDateTime synchronizationTime = result.getSynchronizationTime();
        if (synchronizationTime != null) {
            Require.isTrue(syncContext != null
                            && synchronizationTime.equals(syncContext.getSynchronizationTime()),
                    ResourceCode.RESOURCE_SYNC_FAILED,
                    "资源处理器返回了非 Registry 分配的同步时间: " + declaration.getId());
        }
        if (row == null) {
            Long rowId = repository.insert(
                    declaration, hash, result.getTargetId(), result.getTargetTable(), synchronizationTime);
            repository.insertSyncLog(rowId, "CREATE", disposition.name(), result.getMessage());
            repository.insertChangeLog(rowId, "CREATE", null, toJson(declaration));
        } else {
            repository.update(
                    row, declaration, hash, result.getTargetId(), result.getTargetTable(), synchronizationTime);
            repository.insertSyncLog(row.getId(), "UPDATE", disposition.name(), result.getMessage());
            repository.insertChangeLog(row.getId(), "UPDATE", toJson(row), toJson(declaration));
        }
    }

    private Map<String, ResourceSyncContext> syncContexts(
            List<ResourceDeclaration> declarations,
            ResourceRegistrySnapshot registrySnapshot) {
        Map<String, ResourceSyncContext> contexts = new LinkedHashMap<>();
        for (ResourceDeclaration declaration : declarations) {
            ResourceRegistryRow row = findDeclarationRow(declaration, registrySnapshot);
            LocalDateTime synchronizationTime = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
            contexts.put(declaration.getId(), ResourceSyncContext.of(
                    declaration.getId(),
                    row == null ? null : row.getLastSyncTime(),
                    synchronizationTime,
                    row == null ? null : row.getTargetId(),
                    row == null ? null : row.getTargetTable()));
        }
        return contexts;
    }

    private void skipInitOnlyTargetUpdate(ResourceRegistryRow row, ResourceDeclaration declaration, String hash) {
        if (isUnchanged(row, declaration, hash)) {
            return;
        }
        repository.update(row, declaration, hash, row.getTargetId(), row.getTargetTable());
        repository.insertSyncLog(row.getId(), "SKIP", "SKIPPED", "Resource sync mode is INIT_ONLY");
        repository.insertChangeLog(row.getId(), "UPDATE", toJson(row), toJson(declaration));
    }

    private boolean isUnchanged(ResourceRegistryRow row, ResourceDeclaration declaration, String hash) {
        return row != null
                && hash.equals(row.getSourceHash())
                && declaration.getStatus().name().equals(row.getStatus());
    }

    private boolean shouldPreserveInitOnlyTarget(ResourceRegistryRow row, ResourceDeclaration declaration) {
        if (row == null || declaration.getSyncMode() != ResourceSyncMode.SYNC_ONCE) {
            return false;
        }
        return row.getSyncMode() == ResourceSyncMode.SYNC_ALWAYS || row.getSyncMode() == ResourceSyncMode.SYNC_ONCE;
    }

    private ResourceDeclaration withEffectiveSyncMode(ResourceDeclaration declaration, ResourceSyncMode syncMode) {
        ResourceDeclaration copy = new ResourceDeclaration();
        copy.setId(declaration.getId());
        copy.setVersion(declaration.getVersion());
        copy.setAppCode(declaration.getAppCode());
        copy.setServiceCode(declaration.getServiceCode());
        copy.setResourceType(declaration.getResourceType());
        copy.setModuleCode(declaration.getModuleCode());
        copy.setModuleName(declaration.getModuleName());
        copy.setBizKey(declaration.getBizKey());
        copy.setName(declaration.getName());
        copy.setTargetModule(declaration.getTargetModule());
        copy.setSyncMode(syncMode);
        copy.setStatus(declaration.getStatus());
        copy.setFields(declaration.getFields());
        copy.setSource(declaration.getSource());
        return copy;
    }

    private Set<String> declarationModuleCodes(List<ResourceDeclaration> declarations) {
        Set<String> moduleCodes = new HashSet<>();
        for (ResourceDeclaration declaration : declarations) {
            if (StringUtils.hasText(declaration.getModuleCode())) {
                moduleCodes.add(declaration.getModuleCode());
            }
        }
        return moduleCodes;
    }


    private void disableMissing(String appCode, String serviceCode, Set<String> modules, Set<String> seenResourceIds,
                                Set<String> seenBizKeys, Map<String, Integer> declaredCountByModule,
                                Map<String, ResourceHandler> handlerMap,
                                boolean reclaimUnknownOwnership, boolean physicalDelete, boolean failOnCleanupError) {
        List<String> managedModules = modules.stream().sorted().toList();
        Map<String, Long> unprovenByType = new LinkedHashMap<>();
        Map<String, Integer> reclaimedByModule = new LinkedHashMap<>();
        Set<String> runtimeBizKeys = runtimeDeclaredBizKeys();
        boolean runtimeProviderAvailable = collector.hasRuntimeProviders();
        int skippedRuntimeResources = 0;
        for (ResourceRegistryRow row : repository.listBySourceAndModules(appCode, serviceCode, managedModules)) {
            assertOperationCanContinue();
            String identity = resourceIdentity(row.getResourceType(), row.getBizKey());
            if (seenResourceIds.contains(row.getResourceId())
                    || seenBizKeys.contains(identity)
                    || runtimeBizKeys.contains(identity)
                    || row.getSyncMode() != ResourceSyncMode.SYNC_ALWAYS) {
                continue;
            }
            // bootstrap 非 Web 上下文没有 RequestMappingHandlerMapping，ApiAccessResourceProvider 不会创建，
            // 此时无法枚举 RUNTIME_EVENTUAL 的 API 资源，不能把未知的运行时资源当成缺失回收。
            if (!runtimeProviderAvailable && ResourceTypes.API_RESOURCE.equals(row.getResourceType())) {
                skippedRuntimeResources++;
                continue;
            }
            boolean unknownOwnership = row.getOwnership() == ResourceOwnership.UNKNOWN;
            if (row.getOwnership() == ResourceOwnership.MANUAL_TAKEOVER
                    || (unknownOwnership && !reclaimUnknownOwnership)) {
                unprovenByType.merge(row.getResourceType(), 1L, Long::sum);
                continue;
            }
            try {
                disableMissingRow(row, handlerMap, physicalDelete, unknownOwnership, failOnCleanupError);
                reclaimedByModule.merge(StringUtils.hasText(row.getModuleCode()) ? row.getModuleCode() : "", 1, Integer::sum);
            } catch (RuntimeException exception) {
                assertOperationCanContinue();
                if (failOnCleanupError) {
                    Require.rethrow(exception);
                }
                log.warn("Mango resource missing disable skipped: disable failed, resourceType={}, resourceId={}, reason={}",
                        row.getResourceType(), row.getResourceId(), exception.getMessage());
            }
        }
        // 声明数为 0 却回收了行，有两种现实：该模块确实没有资源，或声明文件没加载到。两者代码同形，
        // 这行 WARN 是事后唯一能分辨的线索，故不改语义、只留痕。
        for (String module : managedModules) {
            int reclaimed = reclaimedByModule.getOrDefault(module, 0);
            int declared = declaredCountByModule.getOrDefault(module, 0);
            if (declared == 0 && reclaimed > 0) {
                log.warn("Mango resource module declared no resources but reclaimed rows: module={}, declared=0, "
                        + "reclaimed={}, appCode={}, serviceCode={}; 确认是模块确实没有资源，而不是声明加载失败",
                        module, reclaimed, appCode, serviceCode);
            }
        }
        long unproven = unprovenByType.values().stream().mapToLong(Long::longValue).sum();
        if (unproven > 0) {
            log.warn("Mango resource ownership unproven: {} missing rows stay untouched, reason=UNKNOWN/MANUAL_TAKEOVER; "
                            + "appCode={}, serviceCode={}, byType={}",
                    unproven, appCode, serviceCode, unprovenByType);
        }
        if (skippedRuntimeResources > 0) {
            log.info("Mango resource missing cleanup skipped runtime-owned rows: count={}, reason=no runtime provider "
                            + "in current context, appCode={}, serviceCode={}",
                    skippedRuntimeResources, appCode, serviceCode);
        }
    }

    /**
     * 运行时声明与 bootstrap 快照共用模块域，缺失回收只看 bootstrap 快照，
     * 会把手动扫描入库、仍由提供者持续关注的 RUNTIME_EVENTUAL 资源误判为缺失并反复软删。
     */
    private Set<String> runtimeDeclaredBizKeys() {
        List<ResourceDeclaration> runtimeDeclarations;
        try {
            runtimeDeclarations = collector.collectRuntime();
        } catch (RuntimeException exception) {
            // shortcut: 扫描失败时回落为原语义（只按 bootstrap 快照回收），下次同步再修正。
            log.warn("Mango resource runtime declaration exclusion skipped: reason={}", exception.getMessage());
            return Set.of();
        }
        Set<String> bizKeys = new HashSet<>();
        for (ResourceDeclaration declaration : runtimeDeclarations) {
            if (declaration.getExecutionPhase() == ResourceExecutionPhase.RUNTIME_EVENTUAL
                    && StringUtils.hasText(declaration.getBizKey())) {
                bizKeys.add(resourceIdentity(declaration.getResourceType(), declaration.getBizKey()));
            }
        }
        return bizKeys;
    }

    private Map<String, Integer> declaredCountByModule(List<ResourceDeclaration> declarations) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (ResourceDeclaration declaration : declarations) {
            if (StringUtils.hasText(declaration.getModuleCode())) {
                counts.merge(declaration.getModuleCode(), 1, Integer::sum);
            }
        }
        return counts;
    }

    private static String resourceIdentity(String resourceType, String bizKey) {
        return resourceType + '\u0000' + bizKey;
    }

    /**
     * 回收单个缺失资源。普通启动同步保持兼容：失败只告警；完整 FINALIZE
     * 快照则必须让失败冒泡，避免写入成功回执并确保下次可以重试。
     */
    private void disableMissingRow(ResourceRegistryRow row, Map<String, ResourceHandler> handlerMap,
                                    boolean physicalDelete, boolean adoptUnknownOwnership,
                                    boolean failOnCleanupError) {
        ResourceHandler handler = handlerMap.get(row.getResourceType());
        ResourceDeclaration disabled = fromRow(row);
        ResourceSyncResult result;
        boolean physicalTargetDelete = false;
        if (handler == null) {
            ResourceTargetDispatcher dispatcher = targetDispatcher(disabled);
            if (dispatcher == null) {
                log.warn("Mango resource missing cleanup has no handler or dispatcher, resourceType={}, resourceId={}, targetModule={}",
                        row.getResourceType(), row.getResourceId(), row.getTargetModule());
                if (failOnCleanupError) {
                    markMissingRowRemoved(row, adoptUnknownOwnership,
                            "target handler unavailable; registry tombstone recorded", true);
                }
                return;
            }
            if (!StringUtils.hasText(row.getTenantId())) {
                // Legacy rows may lack tenant scope. Never infer a tenant for a destructive
                // operation; preserve the row and let an approved migration handle it.
                log.warn("Mango resource missing disable skipped: remote tenant scope is unavailable, resourceType={}, resourceId={}",
                        row.getResourceType(), row.getResourceId());
                return;
            }
            physicalTargetDelete = physicalDelete && dispatcher.supportsPhysicalDelete();
            result = physicalDelete ? dispatcher.delete(disabled) : dispatcher.disable(disabled);
        } else {
            if (!prepareTenantScopedDeclaration(row, handler, disabled)) {
                // A tenant-scoped legacy row without tenant_id cannot be safely disabled.
                // Keep it untouched; other cleanup failures remain fail-closed below.
                return;
            }
            physicalTargetDelete = physicalDelete && handler.supportsPhysicalDelete();
            result = physicalDelete
                    ? handlerInvoker.delete(handler, disabled) : handlerInvoker.disable(handler, disabled);
        }
        assertOperationCanContinue();
        markMissingRowRemoved(row, adoptUnknownOwnership, result.getMessage(), physicalTargetDelete);
    }

    private void markMissingRowRemoved(ResourceRegistryRow row, boolean adoptUnknownOwnership,
                                       String message, boolean physicalDelete) {
        if (adoptUnknownOwnership) {
            repository.updateOwnership(row, ResourceOwnership.RESOURCE_MANAGED);
            row.setOwnership(ResourceOwnership.RESOURCE_MANAGED);
        }
        repository.updateStatus(row, ResourceStatus.REMOVED.name(), row.getSourceHash());
        String changeType = physicalDelete ? "DELETE" : "DISABLE";
        repository.insertSyncLog(row.getId(), changeType, "SUCCESS", message);
        repository.insertChangeLog(row.getId(), changeType, toJson(row), toJson(fromRow(row)));
    }

    private Map<String, ResourceSyncResult> syncActiveBatchByTarget(
            ResourceHandler handler,
            List<ResourceDeclaration> changedDeclarations,
            List<ResourceDeclaration> completeBatch,
            Map<String, ResourceSyncContext> syncContexts) {
        Map<String, ResourceSyncResult> results = new HashMap<>();
        if (handler != null) {
            results.putAll(handlerInvoker.upsertBatchWithContext(
                    handler, changedDeclarations, completeBatch, syncContexts));
            return results;
        }
        List<ResourceDeclaration> localDeclarations = new ArrayList<>();
        Map<ResourceTargetDispatcher, List<ResourceDeclaration>> remoteDeclarations = new HashMap<>();
        for (ResourceDeclaration declaration : changedDeclarations) {
            ResourceTargetDispatcher dispatcher = targetDispatcher(declaration);
            if (dispatcher == null) {
                localDeclarations.add(declaration);
            } else {
                remoteDeclarations.computeIfAbsent(dispatcher, ignored -> new ArrayList<>()).add(declaration);
            }
        }
        remoteDeclarations.forEach((dispatcher, declarations) ->
                results.putAll(dispatcher.upsertBatchWithContext(
                        declarations, completeBatch, syncContexts)));
        String missingResourceType = "unknown";
        if (!localDeclarations.isEmpty()) {
            missingResourceType = localDeclarations.getFirst().getResourceType();
        }
        Require.isTrue(localDeclarations.isEmpty(), ResourceCode.RESOURCE_NOT_FOUND,
                "未找到资源处理器: " + missingResourceType);
        return results;
    }

    private ResourceSyncResult upsertSingleTarget(ResourceDeclaration declaration, Map<String, ResourceHandler> handlerMap) {
        ResourceHandler handler = handlerMap.get(declaration.getResourceType());
        if (handler != null) {
            return handlerInvoker.upsert(handler, declaration);
        }
        ResourceTargetDispatcher dispatcher = targetDispatcher(declaration);
        Require.notNull(dispatcher, ResourceCode.RESOURCE_NOT_FOUND,
                "未找到资源处理器: " + declaration.getResourceType());
        Map<String, ResourceSyncResult> results = dispatcher.upsertBatch(List.of(declaration), List.of(declaration));
        ResourceSyncResult result = results.get(declaration.getId());
        Require.notNull(result, ResourceCode.RESOURCE_SYNC_FAILED,
                "资源目标调度器未返回同步结果: " + declaration.getId());
        return result;
    }

    private ResourceSyncResult disableTarget(ResourceDeclaration declaration, Map<String, ResourceHandler> handlerMap) {
        ResourceHandler handler = handlerMap.get(declaration.getResourceType());
        if (handler != null) {
            return handlerInvoker.disable(handler, declaration);
        }
        ResourceTargetDispatcher dispatcher = targetDispatcher(declaration);
        Require.notNull(dispatcher, ResourceCode.RESOURCE_NOT_FOUND,
                "未找到资源处理器: " + declaration.getResourceType());
        return dispatcher.disable(declaration);
    }

    private ResourceSyncResult deleteTarget(ResourceDeclaration declaration, Map<String, ResourceHandler> handlerMap) {
        ResourceHandler handler = handlerMap.get(declaration.getResourceType());
        if (handler != null) {
            return handlerInvoker.delete(handler, declaration);
        }
        ResourceTargetDispatcher dispatcher = targetDispatcher(declaration);
        Require.notNull(dispatcher, ResourceCode.RESOURCE_NOT_FOUND,
                "未找到资源处理器: " + declaration.getResourceType());
        return dispatcher.delete(declaration);
    }

    private boolean canDispatchAll(List<ResourceDeclaration> declarations) {
        return declarations.stream().allMatch(declaration -> targetDispatcher(declaration) != null);
    }

    private ResourceTargetDispatcher targetDispatcher(ResourceDeclaration declaration) {
        for (ResourceTargetDispatcher dispatcher : targetDispatchers) {
            if (dispatcher.supports(declaration.getTargetModule())) {
                return dispatcher;
            }
        }
        return null;
    }

    private boolean isDeprecated(ResourceDeclaration declaration) {
        return declaration.getStatus() == ResourceStatus.DEPRECATED;
    }

    private boolean isDisabled(ResourceDeclaration declaration) {
        return declaration.getStatus() == ResourceStatus.DISABLED
                || declaration.getStatus() == ResourceStatus.REMOVED;
    }

    private boolean prepareTenantScopedDeclaration(ResourceRegistryRow row, ResourceHandler handler,
                                                    ResourceDeclaration declaration) {
        String tenantField = handler.executionTenantField();
        if (!StringUtils.hasText(tenantField)) {
            return true;
        }
        if (!StringUtils.hasText(row.getTenantId())) {
            log.warn("Mango resource missing disable skipped: tenant scope is unavailable, resourceType={}, resourceId={}",
                    row.getResourceType(), row.getResourceId());
            return false;
        }
        declaration.putField(tenantField, field(ResourceFieldType.STRING, row.getTenantId().trim()));
        return true;
    }

    private ResourceDeclaration fromRow(ResourceRegistryRow row) {
        ResourceDeclaration declaration = new ResourceDeclaration();
        declaration.setId(row.getResourceId());
        declaration.setVersion(row.getResourceVersion());
        declaration.setAppCode(row.getAppCode());
        declaration.setServiceCode(row.getServiceCode());
        declaration.setResourceType(row.getResourceType());
        declaration.setModuleCode(row.getModuleCode());
        declaration.setBizKey(row.getBizKey());
        declaration.setTargetModule(row.getTargetModule());
        declaration.setStatus(ResourceStatus.REMOVED);
        if (StringUtils.hasText(row.getTenantId())) {
            declaration.putField("tenantId", field(ResourceFieldType.STRING, row.getTenantId().trim()));
        }
        if (row.getTargetId() != null) {
            declaration.putField("targetId", field(ResourceFieldType.LONG, row.getTargetId()));
        }
        if (StringUtils.hasText(row.getTargetTable())) {
            declaration.putField("targetTable", field(ResourceFieldType.STRING, row.getTargetTable()));
        }
        return declaration;
    }

    private ResourceField field(ResourceFieldType type, Object value) {
        ResourceField field = new ResourceField();
        field.setType(type);
        field.setValue(value);
        return field;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            log.error("Mango resource change log serialization failed", exception);
            Require.isTrue(false, ResourceCode.RESOURCE_SYNC_FAILED, "资源变更日志序列化失败");
            return "{}";
        }
    }

    private List<ResourceDeclaration> parseDeclarations(String declarations) {
        Require.notBlank(declarations, ResourceCode.RESOURCE_INVALID, "资源声明JSON不能为空");
        try {
            return objectMapper.readValue(declarations, new TypeReference<>() { });
        } catch (JsonProcessingException exception) {
            log.warn("Mango resource declarations JSON rejected: {}", exception.getOriginalMessage());
            Require.isTrue(false, ResourceCode.RESOURCE_INVALID, "资源声明JSON格式不正确");
            return List.of();
        }
    }

    private boolean beginOperation() {
        synchronized (lifecycleMonitor) {
            if (!running) {
                return false;
            }
            inFlightOperations++;
            return true;
        }
    }

    private void assertOperationCanContinue() {
        Require.isTrue(running, ResourceCode.RESOURCE_SYNC_FAILED,
                "Resource Registry operation stopped because the application is shutting down");
        lock.assertOwned();
    }

    private void endOperation() {
        synchronized (lifecycleMonitor) {
            inFlightOperations--;
            if (inFlightOperations == 0) {
                lifecycleMonitor.notifyAll();
            }
        }
    }

    @Override
    public void start() {
        synchronized (lifecycleMonitor) {
            running = true;
        }
    }

    @Override
    public void stop(Runnable callback) {
        synchronized (lifecycleMonitor) {
            running = false;
        }
        Thread shutdownWaiter = new Thread(
                () -> awaitInFlightOperations(callback), "mango-resource-shutdown-barrier");
        shutdownWaiter.setDaemon(true);
        shutdownWaiter.start();
    }

    @Override
    public void stop() {
        synchronized (lifecycleMonitor) {
            running = false;
        }
        awaitInFlightOperations(() -> { });
    }

    private void awaitInFlightOperations(Runnable callback) {
        long timeoutNanos = TimeUnit.SECONDS.toNanos(Math.max(1, properties.getShutdownWaitSeconds()));
        long deadline = System.nanoTime() + timeoutNanos;
        boolean interrupted = false;
        synchronized (lifecycleMonitor) {
            while (inFlightOperations > 0) {
                long remainingNanos = deadline - System.nanoTime();
                if (remainingNanos <= 0) {
                    log.warn("Mango resource shutdown barrier timed out: inFlight={}, waitSeconds={}",
                            inFlightOperations, properties.getShutdownWaitSeconds());
                    break;
                }
                try {
                    TimeUnit.NANOSECONDS.timedWait(lifecycleMonitor, remainingNanos);
                } catch (InterruptedException exception) {
                    interrupted = true;
                    log.warn("Mango resource shutdown barrier interrupted: inFlight={}", inFlightOperations);
                    break;
                }
            }
        }
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
        callback.run();
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE;
    }

    private String resolveOwner() {
        if (StringUtils.hasText(properties.getInstanceId())) {
            return properties.getInstanceId();
        }
        return ManagementFactory.getRuntimeMXBean().getName();
    }
}
