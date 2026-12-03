package io.mango.infra.persistence.starter.datasource;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;

import org.apache.ibatis.annotations.Mapper;
import com.baomidou.mybatisplus.core.MybatisXMLLanguageDriver;
import org.apache.ibatis.session.SqlSessionFactory;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.io.Resource;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.core.type.filter.RegexPatternTypeFilter;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 按数据源生成 SqlSessionFactory。
 *
 * <p>每个数据源一份 Configuration：{@code DataSourceUtils} 的连接缓存 key 就是 DataSource 对象，
 * 因此事务内能同时持有两条连接。插件、审计填充必须逐份拷贝，否则某个库会静默失去租户过滤或分页。
 */
public class MangoModuleSqlSessionFactoryBean
        implements FactoryBean<SqlSessionFactory>, InitializingBean, BeanFactoryAware {

    private final String dataSourceName;

    private final PersistenceDataSourceRegistry registry;

    private final List<Resource> mapperLocations;

    private final PersistenceModuleDataSourceDefaults moduleDefaults;

    private BeanFactory beanFactory;

    private SqlSessionFactory factory;

    public MangoModuleSqlSessionFactoryBean(String dataSourceName, PersistenceDataSourceRegistry registry,
            List<Resource> mapperLocations, PersistenceModuleDataSourceDefaults moduleDefaults) {
        this.dataSourceName = dataSourceName;
        this.registry = registry;
        this.mapperLocations = mapperLocations == null ? List.of() : mapperLocations;
        this.moduleDefaults = moduleDefaults == null ? new PersistenceModuleDataSourceDefaults() : moduleDefaults;
    }

    @Override
    public void setBeanFactory(BeanFactory beanFactory) throws BeansException {
        this.beanFactory = beanFactory;
    }

    @Override
    public void afterPropertiesSet() throws Exception {
        MybatisSqlSessionFactoryBean builder = new MybatisSqlSessionFactoryBean();
        builder.setDataSource(registry.get(dataSourceName));
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.setDefaultScriptingLanguage(MybatisXMLLanguageDriver.class);
        builder.setConfiguration(configuration);
        if (!mapperLocations.isEmpty()) {
            builder.setMapperLocations(mapperLocations.toArray(new Resource[0]));
        }
        MybatisPlusInterceptor interceptor = uniqueBean(MybatisPlusInterceptor.class);
        if (interceptor != null) {
            builder.setPlugins(interceptor);
        }
        MetaObjectHandler metaObjectHandler = uniqueBean(MetaObjectHandler.class);
        if (metaObjectHandler != null) {
            GlobalConfig globalConfig = new GlobalConfig();
            globalConfig.setMetaObjectHandler(metaObjectHandler);
            globalConfig.setBanner(false);
            builder.setGlobalConfig(globalConfig);
        }
        this.factory = builder.getObject();
        if (factory == null) {
            throw new IllegalStateException("Failed to build SqlSessionFactory for datasource: " + dataSourceName);
        }
        for (Class<?> mapper : mappersOf(dataSourceName)) {
            if (!factory.getConfiguration().hasMapper(mapper)) {
                factory.getConfiguration().addMapper(mapper);
            }
        }
    }

    /**
     * 只注册「声明归属本库」的 mapper：别的库的接口注册进来会抢走本该由默认库处理的调用。
     */
    private List<Class<?>> mappersOf(String name) {
        List<Class<?>> mappers = new ArrayList<>();
        Set<String> packages = new LinkedHashSet<>();
        moduleDefaults.packagedDefaults().forEach((basePackage, datasource) -> {
            if (name.equals(datasource)) {
                packages.add(basePackage);
            }
        });
        if (packages.isEmpty()) {
            return mappers;
        }
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(AnnotatedBeanDefinition beanDefinition) {
                return beanDefinition.getMetadata().isInterface();
            }
        };
        scanner.addIncludeFilter(new AnnotationTypeFilter(Mapper.class));
        scanner.addIncludeFilter(new RegexPatternTypeFilter(Pattern.compile(".*Mapper")));
        for (String basePackage : packages) {
            for (var candidate : scanner.findCandidateComponents(basePackage)) {
                try {
                    Class<?> type = Class.forName(candidate.getBeanClassName());
                    if (isMapperInterface(type) && !mappers.contains(type)) {
                        mappers.add(type);
                    }
                } catch (ClassNotFoundException ignored) {
                    // 类不可加载时跳过，归属问题由启动校验暴露
                }
            }
        }
        return mappers;
    }

    private <T> T uniqueBean(Class<T> type) {
        if (!(beanFactory instanceof ListableBeanFactory listable)) {
            return null;
        }
        String[] names = listable.getBeanNamesForType(type);
        return names.length == 0 ? null : listable.getBean(type);
    }

    @Override
    public SqlSessionFactory getObject() {
        return factory;
    }

    @Override
    public Class<?> getObjectType() {
        return SqlSessionFactory.class;
    }

    static boolean isMapperInterface(Class<?> candidate) {
        return candidate.isInterface()
                && (candidate.isAnnotationPresent(Mapper.class) || candidate.getSimpleName().endsWith("Mapper"));
    }
}
