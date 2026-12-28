package io.mango.infra.module.starter.topology;

import java.util.LinkedHashMap;
import java.util.Map;

import io.mango.infra.module.api.ModuleContractProvider;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;

/**
 * 启动期校验消费者声明的模块契约版本与提供方实际版本是否一致。
 * <p>
 * 跨仓、跨进程升级时消费者编译所依据的 {@code <module>-api} 版本可能落后于提供方，版本不一致
 * 只会在反序列化或字段缺失时暴露。这里把矛盾提前到启动期：默认 WARN，
 * {@code mango.microservice.strict=true} 时直接失败。提供方未申报版本（无注册中心、单体形态）
 * 不视为不一致，只记 DEBUG。
 */
public class ModuleContractValidator implements SmartInitializingSingleton {

    private static final Logger LOG = LoggerFactory.getLogger(ModuleContractValidator.class);

    private final ModuleContractDeclarationLoader declarationLoader;

    private final ObjectProvider<ModuleContractProvider> contractProviders;

    private final boolean strict;

    public ModuleContractValidator(
            ModuleContractDeclarationLoader declarationLoader,
            ObjectProvider<ModuleContractProvider> contractProviders,
            boolean strict) {
        this.declarationLoader = declarationLoader;
        this.contractProviders = contractProviders;
        this.strict = strict;
    }

    @Override
    public void afterSingletonsInstantiated() {
        Map<String, String> declared = declarationLoader.load();
        if (declared.isEmpty()) {
            return;
        }
        Map<String, String> available = new LinkedHashMap<>();
        contractProviders.orderedStream().forEach(provider -> {
            try {
                provider.contractVersions().forEach(available::putIfAbsent);
            } catch (RuntimeException e) {
                LOG.debug("Mango module contract provider failed: provider={}, reason={}",
                        provider.getClass().getSimpleName(), e.toString());
            }
        });
        StringBuilder problems = new StringBuilder();
        for (Map.Entry<String, String> entry : declared.entrySet()) {
            String module = entry.getKey();
            String expected = entry.getValue();
            String actual = available.get(module);
            if (actual == null || actual.isBlank()) {
                // 无注册中心、单体形态或提供方尚未申报时不会有版本，属正常情况，不当作不一致。
                LOG.debug("Mango module {} contract {} is not reported by any serving instance", module, expected);
                continue;
            }
            if (!expected.equals(actual)) {
                append(problems, "module " + module + " declares contract " + expected
                        + " but the serving instance reports " + actual);
            }
        }
        if (problems.isEmpty()) {
            LOG.info("Mango module contracts validated: {}", declared);
            return;
        }
        String message = "Mango module contract mismatch: " + problems
                + ". Upgrade the consumer's <module>-api dependency or the provider, then rebuild";
        if (strict) {
            throw new IllegalStateException(message);
        }
        LOG.warn(message);
    }

    private static void append(StringBuilder problems, String problem) {
        if (!problems.isEmpty()) {
            problems.append("；");
        }
        problems.append(problem);
    }
}
