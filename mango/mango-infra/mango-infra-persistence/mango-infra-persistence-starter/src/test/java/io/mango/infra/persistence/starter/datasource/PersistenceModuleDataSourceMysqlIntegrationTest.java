package io.mango.infra.persistence.starter.datasource;

import io.mango.infra.persistence.starter.datasource.job.ClassAnnotatedJobService;
import io.mango.infra.persistence.starter.datasource.job.JobMarkerMapper;
import io.mango.infra.persistence.starter.datasource.job.JobMarkerMapper;
import io.mango.infra.persistence.starter.datasource.job.JobMarkerService;
import io.mango.infra.persistence.starter.datasource.job.JobOverrideService;
import io.mango.infra.persistence.starter.datasource.job.JobScenarioService;
import io.mango.infra.persistence.starter.datasource.notice.NoticeMarkerMapper;
import io.mango.infra.persistence.starter.datasource.notice.NoticeMarkerService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 真实 MySQL 上的多库语义回归。
 *
 * <p>用一个 server、三个真实库（primary/job/notice），覆盖所有可能的用法场景：
 * 模块 mapper 归属、类/方法级注解覆盖、未知库名回退、事务内读写其它库、跨库独立提交、
 * REQUIRES_NEW 跨库、同主键两库隔离、线程池任务归属、库内回滚只影响自己。
 *
 * <p>默认不执行（需要真实库）：`mvn test -Dmango.it.mysql=true -Dmango.it.mysql.password=***
 * [-Dmango.it.mysql.host=127.0.0.1 -Dmango.it.mysql.port=3306 -Dmango.it.mysql.username=mango_dev]`。
 */
@EnabledIfSystemProperty(named = "mango.it.mysql", matches = "true",
        disabledReason = "需要真实 MySQL：加 -Dmango.it.mysql=true 与 -Dmango.it.mysql.password=...")
@SpringBootTest(
        classes = PersistenceModuleDataSourceMysqlIntegrationTest.MysqlTestApplication.class,
        properties = {
                "spring.main.allow-bean-definition-overriding=true",
                "mango.persistence.flyway.enabled=false",
                "mango.persistence.mybatis-plus.tenant.enabled=false",
                "mango.persistence.schema-validation.enabled=false"
        })
class PersistenceModuleDataSourceMysqlIntegrationTest {

    private static final String PRIMARY_DB = "mango_dev_ds_it_primary";

    private static final String JOB_DB = "mango_dev_ds_it_job";

    private static final String NOTICE_DB = "mango_dev_ds_it_notice";

    @Autowired
    private MarkerMapper primaryMapper;

    @Autowired
    private JobMarkerService jobMarkerService;

    @Autowired
    private JobMarkerMapper jobMarkerMapper;

    @Autowired
    private ClassAnnotatedJobService classAnnotatedJobService;

    @Autowired
    private JobScenarioService jobScenarioService;

    @Autowired
    private JobOverrideService jobOverrideService;

    @Autowired
    private NoticeMarkerService noticeMarkerService;

    @Autowired
    private PersistenceDataSourceRegistry registry;

    private JdbcTemplate primaryJdbc;

    private JdbcTemplate jobJdbc;

    private JdbcTemplate noticeJdbc;

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        bootstrapDatabases();
        String host = System.getProperty("mango.it.mysql.host", "127.0.0.1");
        String port = System.getProperty("mango.it.mysql.port", "3306");
        String username = System.getProperty("mango.it.mysql.username", "mango_dev");
        String password = System.getProperty("mango.it.mysql.password", "");
        registry.add("mango.persistence.datasources.primary.primary", () -> "true");
        addDatasource(registry, "primary", host, port, PRIMARY_DB, username, password);
        addDatasource(registry, "job", host, port, JOB_DB, username, password);
        addDatasource(registry, "notice", host, port, NOTICE_DB, username, password);
    }

    private static void addDatasource(DynamicPropertyRegistry registry, String name, String host, String port,
            String database, String username, String password) {
        String url = "jdbc:mysql://" + host + ":" + port + "/" + database
                + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=utf8";
        registry.add("mango.persistence.datasources." + name + ".url", () -> url);
        registry.add("mango.persistence.datasources." + name + ".driver-class-name",
                () -> "com.mysql.cj.jdbc.Driver");
        registry.add("mango.persistence.datasources." + name + ".username", () -> username);
        registry.add("mango.persistence.datasources." + name + ".password", () -> password);
    }

    /** 用同一个连接先建库建表，保证测试可重复执行。 */
    private static void bootstrapDatabases() {
        String host = System.getProperty("mango.it.mysql.host", "127.0.0.1");
        String port = System.getProperty("mango.it.mysql.port", "3306");
        String username = System.getProperty("mango.it.mysql.username", "mango_dev");
        String password = System.getProperty("mango.it.mysql.password", "");
        String serverUrl = "jdbc:mysql://" + host + ":" + port
                + "/?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
        try (Connection connection = DriverManager.getConnection(serverUrl, username, password);
                Statement statement = connection.createStatement()) {
            for (String database : List.of(PRIMARY_DB, JOB_DB, NOTICE_DB)) {
                statement.execute("CREATE DATABASE IF NOT EXISTS `" + database
                        + "` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci");
                statement.execute("CREATE TABLE IF NOT EXISTS `" + database + "`.mds_marker ("
                        + "id BIGINT NOT NULL PRIMARY KEY, name VARCHAR(64)) ENGINE=InnoDB");
            }
        } catch (Exception e) {
            throw new IllegalStateException("真实 MySQL 连接失败，检查 -Dmango.it.mysql.* 参数", e);
        }
    }

    @BeforeEach
    void setUp() {
        primaryJdbc = new JdbcTemplate(registry.get("primary"));
        jobJdbc = new JdbcTemplate(registry.get("job"));
        noticeJdbc = new JdbcTemplate(registry.get("notice"));
        primaryJdbc.update("DELETE FROM mds_marker");
        jobJdbc.update("DELETE FROM mds_marker");
        noticeJdbc.update("DELETE FROM mds_marker");
    }

    @Test
    @DisplayName("S1 模块 mapper 无事务写入落模块库")
    void moduleMapperWithoutTransactionWritesToModuleDatabase() {
        jobMarkerMapper.insert(new MarkerEntity(1L, "job-no-tx"));

        assertThat(names(jobJdbc)).containsExactly("job-no-tx");
        assertThat(names(primaryJdbc)).isEmpty();
    }

    @Test
    @DisplayName("S2 默认库 mapper 始终留主库")
    void defaultMapperStaysOnPrimaryDatabase() {
        primaryMapper.insert(new MarkerEntity(1L, "primary"));

        assertThat(names(primaryJdbc)).containsExactly("primary");
        assertThat(names(jobJdbc)).isEmpty();
    }

    @Test
    @DisplayName("S3 方法级注解优先于包映射")
    void methodAnnotationWinsOverPackage() {
        jobOverrideService.save(1L, "annotation-method");

        assertThat(names(primaryJdbc)).containsExactly("annotation-method");
        assertThat(names(jobJdbc)).isEmpty();
    }

    @Test
    @DisplayName("S4 类级注解把整个服务指到主库")
    void classLevelAnnotationRoutesToPrimary() {
        classAnnotatedJobService.saveToPrimary(1L, "class-level");

        assertThat(names(primaryJdbc)).containsExactly("class-level");
        assertThat(names(jobJdbc)).isEmpty();
    }

    @Test
    @DisplayName("S5 方法级注解覆盖类级注解")
    void methodAnnotationOverridesClassAnnotation() {
        classAnnotatedJobService.saveBackToJob(1L, "method-over-class");

        assertThat(names(jobJdbc)).containsExactly("method-over-class");
        assertThat(names(primaryJdbc)).isEmpty();
    }

    @Test
    @DisplayName("S6 未知库名回退到模块包映射")
    void unknownDatasourceFallsBackToPackage() {
        classAnnotatedJobService.saveWithUnknownDatasource(1L, "unknown");

        assertThat(names(jobJdbc)).containsExactly("unknown");
        assertThat(names(primaryJdbc)).isEmpty();
    }

    @Test
    @DisplayName("S7 模块事务提交后落模块库")
    void moduleTransactionCommits() {
        jobMarkerService.save(1L, "committed");

        assertThat(names(jobJdbc)).containsExactly("committed");
    }

    @Test
    @DisplayName("S8 模块事务回滚只撤销模块库，主库不受影响")
    void moduleRollbackOnlyAffectsModuleDatabase() {
        assertThatThrownBy(() -> jobScenarioService.saveJobAndPrimaryThenFail(1L, "job-rolled-back", "primary-committed"))
                .isInstanceOf(IllegalStateException.class);

        assertThat(names(jobJdbc)).isEmpty();
        assertThat(names(primaryJdbc)).containsExactly("primary-committed");
    }

    @Test
    @DisplayName("S9 模块事务里读主库：各走各的连接，不串库")
    void moduleTransactionReadsPrimary() {
        primaryMapper.insert(new MarkerEntity(9L, "primary-seed"));
        primaryMapper.insert(new MarkerEntity(10L, "primary-seed-2"));

        int primaryRows = jobScenarioService.saveJobThenReadPrimary(1L, "job-reads-primary");

        assertThat(primaryRows).isEqualTo(2);
        assertThat(names(jobJdbc)).containsExactly("job-reads-primary");
        assertThat(names(primaryJdbc)).containsExactly("primary-seed", "primary-seed-2");
    }

    @Test
    @DisplayName("S10 模块事务里写另一个模块库：内层独立提交，外层回滚不撤销")
    void crossDatabaseWriteCommitsIndependently() {
        assertThatThrownBy(() -> jobScenarioService.saveJobAndNoticeThenFail(1L, "job-rolled-back"))
                .isInstanceOf(IllegalStateException.class);

        assertThat(names(jobJdbc)).isEmpty();
        assertThat(names(noticeJdbc)).containsExactly("notice-committed");
    }

    @Test
    @DisplayName("S11 REQUIRES_NEW 跨库：内层提交不被外层回滚撤销")
    void requiresNewCrossDatabaseSurvivesOuterRollback() {
        assertThatThrownBy(() -> jobScenarioService.saveJobThenNoticeInNewTransactionThenFail(1L, "job-rolled-back"))
                .isInstanceOf(IllegalStateException.class);

        assertThat(names(jobJdbc)).isEmpty();
        assertThat(names(noticeJdbc)).containsExactly("notice-requires-new");
    }

    @Test
    @DisplayName("S12 同一个主键在两个库互不冲突")
    void samePrimaryKeyIsIsolatedPerDatabase() {
        jobMarkerService.save(1L, "job-same-id");
        noticeMarkerService.save(1L, "notice-same-id");

        assertThat(names(jobJdbc)).containsExactly("job-same-id");
        assertThat(names(noticeJdbc)).containsExactly("notice-same-id");
    }

    @Test
    @DisplayName("S13 线程池任务同样按 mapper 包名落模块库")
    void threadPoolTaskRoutesByMapperPackage() throws Exception {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(1);
        executor.initialize();
        try {
            executor.submit(() -> jobMarkerService.save(1L, "pool")).get(10, TimeUnit.SECONDS);
        } finally {
            executor.shutdown();
        }

        assertThat(names(jobJdbc)).containsExactly("pool");
        assertThat(names(primaryJdbc)).isEmpty();
    }

    private static List<String> names(JdbcTemplate jdbc) {
        return jdbc.queryForList("SELECT name FROM mds_marker ORDER BY id", String.class);
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration(exclude = DataSourceAutoConfiguration.class)
    @MapperScan(basePackages = "io.mango.infra.persistence.starter.datasource")
    static class MysqlTestApplication {

        @Bean
        PersistenceModuleDataSourceDefaults persistenceModuleDataSourceDefaults() {
            return new PersistenceModuleDataSourceDefaults(
                    Map.of("mango-job", "job", "mango-notice", "notice"),
                    Map.of("io.mango.infra.persistence.starter.datasource.job", "job",
                            "io.mango.infra.persistence.starter.datasource.notice", "notice"));
        }

        @Bean
        InitializingBean schemaInitializer(PersistenceDataSourceRegistry registry) {
            return () -> {
                for (String name : registry.names()) {
                    new JdbcTemplate(registry.get(name))
                            .execute("CREATE TABLE IF NOT EXISTS mds_marker ("
                                    + "id BIGINT NOT NULL PRIMARY KEY, name VARCHAR(64)) ENGINE=InnoDB");
                }
            };
        }

        @Bean
        JobMarkerService jobMarkerService(JobMarkerMapper mapper) {
            return new JobMarkerService(mapper);
        }

        @Bean
        ClassAnnotatedJobService classAnnotatedJobService(JobMarkerMapper mapper) {
            return new ClassAnnotatedJobService(mapper);
        }

        @Bean
        JobScenarioService jobScenarioService(JobMarkerMapper jobMapper, MarkerMapper primaryMapper,
                NoticeMarkerService noticeMarkerService) {
            return new JobScenarioService(jobMapper, primaryMapper, noticeMarkerService);
        }

        @Bean
        NoticeMarkerService noticeMarkerService(NoticeMarkerMapper mapper) {
            return new NoticeMarkerService(mapper);
        }

        @Bean
        JobOverrideService jobOverrideService(JobMarkerMapper mapper) {
            return new JobOverrideService(mapper);
        }
    }
}
