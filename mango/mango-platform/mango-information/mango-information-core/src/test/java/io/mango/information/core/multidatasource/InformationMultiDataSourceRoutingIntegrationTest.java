package io.mango.information.core.multidatasource;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;

import io.mango.infra.context.support.MangoContextTaskDecorator;
import io.mango.infra.persistence.starter.PersistenceMybatisPlusAutoConfiguration;
import io.mango.infra.persistence.starter.datasource.PersistenceDataSourceAutoConfiguration;
import io.mango.infra.persistence.starter.datasource.MangoDataSourceInfrastructureAutoConfiguration;
import io.mango.infra.persistence.starter.datasource.PersistenceDataSourceRegistry;
import io.mango.infra.persistence.starter.datasource.PersistenceModuleDataSourceDefaults;
import io.mango.information.core.mapper.InformationFormMapper;
import io.mango.information.core.multidatasource.module.ModuleTransactionalProbe;
import io.mango.information.plain.PlainTransactionalProbe;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.sql.DataSource;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 路由式多数据源（pigx 模式）下的模块库语义：全局只有一个 SqlSessionFactory 与一个事务管理器，
 * 连接在事务开始时按 {@code persistence-package} 决定；没配置模块库的包按主库处理。
 */
@SpringBootTest(classes = {
        PersistenceDataSourceAutoConfiguration.class,
        DataSourceAutoConfiguration.class,
        DataSourceTransactionManagerAutoConfiguration.class,
        TransactionAutoConfiguration.class,
        MybatisPlusAutoConfiguration.class,
        PersistenceMybatisPlusAutoConfiguration.class,
        MangoDataSourceInfrastructureAutoConfiguration.class,
        InformationMultiDataSourceRoutingIntegrationTest.TestConfig.class
})
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:module_primary;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "mango.persistence.datasources.information.url=jdbc:h2:mem:module_information;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "mango.persistence.datasources.information.username=sa",
        "mango.persistence.datasources.information.password=",
        "mango.persistence.datasources.information.driver-class-name=org.h2.Driver",
        "spring.main.allow-bean-definition-overriding=true",
        "spring.flyway.enabled=false",
        "mango.persistence.mybatis-plus.tenant.enabled=false"
})
class InformationMultiDataSourceRoutingIntegrationTest {

    private static final String SCHEMA = "db/migration/mango-information/V1__init_mango_information.sql";

    @Autowired
    private PersistenceDataSourceRegistry registry;

    @Autowired
    private InformationFormMapper formMapper;

    @Autowired
    private ModuleTransactionalProbe moduleProbe;

    @Autowired
    private PlainTransactionalProbe plainProbe;

    @BeforeEach
    void setUp() {
        for (String name : new String[] {"primary", "information"}) {
            DataSource dataSource = registry.get(name);
            ResourceDatabasePopulator populator = new ResourceDatabasePopulator(new ClassPathResource(SCHEMA));
            populator.setContinueOnError(true);
            populator.execute(dataSource);
            new JdbcTemplate(dataSource).update("delete from information_form");
        }
    }

    @Test
    @DisplayName("只配模块数据源时主库是隐式的")
    void primaryDatasourceIsImplicit() {
        assertThat(registry.primaryName()).isEqualTo("primary");
        assertThat(registry.names()).contains("primary", "information");
        assertThat(registry.get("primary")).isSameAs(registry.get(registry.primaryName()));
    }

    @Test
    @DisplayName("模块包内的普通 @Transactional 写入落到模块库并提交")
    void modulePackageWritesToModuleDatasource() {
        moduleProbe.insert("module-commit");
        assertThat(rows("information")).isEqualTo(1);
        assertThat(rows("primary")).isZero();
    }

    @Test
    @DisplayName("模块包内的事务回滚由同一个事务管理器撤销，模块库无残留")
    void modulePackageRollbackRevertsModuleWrite() {
        assertThatThrownBy(() -> moduleProbe.insertThenFail("module-rollback"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(rows("information")).isZero();
    }

    @Test
    @DisplayName("模块包内的事务读写同一条连接，写后即可读到")
    void modulePackageReadsOwnWrites() {
        assertThat(moduleProbe.insertThenCount("module-read")).isEqualTo(1);
    }

    @Test
    @DisplayName("没有事务的写入也按 mapper 包名落模块库")
    void writeWithoutTransactionRoutesByMapperPackage() {
        moduleProbe.insertWithoutTransaction("no-tx");
        assertThat(rows("information")).isEqualTo(1);
        assertThat(rows("primary")).isZero();
    }

    @Test
    @DisplayName("事务内调用远端模块（HTTP）不影响本模块数据源归属")
    void remoteHttpCallInsideTransactionKeepsModuleDatasource() {
        moduleProbe.insertAfterRemoteCall(() -> assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                .isTrue(), "http-then-insert");
        assertThat(rows("information")).isEqualTo(1);
        assertThat(rows("primary")).isZero();
    }

    @Test
    @DisplayName("方法级 @PersistenceDataSource 可以把模块包里的 mapper 指到主库，且只写主库")
    void annotationRoutesModuleMapperToPrimary() {
        moduleProbe.insertIntoPrimary("annotation");
        assertThat(rows("primary")).isEqualTo(1);
        assertThat(rows("information")).isZero();
    }

    @Test
    @DisplayName("库由 mapper 归属决定：没有模块声明的服务用模块 mapper 也写模块库")
    void mapperOwnershipDecidesTheDatabase() {
        plainProbe.insert("plain");
        assertThat(rows("information")).isEqualTo(1);
        assertThat(rows("primary")).isZero();
    }

    @Test
    @DisplayName("线程池里的任务同样按 mapper 包名落模块库")
    void moduleScopePropagatesThroughDecoratedThreadPool() throws Exception {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(1);
        executor.setTaskDecorator(new MangoContextTaskDecorator());
        executor.initialize();
        try {
            moduleProbe.insertInPool(executor, "pool").get(10, TimeUnit.SECONDS);
        } finally {
            executor.shutdown();
        }
        assertThat(rows("information")).isEqualTo(1);
        assertThat(rows("primary")).isZero();
    }

    private int rows(String dataSourceName) {
        Integer count = new JdbcTemplate(registry.get(dataSourceName))
                .queryForObject("select count(*) from information_form", Integer.class);
        return count == null ? 0 : count;
    }

    // @TestConfiguration 不会被同包其它集成测试的 ComponentScan 捡走。
    @TestConfiguration
    @EnableAspectJAutoProxy
    @EnableTransactionManagement
    @MapperScan(basePackageClasses = InformationFormMapper.class)
    static class TestConfig {

        /** 用测试包模拟模块声明：core 包归属 information 库，information.plain 包不声明。 */
        @Bean
        PersistenceModuleDataSourceDefaults persistenceModuleDataSourceDefaults() {
            return new PersistenceModuleDataSourceDefaults(Map.of(),
                    Map.of("io.mango.information.core", "information"));
        }

        @Bean
        ModuleTransactionalProbe moduleTransactionalProbe(InformationFormMapper formMapper) {
            return new ModuleTransactionalProbe(formMapper);
        }

        @Bean
        PlainTransactionalProbe plainTransactionalProbe(InformationFormMapper formMapper) {
            return new PlainTransactionalProbe(formMapper);
        }
    }
}
