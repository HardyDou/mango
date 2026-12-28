package io.mango.infra.persistence.starter.datasource;

import io.mango.infra.persistence.api.datasource.PersistenceModuleDataSourceResolver;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

import javax.sql.DataSource;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Mango 多数据源自动配置。
 */
@AutoConfiguration(before = DataSourceAutoConfiguration.class,
        beforeName = "com.alibaba.druid.spring.boot3.autoconfigure.DruidDataSourceAutoConfigure")
@Conditional(PersistenceManagedDataSourceCondition.class)
@ConditionalOnClass(DataSource.class)
@EnableConfigurationProperties(PersistenceDataSourceProperties.class)
public class PersistenceDataSourceAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(PersistenceDataSourceRegistry.class)
    public PersistenceDataSourceRegistry persistenceDataSourceRegistry(PersistenceDataSourceProperties properties,
            Environment environment) {
        Map<String, DataSource> dataSources = new LinkedHashMap<>();
        properties.getDatasources().forEach((name, config) -> {
            if (config != null && StringUtils.hasText(config.getUrl())) {
                dataSources.put(name, buildDataSource(config));
            }
        });
        String primaryName = properties.primaryName();
        if (!dataSources.containsKey(primaryName)) {
            DataSource primary = buildPrimaryFromSpringDataSource(environment);
            if (primary == null) {
                throw new IllegalArgumentException("Mango datasources must declare a primary datasource: "
                        + primaryName + " (mango.persistence.datasources.*.primary)");
            }
            dataSources.put(primaryName, primary);
        }
        return new DefaultPersistenceDataSourceRegistry(primaryName, dataSources);
    }

    /**
     * 主数据源是从属的那一个：未在 {@code mango.persistence.datasources} 中命名时沿用 {@code spring.datasource}，
     * 这样给单个模块加独立库不需要把主库配置复制一遍。
     */
    private static DataSource buildPrimaryFromSpringDataSource(Environment environment) {
        String url = environment.getProperty("spring.datasource.url");
        if (!StringUtils.hasText(url)) {
            return null;
        }
        PersistenceDataSourceProperties.DataSourceConfig config = new PersistenceDataSourceProperties.DataSourceConfig();
        config.setUrl(url);
        config.setUsername(environment.getProperty("spring.datasource.username"));
        config.setPassword(environment.getProperty("spring.datasource.password"));
        config.setDriverClassName(environment.getProperty("spring.datasource.driver-class-name"));
        return buildDataSource(config);
    }

    /**
     * 默认数据源：按上下文路由到具体库，没有上下文时落默认库。
     *
     * <p>模块声明了独立库时，该模块的 mapper 用自己那套 SqlSessionFactory（不经过这里），
     * 这里只承担「未声明归属的代码 + 事务内显式切换」这一条路径。
     */
    @Bean
    @Primary
    @ConditionalOnMissingBean(DataSource.class)
    public DataSource dataSource(PersistenceDataSourceRegistry registry) {
        return new MangoRoutingDataSource(registry);
    }

    @Bean
    @ConditionalOnMissingBean(PersistenceModuleDataSourceDefaults.class)
    public PersistenceModuleDataSourceDefaults persistenceModuleDataSourceDefaults() {
        return new PersistenceModuleDataSourceDefaults();
    }

    @Bean
    @ConditionalOnMissingBean(PersistenceModuleDataSourceResolver.class)
    public PersistenceModuleDataSourceResolver persistenceModuleDataSourceResolver(
            PersistenceDataSourceProperties properties,
            PersistenceModuleDataSourceDefaults moduleDefaults,
            PersistenceDataSourceRegistry registry) {
        return new DefaultPersistenceModuleDataSourceResolver(properties, moduleDefaults, registry);
    }

    @Bean
    @ConditionalOnMissingBean(PersistenceDataSourceAspect.class)
    @ConditionalOnClass(name = "org.aspectj.lang.annotation.Aspect")
    @ConditionalOnProperty(prefix = "mango.persistence.datasource-routing",
            name = "annotation-enabled",
            havingValue = "true",
            matchIfMissing = true)
    public PersistenceDataSourceAspect persistenceDataSourceAspect() {
        return new PersistenceDataSourceAspect();
    }

    /**
     * 模块默认事务管理器：模块用 {@code persistence-package} 声明归属包，包内 {@code @Transactional}
     * 自动落到模块库的事务管理器上。
     */
    @Bean
    @ConditionalOnMissingBean(ModuleDataSourceAspect.class)
    @ConditionalOnClass(name = "org.aspectj.lang.annotation.Aspect")
    @ConditionalOnProperty(prefix = "mango.persistence.datasource-routing",
            name = "module-enabled",
            havingValue = "true",
            matchIfMissing = true)
    public ModuleDataSourceAspect moduleDataSourceAspect(PersistenceModuleDataSourceDefaults moduleDefaults) {
        return new ModuleDataSourceAspect(moduleDefaults);
    }

    /**
     * 启动期校验多数据源配置：引用了不存在的数据源直接失败，其余「配了但没生效」的情况打 WARN。
     */
    @Bean
    @ConditionalOnMissingBean(PersistenceDataSourceConfigurationValidator.class)
    public PersistenceDataSourceConfigurationValidator persistenceDataSourceConfigurationValidator(
            PersistenceDataSourceRegistry registry, PersistenceDataSourceProperties properties,
            org.springframework.beans.factory.ObjectProvider<PersistenceModuleDataSourceDefaults> moduleDefaults,
            Environment environment) {
        return new PersistenceDataSourceConfigurationValidator(registry, properties,
                moduleDefaults.getIfAvailable(PersistenceModuleDataSourceDefaults::new), environment);
    }

    static DataSource buildDataSource(PersistenceDataSourceProperties.DataSourceConfig config) {
        DataSourceBuilder<?> builder = DataSourceBuilder.create()
                .url(config.getUrl())
                .username(config.getUsername())
                .password(config.getPassword());
        if (StringUtils.hasText(config.getDriverClassName())) {
            builder.driverClassName(config.getDriverClassName());
        }
        return builder.build();
    }
}
