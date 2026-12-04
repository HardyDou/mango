package io.mango.infra.persistence.starter.datasource;

import io.mango.infra.persistence.starter.datasource.job.JobMarkerMapper;
import io.mango.infra.persistence.starter.datasource.notice.NoticeMarkerMapper;

import org.junit.jupiter.api.Test;
import org.mybatis.spring.mapper.MapperFactoryBean;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.RootBeanDefinition;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 替换只发生在「包名被声明归属某个独立库」的 mapper 上，其余定义保持原样。 */
class MangoMapperDefinitionPostProcessorTest {

    @Test
    void mappersOutsideDeclaredPackagesKeepTheirOriginalDefinition() {
        DefaultListableBeanFactory beanFactory = beanFactoryWithMappers();

        new MangoMapperDefinitionPostProcessor().postProcessBeanFactory(beanFactory);

        assertThat(beanFactory.getBeanDefinition("jobMarkerMapper").getBeanClassName())
                .isEqualTo(MapperFactoryBean.class.getName());
        assertThat(beanFactory.getBeanDefinition("noticeMarkerMapper").getBeanClassName())
                .isEqualTo(MapperFactoryBean.class.getName());
    }

    @Test
    void onlyMappersOfDeclaredPackageAreSwitchedToTheDispatchingFactory() {
        DefaultListableBeanFactory beanFactory = beanFactoryWithMappers();
        beanFactory.registerSingleton("persistenceModuleDataSourceDefaults",
                new PersistenceModuleDataSourceDefaults(Map.of("mango-job", "job"),
                        Map.of("io.mango.infra.persistence.starter.datasource.job", "job")));

        new MangoMapperDefinitionPostProcessor().postProcessBeanFactory(beanFactory);

        AbstractBeanDefinition job = (AbstractBeanDefinition) beanFactory.getBeanDefinition("jobMarkerMapper");
        assertThat(job.getBeanClassName()).isEqualTo(MangoMapperFactoryBean.class.getName());
        assertThat(job.getAutowireMode()).isEqualTo(AbstractBeanDefinition.AUTOWIRE_NO);
        assertThat(job.getConstructorArgumentValues().isEmpty()).isTrue();
        assertThat(job.getPropertyValues().getPropertyValue("sqlSessionFactory")).isNull();
        assertThat(job.getPropertyValues().getPropertyValue("dataSourceRegistry")).isNotNull();
        assertThat(job.getPropertyValues().getPropertyValue("moduleDefaults")).isNotNull();

        assertThat(beanFactory.getBeanDefinition("noticeMarkerMapper").getBeanClassName())
                .isEqualTo(MapperFactoryBean.class.getName());
    }

    private DefaultListableBeanFactory beanFactoryWithMappers() {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        beanFactory.setBeanClassLoader(getClass().getClassLoader());
        beanFactory.registerBeanDefinition("jobMarkerMapper", mapperDefinition(JobMarkerMapper.class));
        beanFactory.registerBeanDefinition("noticeMarkerMapper", mapperDefinition(NoticeMarkerMapper.class));
        return beanFactory;
    }

    /** 复刻 @MapperScan 产出的定义：构造参数带接口、按类型自动装配、引用默认库工厂。 */
    private RootBeanDefinition mapperDefinition(Class<?> mapperInterface) {
        RootBeanDefinition definition = new RootBeanDefinition(MapperFactoryBean.class);
        definition.getConstructorArgumentValues().addGenericArgumentValue(mapperInterface);
        definition.getPropertyValues().add("mapperInterface", mapperInterface);
        definition.getPropertyValues().add("sqlSessionFactory", null);
        definition.setAutowireMode(AbstractBeanDefinition.AUTOWIRE_BY_TYPE);
        return definition;
    }
}
