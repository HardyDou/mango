package io.mango.resource.sync.starter;

import io.mango.common.result.R;
import io.mango.resource.api.ResourceDeclarationApi;
import io.mango.resource.api.command.RegisterResourceDeclarationsCommand;
import io.mango.resource.api.enums.ResourceApplyMode;
import io.mango.resource.support.config.ResourceRegistryProperties;
import io.mango.resource.support.declaration.ResourceDeclarationCollector;
import io.mango.resource.support.model.ResourceDeclaration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.util.StringUtils;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 参与方应用的资源声明上报：本应用没有 Bootstrap 写权限（例如无自己数据库的独立服务），
 * 启动后在后台调用平台的内部注册接口登记自己管理的模块声明，直至成功或进程退出。
 */
final class ResourceParticipantRegistrar implements ApplicationRunner, Ordered, AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(ResourceParticipantRegistrar.class);
    private static final long RETRY_SECONDS = 5L;

    private final ResourceRegistryProperties properties;
    private final ResourceDeclarationCollector collector;
    private final ResourceDeclarationApi declarationApi;
    private final ResourceManifestSerializer manifestSerializer;
    private final String applicationName;
    private final List<String> servedModules;
    private ScheduledExecutorService executor;

    ResourceParticipantRegistrar(ResourceRegistryProperties properties,
                                 ResourceDeclarationCollector collector,
                                 ResourceDeclarationApi declarationApi,
                                 ResourceManifestSerializer manifestSerializer,
                                 String applicationName,
                                 List<String> servedModules) {
        this.properties = properties;
        this.collector = collector;
        this.declarationApi = declarationApi;
        this.manifestSerializer = manifestSerializer;
        this.applicationName = applicationName;
        this.servedModules = servedModules == null ? List.of() : List.copyOf(servedModules);
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.isEnabled() || servedModules.isEmpty() || !StringUtils.hasText(applicationName)) {
            return;
        }
        executor = Executors.newSingleThreadScheduledExecutor(
                Thread.ofPlatform().name("mango-resource-participant-").daemon(true).factory());
        executor.scheduleWithFixedDelay(this::registerOnce, 0L, RETRY_SECONDS, TimeUnit.SECONDS);
    }

    private void registerOnce() {
        try {
            if (register()) {
                // 声明是幂等上报，成功一次后无需继续重试
                if (executor != null) {
                    executor.shutdown();
                }
            }
        } catch (RuntimeException exception) {
            LOG.warn("Mango resource participant registration failed, retrying in {}s: {}",
                    RETRY_SECONDS, exception.toString());
        }
    }

    private boolean register() {
        List<ResourceDeclaration> declarations = collector.collectBootstrap().stream()
                .filter(declaration -> servedByThisApplication(declaration.getModuleCode()))
                .sorted(Comparator.comparing(ResourceDeclaration::getId))
                .toList();
        if (declarations.isEmpty()) {
            LOG.debug("Mango resource participant registration skipped: no declaration for {}", servedModules);
            return false;
        }
        RegisterResourceDeclarationsCommand command = new RegisterResourceDeclarationsCommand();
        command.setAppCode(applicationName);
        command.setServiceCode(applicationName);
        command.setModuleCodes(servedModules);
        command.setDeclarations(manifestSerializer.serialize(declarations));
        command.setApplyMode(ResourceApplyMode.EXPAND);
        R<Boolean> response = declarationApi.registerDeclarations(command);
        if (response == null || !response.isSuccess() || !Boolean.TRUE.equals(response.getData())) {
            throw new IllegalStateException("Mango resource participant registration rejected: "
                    + (response == null ? "null" : response.getMsg()));
        }
        LOG.info("Mango resource participant registered: app={}, modules={}, declarations={}",
                applicationName, servedModules, declarations.size());
        return true;
    }

    private boolean servedByThisApplication(String moduleCode) {
        for (String pattern : servedModules) {
            boolean matched = pattern.endsWith("*")
                    ? moduleCode.startsWith(pattern.substring(0, pattern.length() - 1))
                    : pattern.equals(moduleCode);
            if (matched) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void close() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
