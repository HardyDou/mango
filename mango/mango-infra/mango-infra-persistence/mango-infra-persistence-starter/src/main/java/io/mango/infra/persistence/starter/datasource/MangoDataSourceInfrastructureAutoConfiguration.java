package io.mango.infra.persistence.starter.datasource;

import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.mapper.MapperFactoryBean;
import org.springframework.beans.BeansException;
import org.springframework.beans.PropertyValue;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.beans.factory.config.RuntimeBeanReference;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.env.Environment;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.core.type.filter.RegexPatternTypeFilter;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 按数据源生成 MyBatis 基础设施：每个数据源一份 SqlSessionFactory、SqlSessionTemplate、事务管理器。
 *
 * <p>为什么必须按数据源生成：Spring 把连接绑定在「DataSource 对象」上，MyBatis 的
 * {@code SpringManagedTransaction} 从自己工厂的 {@code Environment} 取那一个 DataSource。只有一个工厂时，
 * 模块 A 的 mapper 只能复用模块 B 已绑定的连接，跨模块调用必然串库。
 *
 * <p>主数据源沿用 MyBatis-Plus 自动配置生成的那一份（bean 名 {@code sqlSessionFactory}），这里只补齐其余数据源。
 */
@AutoConfiguration(after = PersistenceDataSourceAutoConfiguration.class)
@Conditional(PersistenceManagedDataSourceCondition.class)
@ConditionalOnClass(name = "org.apache.ibatis.session.SqlSessionFactory")
@ConditionalOnProperty(prefix = "mango.persistence.module-datasource", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public class MangoDataSourceInfrastructureAutoConfiguration
        implements BeanDefinitionRegistryPostProcessor, EnvironmentAware {

    static final String FACTORY_SUFFIX = "SqlSessionFactory";

    static final String TEMPLATE_SUFFIX = "SqlSessionTemplate";

    static final String TRANSACTION_MANAGER_SUFFIX = "TransactionManager";

    static final String MODULE_TRANSACTION_MANAGER_NAME = "moduleTransactionManager";

    private static final String DATASOURCES_ROOT = "mango.persistence.datasources";
    private static final String DATASOURCES_PREFIX = DATASOURCES_ROOT + ".";

    private static final String DEFAULT_MAPPER_LOCATIONS = "classpath*:/mango/mapper/**/*.xml";

    private Environment environment;

    private final ResourcePatternResolver resourceLoader = new PathMatchingResourcePatternResolver();

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void postProcessBeanDefinitionRegistry(BeanDefinitionRegistry registry) throws BeansException {
        String primary = primaryName();
        for (String name : datasourceNames()) {
            if (name.equals(primary)) {
                continue;
            }
            registerSqlSessionFactory(registry, name);
            registerSqlSessionTemplate(registry, name);
            registerTransactionManager(registry, name);
        }
        registerModuleTransactionManager(registry);
        markPrimaryFactory(registry, primary);
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
    }

    /**
     * mapper 定义要等所有 {@code BeanDefinitionRegistryPostProcessor}（含 {@code @MapperScan} 的扫描器）跑完才齐，
     * 因此这里用 {@code BeanFactoryPostProcessor}，而不是在本类的注册阶段就地改写。
     */
    @Bean
    static BeanFactoryPostProcessor mangoMapperDefinitionPostProcessor() {
        return new MangoMapperDefinitionPostProcessor();
    }

    private static PersistenceModuleDataSourceDefaults moduleDefaults(ConfigurableListableBeanFactory beanFactory) {
        if (beanFactory.containsBean("persistenceModuleDataSourceDefaults")) {
            return beanFactory.getBean("persistenceModuleDataSourceDefaults",
                    PersistenceModuleDataSourceDefaults.class);
        }
        return new PersistenceModuleDataSourceDefaults();
    }

    /**
     * 有多个工厂后，按类型注入 {@code SqlSessionFactory} 的代码（含 MyBatis 自己的 mapper 扫描器）必须能落到默认库那一份。
     */
    private void markPrimaryFactory(BeanDefinitionRegistry registry, String primary) {
        for (String beanName : new String[]{primary + FACTORY_SUFFIX, "sqlSessionFactory", "sqlSessionTemplate"}) {
            if (registry.containsBeanDefinition(beanName)) {
                registry.getBeanDefinition(beanName).setPrimary(true);
            }
        }
    }

    private void registerSqlSessionFactory(BeanDefinitionRegistry registry, String name) {
        String beanName = name + FACTORY_SUFFIX;
        if (registry.containsBeanDefinition(beanName)) {
            return;
        }
        AbstractBeanDefinition definition = BeanDefinitionBuilder
                .rootBeanDefinition(MangoModuleSqlSessionFactoryBean.class)
                .addConstructorArgValue(name)
                .addConstructorArgReference("persistenceDataSourceRegistry")
                .addConstructorArgValue(mapperLocations())
                .addConstructorArgReference("persistenceModuleDataSourceDefaults")
                .getBeanDefinition();
        definition.setRole(BeanDefinition.ROLE_INFRASTRUCTURE);
        registry.registerBeanDefinition(beanName, definition);
    }

    private void registerSqlSessionTemplate(BeanDefinitionRegistry registry, String name) {
        String beanName = name + TEMPLATE_SUFFIX;
        if (registry.containsBeanDefinition(beanName)) {
            return;
        }
        AbstractBeanDefinition definition = BeanDefinitionBuilder
                .rootBeanDefinition(SqlSessionTemplate.class)
                .addConstructorArgReference(name + FACTORY_SUFFIX)
                .getBeanDefinition();
        definition.setRole(BeanDefinition.ROLE_INFRASTRUCTURE);
        registry.registerBeanDefinition(beanName, definition);
    }

    private void registerTransactionManager(BeanDefinitionRegistry registry, String name) {
        String beanName = name + TRANSACTION_MANAGER_SUFFIX;
        if (registry.containsBeanDefinition(beanName)) {
            return;
        }
        AbstractBeanDefinition definition = BeanDefinitionBuilder
                .rootBeanDefinition(MangoModuleTransactionManagerFactoryBean.class)
                .addConstructorArgValue(name)
                .addConstructorArgReference("persistenceDataSourceRegistry")
                .getBeanDefinition();
        definition.setRole(BeanDefinition.ROLE_INFRASTRUCTURE);
        registry.registerBeanDefinition(beanName, definition);
    }

    /**
     * 默认事务管理器：{@code @Transactional} 不写管理器名时由它按上下文选到具体库的事务管理器。
     */
    private void registerModuleTransactionManager(BeanDefinitionRegistry registry) {
        if (registry.containsBeanDefinition(MODULE_TRANSACTION_MANAGER_NAME)) {
            return;
        }
        AbstractBeanDefinition definition = BeanDefinitionBuilder
                .rootBeanDefinition(MangoModuleTransactionManager.class)
                .addConstructorArgReference("persistenceDataSourceRegistry")
                .getBeanDefinition();
        definition.setPrimary(true);
        definition.setRole(BeanDefinition.ROLE_INFRASTRUCTURE);
        registry.registerBeanDefinition(MODULE_TRANSACTION_MANAGER_NAME, definition);
    }

    private List<Resource> mapperLocations() {
        String locations = environment.getProperty("mybatis-plus.mapper-locations", DEFAULT_MAPPER_LOCATIONS);
        List<Resource> resources = new ArrayList<>();
        for (String location : StringUtils.tokenizeToStringArray(locations, ",")) {
            try {
                resources.addAll(List.of(resourceLoader.getResources(location)));
            } catch (IOException ignored) {
                // 位置不存在时忽略，与 MyBatis 自身行为一致
            }
        }
        return resources;
    }

    private Set<String> datasourceNames() {
        // 用 Binder 读，配置文件和 MANGO_PERSISTENCE_DATASOURCES_<NAME>_URL 这类环境变量都能识别。
        Map<String, Object> bound = Binder.get(environment)
                .bind(DATASOURCES_ROOT, Bindable.mapOf(String.class, Object.class))
                .orElse(Map.of());
        return new LinkedHashSet<>(bound.keySet());
    }

    private String primaryName() {
        for (String name : datasourceNames()) {
            if (environment.getProperty(DATASOURCES_PREFIX + name + ".primary", Boolean.class, false)) {
                return name;
            }
        }
        return "primary";
    }
}
