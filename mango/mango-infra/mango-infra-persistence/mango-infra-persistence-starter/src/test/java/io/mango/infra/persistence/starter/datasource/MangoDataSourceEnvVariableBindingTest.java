package io.mango.infra.persistence.starter.datasource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 环境变量形态的数据源声明（MANGO_PERSISTENCE_DATASOURCES_&lt;NAME&gt;_URL）必须和配置文件等价。
 * 这里用真实类型的系统环境属性源验证映射，避免依赖进程环境变量。
 */
class MangoDataSourceEnvVariableBindingTest {

    @Test
    void environmentVariableDatasourceRegistersModuleBeans() {
        MockEnvironment environment = new MockEnvironment();
        environment.getPropertySources().addFirst(new SystemEnvironmentPropertySource("systemEnvironment", Map.of(
                "MANGO_PERSISTENCE_DATASOURCES_PRIMARY_PRIMARY", "true",
                "MANGO_PERSISTENCE_DATASOURCES_PRIMARY_URL", "jdbc:h2:mem:env_primary",
                "MANGO_PERSISTENCE_DATASOURCES_ENVBIND_URL", "jdbc:h2:mem:envbind")));

        MangoDataSourceInfrastructureAutoConfiguration configuration = new MangoDataSourceInfrastructureAutoConfiguration();
        configuration.setEnvironment(environment);
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        configuration.postProcessBeanDefinitionRegistry(beanFactory);

        assertThat(beanFactory.containsBeanDefinition("envbindSqlSessionFactory")).isTrue();
        assertThat(beanFactory.containsBeanDefinition("envbindSqlSessionTemplate")).isTrue();
        assertThat(beanFactory.containsBeanDefinition("envbindTransactionManager")).isTrue();
        assertThat(beanFactory.containsBeanDefinition("primarySqlSessionFactory")).isFalse();
    }
}
