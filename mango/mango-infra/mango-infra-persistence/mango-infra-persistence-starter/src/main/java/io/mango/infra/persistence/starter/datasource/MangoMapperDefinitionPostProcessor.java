package io.mango.infra.persistence.starter.datasource;

import org.mybatis.spring.mapper.MapperFactoryBean;
import org.springframework.beans.BeansException;
import org.springframework.beans.MutablePropertyValues;
import org.springframework.beans.PropertyValue;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.config.RuntimeBeanReference;
import org.springframework.core.Ordered;
import org.springframework.util.ClassUtils;

/**
 * 把「包名属于某个独立库」的 mapper 定义换成按调用选库的工厂。
 *
 * <p>必须在 {@code @MapperScan} 的扫描器之后执行：它是
 * {@code BeanDefinitionRegistryPostProcessor}，注册顺序不受本框架控制。
 */
class MangoMapperDefinitionPostProcessor implements BeanFactoryPostProcessor, Ordered {

    private static final String REGISTRY_BEAN = "persistenceDataSourceRegistry";

    private static final String DEFAULTS_BEAN = "persistenceModuleDataSourceDefaults";

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) throws BeansException {
        PersistenceModuleDataSourceDefaults defaults = moduleDefaults(beanFactory);
        if (defaults.packagedDefaults().isEmpty()) {
            return;
        }
        for (String beanName : beanFactory.getBeanDefinitionNames()) {
            BeanDefinition definition = beanFactory.getBeanDefinition(beanName);
            if (!MapperFactoryBean.class.getName().equals(definition.getBeanClassName())) {
                continue;
            }
            PropertyValue mapperInterface = definition.getPropertyValues().getPropertyValue("mapperInterface");
            if (mapperInterface == null) {
                continue;
            }
            Class<?> type = mapperInterfaceType(mapperInterface.getValue(), beanFactory.getBeanClassLoader());
            if (type == null || defaults.resolvePackage(type.getPackageName()).isEmpty()) {
                continue;
            }
            definition.setBeanClassName(MangoMapperFactoryBean.class.getName());
            // 原来的定义是按类型自动装配的（只有一个工厂时够用），多库后必须显式装配
            if (definition instanceof AbstractBeanDefinition abstractDefinition) {
                // 扫描器把 mapper 接口作为构造参数塞进来（MapperFactoryBean 有这个构造器），换成工厂后不需要
                abstractDefinition.getConstructorArgumentValues().clear();
                abstractDefinition.setAutowireMode(AbstractBeanDefinition.AUTOWIRE_NO);
                abstractDefinition.setDependencyCheck(AbstractBeanDefinition.DEPENDENCY_CHECK_NONE);
            }
            // 原来的工厂引用指向默认库那一份，留着会被按类型注入并和模块库的工厂打架
            MutablePropertyValues values = definition.getPropertyValues();
            values.getPropertyValueList().removeIf(value -> "sqlSessionFactory".equals(value.getName())
                    || "sqlSessionTemplate".equals(value.getName())
                    || "addToConfig".equals(value.getName()));
            definition.getPropertyValues().add("dataSourceRegistry", new RuntimeBeanReference(REGISTRY_BEAN));
            definition.getPropertyValues().add("moduleDefaults", new RuntimeBeanReference(DEFAULTS_BEAN));
        }
    }

    /**
     * {@code @MapperScan} 把接口以 {@code Class} 直接写进定义，手工声明的定义里则可能是类名字符串。
     */
    private static Class<?> mapperInterfaceType(Object value, ClassLoader classLoader) {
        if (value instanceof Class<?> type) {
            return type;
        }
        try {
            return ClassUtils.forName(String.valueOf(value), classLoader);
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    private static PersistenceModuleDataSourceDefaults moduleDefaults(ConfigurableListableBeanFactory beanFactory) {
        if (beanFactory.containsBean(DEFAULTS_BEAN)) {
            return beanFactory.getBean(DEFAULTS_BEAN, PersistenceModuleDataSourceDefaults.class);
        }
        return new PersistenceModuleDataSourceDefaults();
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
