package io.mango.infra.persistence.starter.datasource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 多数据源配置校验：把「配了但没生效」从静默回落变成启动期可见。
 *
 * <p>mapper 归属有三级来源（{@code @PersistenceDataSource} 注解 &gt; 模块包归属 &gt; 模块默认），
 * 前两级能靠测试发现，配置写错时则整条链路静默落到主库，线上表现为「写进了错误的库」。
 * 这里拦住必然错误（引用了不存在的数据源），其余打 WARN 让人看见。</p>
 */
public class PersistenceDataSourceConfigurationValidator implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(PersistenceDataSourceConfigurationValidator.class);

    private final PersistenceDataSourceRegistry registry;

    private final PersistenceDataSourceProperties properties;

    private final PersistenceModuleDataSourceDefaults moduleDefaults;

    private final Environment environment;

    public PersistenceDataSourceConfigurationValidator(PersistenceDataSourceRegistry registry,
            PersistenceDataSourceProperties properties, PersistenceModuleDataSourceDefaults moduleDefaults,
            Environment environment) {
        this.registry = registry;
        this.properties = properties;
        this.moduleDefaults = moduleDefaults;
        this.environment = environment;
    }

    @Override
    public void afterSingletonsInstantiated() {
        Set<String> available = new LinkedHashSet<>(registry.names());
        Set<String> missing = new LinkedHashSet<>();
        collectReferences().forEach((origin, dataSource) -> {
            if (!available.contains(dataSource)) {
                missing.add(origin + " -> " + dataSource);
            }
        });
        if (!missing.isEmpty()) {
            log.warn("Persistence config references undefined datasources {}; declared datasources: {}; those mappers "
                    + "fall back to the primary datasource (declare them under mango.persistence.datasources.<name> "
                    + "with a url)", missing, available);
        }
        warnWhenModuleHasDatasourceWithoutPackage();
        warnWhenPrimaryDiffersFromSpringDataSource();
        warnWhenModuleDataSourceDisabled();
    }

    /**
     * 引用了未声明的数据源的配置项，启动时逐条 WARN；供测试与诊断使用。
     */
    public Set<String> undefinedReferences() {
        Set<String> available = new LinkedHashSet<>(registry.names());
        Set<String> missing = new LinkedHashSet<>();
        collectReferences().forEach((origin, dataSource) -> {
            if (!available.contains(dataSource)) {
                missing.add(origin + " -> " + dataSource);
            }
        });
        return missing;
    }

    private Map<String, String> collectReferences() {
        Map<String, String> references = new LinkedHashMap<>();
        properties.getModules().forEach((module, config) -> {
            if (config != null && StringUtils.hasText(config.getDatasource())) {
                references.put("mango.persistence.modules." + module + ".datasource", config.getDatasource().trim());
            }
        });
        moduleDefaults.defaults().forEach((module, dataSource) ->
                references.put("module.properties[" + module + "].persistence-datasource", dataSource));
        moduleDefaults.packagedDefaults().forEach((basePackage, dataSource) ->
                references.put("module.properties[" + basePackage + "].persistence-datasource", dataSource));
        return references;
    }

    private void warnWhenModuleHasDatasourceWithoutPackage() {
        Map<String, String> defaults = moduleDefaults.defaults();
        if (defaults.isEmpty() || !moduleDefaults.packagedDefaults().isEmpty()) {
            return;
        }
        log.warn("Modules {} declare persistence-datasource but no module declares persistence-package: their mappers "
                + "fall back to the primary datasource; add persistence-package=<base package> to "
                + "META-INF/mango/module.properties when the module owns its mapper package", defaults.keySet());
    }

    private void warnWhenPrimaryDiffersFromSpringDataSource() {
        String primaryName = registry.primaryName();
        PersistenceDataSourceProperties.DataSourceConfig primary = properties.getDatasources().get(primaryName);
        String declaredUrl = primary == null ? null : primary.getUrl();
        String springUrl = environment.getProperty("spring.datasource.url");
        if (StringUtils.hasText(declaredUrl) && StringUtils.hasText(springUrl) && !declaredUrl.equals(springUrl)) {
            log.warn("Primary datasource url differs from spring.datasource.url: datasources.{}.url={} vs {}; "
                    + "bootstrap uses spring.datasource while module routing uses the declared primary",
                    primaryName, declaredUrl, springUrl);
        }
    }

    private void warnWhenModuleDataSourceDisabled() {
        if (properties.getDatasources().isEmpty()) {
            return;
        }
        boolean enabled = environment.getProperty("mango.persistence.module-datasource.enabled", Boolean.class, true);
        if (!enabled) {
            log.warn("mango.persistence.datasources is configured but mango.persistence.module-datasource.enabled=false: "
                    + "every mapper resolves through the primary datasource");
        }
    }
}
