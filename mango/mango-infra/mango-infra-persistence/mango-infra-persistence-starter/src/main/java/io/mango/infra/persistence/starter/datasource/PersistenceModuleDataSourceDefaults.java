package io.mango.infra.persistence.starter.datasource;

import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

/**
 * 从模块元数据加载默认逻辑数据源。
 */
public class PersistenceModuleDataSourceDefaults {

    static final String MODULE_PROPERTIES_LOCATION = "META-INF/mango/module.properties";

    static final String MODULE_NAME_PROPERTY = "module-name";

    static final String PERSISTENCE_DATASOURCE_PROPERTY = "persistence-datasource";

    static final String PERSISTENCE_PACKAGE_PROPERTY = "persistence-package";

    private final Map<String, String> defaults;

    private final Map<String, String> packagedDefaults;

    public PersistenceModuleDataSourceDefaults() {
        this(loadDefaults(), loadPackagedDefaults());
    }

    public PersistenceModuleDataSourceDefaults(Map<String, String> defaults) {
        this(defaults, Map.of());
    }

    public PersistenceModuleDataSourceDefaults(Map<String, String> defaults, Map<String, String> packagedDefaults) {
        this.defaults = Collections.unmodifiableMap(new LinkedHashMap<>(defaults));
        this.packagedDefaults = Collections.unmodifiableMap(new LinkedHashMap<>(packagedDefaults));
    }

    /**
     * 包名到逻辑数据源的映射：模块在自己的 module.properties 里用 {@code persistence-package} 声明归属包。
     */
    public Map<String, String> packagedDefaults() {
        return packagedDefaults;
    }

    /**
     * 按类所在包匹配模块数据源：最长前缀优先，避免父包声明覆盖子模块声明。
     */
    public Optional<String> resolvePackage(String packageName) {
        if (!StringUtils.hasText(packageName)) {
            return Optional.empty();
        }
        String matched = null;
        for (String basePackage : packagedDefaults.keySet()) {
            if ((packageName.equals(basePackage) || packageName.startsWith(basePackage + "."))
                    && (matched == null || basePackage.length() > matched.length())) {
                matched = basePackage;
            }
        }
        return matched == null ? Optional.empty() : Optional.of(packagedDefaults.get(matched));
    }

    /**
     * 查询模块默认逻辑数据源。
     */
    public Optional<String> resolve(String moduleName) {
        if (!StringUtils.hasText(moduleName)) {
            return Optional.empty();
        }
        return Optional.ofNullable(defaults.get(moduleName.trim()));
    }

    /**
     * 所有模块默认逻辑数据源。
     */
    public Map<String, String> defaults() {
        return defaults;
    }

    private static Map<String, String> loadDefaults() {
        Map<String, String> result = new LinkedHashMap<>();
        ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
        try {
            Enumeration<URL> resources = classLoader.getResources(MODULE_PROPERTIES_LOCATION);
            while (resources.hasMoreElements()) {
                loadDefault(resources.nextElement()).ifPresent(defaultValue ->
                        result.put(defaultValue.moduleName(), defaultValue.datasource()));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load Mango persistence module datasource defaults", e);
        }
        return result;
    }

    private static Map<String, String> loadPackagedDefaults() {
        Map<String, String> result = new LinkedHashMap<>();
        ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
        try {
            Enumeration<URL> resources = classLoader.getResources(MODULE_PROPERTIES_LOCATION);
            while (resources.hasMoreElements()) {
                Properties properties = loadProperties(resources.nextElement());
                String dataSource = properties.getProperty(PERSISTENCE_DATASOURCE_PROPERTY);
                String basePackage = properties.getProperty(PERSISTENCE_PACKAGE_PROPERTY);
                if (StringUtils.hasText(dataSource) && StringUtils.hasText(basePackage)) {
                    result.put(basePackage.trim(), dataSource.trim());
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load Mango persistence module package defaults", e);
        }
        return result;
    }

    private static Optional<ModuleDefaultDataSource> loadDefault(URL resource) throws IOException {
        Properties properties = loadProperties(resource);
        String moduleName = properties.getProperty(MODULE_NAME_PROPERTY);
        String datasource = properties.getProperty(PERSISTENCE_DATASOURCE_PROPERTY);
        if (!StringUtils.hasText(moduleName) || !StringUtils.hasText(datasource)) {
            return Optional.empty();
        }
        return Optional.of(new ModuleDefaultDataSource(moduleName.trim(), datasource.trim()));
    }

    private static Properties loadProperties(URL resource) throws IOException {
        try (InputStream inputStream = resource.openStream()) {
            return PropertiesLoaderUtils.loadProperties(new InputStreamResource(inputStream));
        }
    }

    private record ModuleDefaultDataSource(String moduleName, String datasource) {
    }
}
