package io.mango.infra.module.starter.topology;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

/**
 * 从 classpath 加载消费者声明的模块契约版本。
 * <p>
 * 文件位置 {@code META-INF/mango/module-contracts.properties}，内容为 {@code 模块名=契约版本}。
 * 多个依赖声明同一模块时以先出现的为准，便于业务仓覆盖平台默认声明。
 */
public class ModuleContractDeclarationLoader {

    public static final String CONTRACT_PROPERTIES_LOCATION = "META-INF/mango/module-contracts.properties";

    public Map<String, String> load() {
        Map<String, String> declarations = new LinkedHashMap<>();
        ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
        if (classLoader == null) {
            classLoader = ModuleContractDeclarationLoader.class.getClassLoader();
        }
        try {
            Enumeration<URL> resources = classLoader.getResources(CONTRACT_PROPERTIES_LOCATION);
            while (resources.hasMoreElements()) {
                URL resource = resources.nextElement();
                Properties properties = loadProperties(resource);
                for (String module : properties.stringPropertyNames()) {
                    String version = properties.getProperty(module);
                    if (module == null || module.isBlank() || version == null || version.isBlank()) {
                        continue;
                    }
                    declarations.putIfAbsent(module.trim(), version.trim());
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load Mango module contract declarations", e);
        }
        return declarations;
    }

    private Properties loadProperties(URL resource) throws IOException {
        try (InputStream inputStream = resource.openStream()) {
            return PropertiesLoaderUtils.loadProperties(new InputStreamResource(inputStream));
        }
    }
}
