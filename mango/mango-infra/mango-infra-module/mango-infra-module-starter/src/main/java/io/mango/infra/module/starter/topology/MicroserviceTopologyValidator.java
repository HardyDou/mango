package io.mango.infra.module.starter.topology;

import io.mango.infra.module.starter.ModuleMetadataLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 校验 {@code mango.microservice} 拓扑声明与当前进程实际能力是否一致。
 * <p>
 * 拓扑里写错一个服务地址或模块归属，症状是启动成功、几秒后跨进程调用 403/500（甚至报告在完全无关的启动步骤里），
 * 排查成本很高；这里在启动完成前点名错误并直接失败。只有「随本应用打包但未声明归属」这一条是提示，
 * {@code mango.microservice.strict=true} 时也升级为失败。
 */
public class MicroserviceTopologyValidator implements SmartInitializingSingleton {

    private static final Logger LOG = LoggerFactory.getLogger(MicroserviceTopologyValidator.class);

    private static final String MODULES_PREFIX = "mango.microservice.modules";
    private static final String SERVICES_PREFIX = "mango.microservice.services";
    private static final String STRICT_PROPERTY = "mango.microservice.strict";
    private static final String INNER_TOKEN_PROPERTY = "mango.web.inner.token";
    private static final String SERVED_MODULES_PROPERTY = "mango.resource.sync.modules";

    private final Environment environment;

    private final ModuleMetadataLoader metadataLoader;

    public MicroserviceTopologyValidator(Environment environment, ModuleMetadataLoader metadataLoader) {
        this.environment = environment;
        this.metadataLoader = metadataLoader;
    }

    @Override
    public void afterSingletonsInstantiated() {
        Map<String, String> modules = bind(MODULES_PREFIX);
        Map<String, String> services = bind(SERVICES_PREFIX);
        List<String> errors = new ArrayList<>();
        List<String> hints = new ArrayList<>();

        services.forEach((service, address) -> {
            if (!StringUtils.hasText(address)) {
                errors.add("mango.microservice.services." + service + " 没有地址");
            } else if (!isAbsoluteHttpAddress(address)) {
                errors.add("mango.microservice.services." + service + " 必须是 http(s) 绝对地址，当前是 " + address);
            }
        });
        modules.forEach((module, service) -> {
            if (!StringUtils.hasText(service)) {
                errors.add("mango.microservice.modules." + module + " 没有配置 service 名");
            } else if (!services.isEmpty() && !discoveryEnabled() && !services.containsKey(service)) {
                // 显式声明了服务地址即等于选择了固定寻址，此时引用未声明的服务一定会调用失败；
                // 开启服务发现（Nacos）时地址由注册中心给出，无需在拓扑里逐个声明。
                errors.add("mango.microservice.modules." + module + " 指向未声明的服务 " + service
                        + "，服务发现不会生成该地址，跨进程调用会失败");
            }
        });
        Set<String> localModules = localModuleCodes();
        if ((!modules.isEmpty() || !services.isEmpty()) && !StringUtils.hasText(
                environment.getProperty(INNER_TOKEN_PROPERTY))) {
            // 只有随本应用打包模块的进程才会做跨进程声明登记；网关这类无模块进程缺令牌只提示。
            String missingToken = "声明了 mango.microservice 拓扑但没有内部调用令牌：跨进程声明登记会被拒绝（403）；"
                    + "请配置 mango.microservice.token 或 " + INNER_TOKEN_PROPERTY;
            if (localModules.isEmpty()) {
                hints.add(missingToken);
            } else {
                errors.add(missingToken);
            }
        }
        errors.addAll(unmatchedServedModulePatterns(localModules));
        Set<String> declaredModuleKeys = new LinkedHashSet<>();
        modules.keySet().forEach(key -> declaredModuleKeys.add(normalizeModuleCode(key)));
        for (String module : localModules) {
            // 配置里模块名常带 mango- 前缀，本地模块码是短名（information / riskcontrol），比对时统一归一化。
            if (!modules.isEmpty() && !declaredModuleKeys.contains(normalizeModuleCode(module))) {
                hints.add("模块 " + module + " 随本应用打包，但 mango.microservice.modules 未声明归属，"
                        + "其它服务按模块名跨进程调用时解析不到地址");
            }
        }
        report(modules, services, errors, hints);
    }

    /** 去掉 {@code mango-} 前缀，让短模块码与带前缀的模块名可比。 */
    static String normalizeModuleCode(String moduleName) {
        String trimmed = moduleName == null ? "" : moduleName.trim();
        return trimmed.startsWith("mango-") ? trimmed.substring("mango-".length()) : trimmed;
    }

    /** 服务发现开启时，模块指向的服务不必出现在 {@code mango.microservice.services} 里。 */
    private boolean discoveryEnabled() {
        return Boolean.TRUE.equals(environment.getProperty("spring.cloud.discovery.enabled", Boolean.class)) 
                || Boolean.TRUE.equals(environment.getProperty("spring.cloud.nacos.discovery.enabled", Boolean.class));
    }

    private void report(Map<String, String> modules, Map<String, String> services, List<String> errors,
                        List<String> hints) {
        if (strict()) {
            errors.addAll(hints);
            hints = List.of();
        }
        hints.forEach(hint -> LOG.warn("Mango microservice topology mismatch: {}", hint));
        if (!errors.isEmpty()) {
            throw new IllegalStateException("Mango microservice topology mismatch: " + String.join("；", errors));
        }
        if (!modules.isEmpty() || !services.isEmpty()) {
            LOG.info("Mango microservice topology validated: modules={}, services={}", modules.keySet(),
                    services.keySet());
        }
    }

    /** {@code mango.resource.sync.modules} 里匹配不到本应用任何打包模块的模式：资源声明会整段静默跳过。 */
    private List<String> unmatchedServedModulePatterns(Set<String> localModules) {
        List<String> patterns = servedModulePatterns();
        if (patterns.isEmpty() || localModules.isEmpty()) {
            return List.of();
        }
        Set<String> localKeys = localModuleKeys(localModules);
        List<String> errors = new ArrayList<>();
        for (String pattern : patterns) {
            boolean matched = localKeys.stream().anyMatch(key -> matchesServedPattern(pattern, key));
            if (!matched) {
                errors.add(SERVED_MODULES_PROPERTY + " 的 " + pattern + " 没有匹配到本应用打包的任何模块"
                        + localModules + "，资源声明不会被登记");
            }
        }
        return errors;
    }

    private List<String> servedModulePatterns() {
        String raw = environment.getProperty(SERVED_MODULES_PROPERTY, "");
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .toList();
    }

    /**
     * 模块名与短模块码两种写法都要能匹配：模块名是 {@code mango-information}，资源清单里的模块码是
     * {@code information}，配置里两种写法都在用。
     */
    private static Set<String> localModuleKeys(Set<String> localModules) {
        Set<String> keys = new LinkedHashSet<>(localModules);
        localModules.forEach(code -> {
            if (code.startsWith("mango-")) {
                keys.add(code.substring("mango-".length()));
            }
        });
        return keys;
    }

    private static boolean matchesServedPattern(String pattern, String moduleCode) {
        return pattern.endsWith("*")
                ? moduleCode.startsWith(pattern.substring(0, pattern.length() - 1))
                : pattern.equals(moduleCode);
    }

    private static boolean isAbsoluteHttpAddress(String address) {
        try {
            URI uri = URI.create(address.trim());
            String scheme = uri.getScheme();
            return uri.isAbsolute() && uri.getHost() != null
                    && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private boolean strict() {
        return Boolean.parseBoolean(environment.getProperty(STRICT_PROPERTY, "false"));
    }

    private Map<String, String> bind(String prefix) {
        return Binder.get(environment)
                .bind(prefix, Bindable.mapOf(String.class, String.class))
                .orElse(Map.of());
    }

    private Set<String> localModuleCodes() {
        Set<String> codes = new LinkedHashSet<>();
        metadataLoader.load().forEach(metadata -> codes.add(metadata.moduleName()));
        return codes;
    }
}
