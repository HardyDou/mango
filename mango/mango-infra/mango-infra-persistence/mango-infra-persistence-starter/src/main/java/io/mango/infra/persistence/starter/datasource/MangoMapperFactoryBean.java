package io.mango.infra.persistence.starter.datasource;

import io.mango.infra.persistence.api.datasource.PersistenceDataSourceContext;

import org.mybatis.spring.SqlSessionTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.ListableBeanFactory;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 按调用选择数据源的 mapper 工厂。
 *
 * <p>判断链只有一条：{@code @PersistenceDataSource} 上下文 &gt; 模块 {@code persistence-package} 映射 &gt; 默认库。
 * 选中的库决定用哪一份 {@code SqlSessionTemplate}，因此每次调用拿到的都是那个库自己的连接。
 *
 * <p>没有声明独立库的模块不会被换成这个工厂，单库部署仍走原路径。
 */
public class MangoMapperFactoryBean implements FactoryBean<Object>, BeanFactoryAware {

    private static final Logger LOGGER = LoggerFactory.getLogger(MangoMapperFactoryBean.class);

    private static final String PRIMARY_TEMPLATE_NAME = "sqlSessionTemplate";

    private static final String TEMPLATE_SUFFIX = "SqlSessionTemplate";

    private final Map<String, Object> mappers = new ConcurrentHashMap<>();

    private Class<?> mapperInterface;

    private PersistenceDataSourceRegistry registry;

    private PersistenceModuleDataSourceDefaults moduleDefaults;

    private ListableBeanFactory beanFactory;

    @Override
    public Object getObject() {
        Class<?> type = Objects.requireNonNull(mapperInterface, "mapperInterface");
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, new MapperDispatchHandler(type));
    }

    @Override
    public Class<?> getObjectType() {
        return mapperInterface;
    }

    @Override
    public boolean isSingleton() {
        return true;
    }

    @Override
    public void setBeanFactory(BeanFactory beanFactory) throws BeansException {
        if (beanFactory instanceof ListableBeanFactory listable) {
            this.beanFactory = listable;
        }
    }

    public void setMapperInterface(Class<?> mapperInterface) {
        this.mapperInterface = mapperInterface;
    }

    public void setDataSourceRegistry(PersistenceDataSourceRegistry registry) {
        this.registry = registry;
    }

    public void setModuleDefaults(PersistenceModuleDataSourceDefaults moduleDefaults) {
        this.moduleDefaults = moduleDefaults;
    }

    /**
     * {@code MapperScannerConfigurer} 会注入这两项，这里保留 setter 以便直接替换原工厂定义。
     */
    public void setSqlSessionTemplate(SqlSessionTemplate template) {
        // 每个数据源各有一份模板，统一在调用时按上下文解析
    }

    public void setSqlSessionFactory(org.apache.ibatis.session.SqlSessionFactory factory) {
        // 同上
    }

    public void setAddToConfig(boolean addToConfig) {
        // 同理：配置由各数据源的工厂各自持有，这里不需要转发
    }

    private String resolveDataSourceName() {
        // 模块包推入的归属库只用于选事务管理器，mapper 归属以包声明为准
        Optional<String> declared = PersistenceDataSourceContext.explicit();
        if (declared.isPresent() && registry.contains(declared.get())) {
            return declared.get();
        }
        declared.ifPresent(name -> LOGGER.warn(
                "Unknown datasource '{}' declared for mapper {}, falling back to module/primary", name, mapperInterface.getName()));
        return moduleDefaults.resolvePackage(mapperInterface.getPackageName())
                .filter(registry::contains)
                .orElse(registry.primaryName());
    }

    private Object mapper(String dataSourceName) {
        return mappers.computeIfAbsent(dataSourceName, name -> {
            String templateName = name.equals(registry.primaryName())
                    ? PRIMARY_TEMPLATE_NAME
                    : name + TEMPLATE_SUFFIX;
            SqlSessionTemplate template = beanFactory.getBean(templateName, SqlSessionTemplate.class);
            // 注解可以把某个 mapper 指到任意库，因此每个被选中的库都要认识这个接口
            if (!template.getConfiguration().hasMapper(mapperInterface)) {
                template.getConfiguration().addMapper(mapperInterface);
            }
            return template.getMapper(mapperInterface);
        });
    }

    private final class MapperDispatchHandler implements InvocationHandler {

        private final Class<?> type;

        private MapperDispatchHandler(Class<?> type) {
            this.type = type;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            if (method.getDeclaringClass() == Object.class) {
                return method.invoke(this, args);
            }
            try {
                return method.invoke(mapper(resolveDataSourceName()), args);
            } catch (InvocationTargetException e) {
                throw e.getTargetException();
            }
        }

        @Override
        public String toString() {
            return "MangoMapperProxy(" + type.getName() + ")";
        }

        @Override
        public boolean equals(Object other) {
            return this == other;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(this);
        }
    }
}
