package io.mango.infra.module.starter.topology;

import io.mango.infra.module.starter.ModuleMetadataLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 校验 {@code mango.microservice} 拓扑声明与当前进程实际能力是否一致。
 * <p>
 * 拓扑里写错一个模块名或服务名，症状是运行期跨进程调用 404/503，排查成本很高；
 * 这里在启动完成前点名不一致之处。{@code mango.microservice.strict=true} 时直接失败。
 */
public class MicroserviceTopologyValidator implements SmartInitializingSingleton {

    private static final Logger LOG = LoggerFactory.getLogger(MicroserviceTopologyValidator.class);

    private static final String MODULES_PREFIX = "mango.microservice.modules";
    private static final String SERVICES_PREFIX = "mango.microservice.services";
    private static final String STRICT_PROPERTY = "mango.microservice.strict";

    private final Environment environment;

    private final ModuleMetadataLoader metadataLoader;

    public MicroserviceTopologyValidator(Environment environment, ModuleMetadataLoader metadataLoader) {
        this.environment = environment;
        this.metadataLoader = metadataLoader;
    }

    @Override
    public void afterSingletonsInstantiated() {
        Map<String, String> modules = bind(MODULES_PREFIX);
        if (modules.isEmpty()) {
            return;
        }
        Map<String, String> services = bind(SERVICES_PREFIX);
        List<String> problems = new ArrayList<>();
        modules.forEach((module, service) -> {
            if (!services.containsKey(service)) {
                problems.add("mango.microservice.modules." + module + " 指向未声明的服务 " + service
                        + "，服务发现不会生成该地址，跨进程调用会失败");
            }
        });
        Set<String> localModules = localModuleCodes();
        for (String module : localModules) {
            if (!modules.containsKey(module)) {
                problems.add("模块 " + module + " 随本应用打包，但 mango.microservice.modules 未声明归属，"
                        + "其它服务按模块名跨进程调用时解析不到地址");
            }
        }
        if (problems.isEmpty()) {
            LOG.info("Mango microservice topology validated: modules={}, services={}", modules.keySet(),
                    services.keySet());
            return;
        }
        if (strict()) {
            throw new IllegalStateException("Mango microservice topology mismatch: " + String.join("；", problems));
        }
        problems.forEach(problem -> LOG.warn("Mango microservice topology mismatch: {}", problem));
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
