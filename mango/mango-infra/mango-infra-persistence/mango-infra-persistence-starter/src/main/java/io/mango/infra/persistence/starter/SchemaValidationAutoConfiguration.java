package io.mango.infra.persistence.starter;

import io.mango.infra.persistence.starter.datasource.PersistenceDataSourceRegistry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据库结构校验自动配置。
 */
@AutoConfiguration(after = PersistenceAutoConfiguration.class)
@EnableConfigurationProperties(PersistenceProperties.class)
public class SchemaValidationAutoConfiguration {

    private static final Logger LOGGER = LoggerFactory.getLogger(SchemaValidationAutoConfiguration.class);

    @Bean
    @ConditionalOnBean(DataSource.class)
    @ConditionalOnProperty(prefix = "mango.persistence.schema-validation",
            name = "enabled",
            havingValue = "true",
            matchIfMissing = true)
    @ConditionalOnProperty(prefix = "mango.bootstrap", name = "mode", havingValue = "runtime")
    public ApplicationRunner persistenceSchemaValidationRunner(DataSource dataSource,
                                                               ObjectProvider<PersistenceDataSourceRegistry> registries,
                                                               PersistenceProperties properties) {
        return args -> new SchemaValidationRunner(validateTargets(dataSource, registries),
                properties.getSchemaValidation()).run();
    }

    /**
     * 每个数据源各校验一遍：模块库的表结构不能因为只校验默认库而失去保护。
     */
    private static Map<String, DataSource> validateTargets(DataSource dataSource,
                                                           ObjectProvider<PersistenceDataSourceRegistry> registries) {
        PersistenceDataSourceRegistry registry = registries.getIfAvailable();
        if (registry == null || registry.names().size() <= 1) {
            return Map.of("default", dataSource);
        }
        Map<String, DataSource> targets = new LinkedHashMap<>();
        for (String name : registry.names()) {
            registry.find(name).ifPresent(value -> targets.put(name, value));
        }
        LOGGER.debug("数据库结构校验目标: {}", targets.keySet());
        return targets;
    }
}
