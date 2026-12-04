package io.mango.infra.persistence.starter.datasource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 多库端到端：模块包的 mapper 落到模块库，注解优先，库内回滚只影响自己那一库。
 */
@SpringBootTest(
        classes = PersistenceMybatisPlusMultiDataSourceIntegrationTest.TestApplication.class,
        properties = {
                "spring.main.allow-bean-definition-overriding=true",
                "mango.persistence.datasources.primary.primary=true",
                "mango.persistence.datasources.primary.url=jdbc:h2:mem:mds_primary;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
                "mango.persistence.datasources.primary.driver-class-name=org.h2.Driver",
                "mango.persistence.datasources.primary.username=sa",
                "mango.persistence.datasources.primary.password=",
                "mango.persistence.datasources.job.url=jdbc:h2:mem:mds_job;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
                "mango.persistence.datasources.job.driver-class-name=org.h2.Driver",
                "mango.persistence.datasources.job.username=sa",
                "mango.persistence.datasources.job.password=",
                "mango.persistence.datasources.notice.url=jdbc:h2:mem:mds_notice;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
                "mango.persistence.datasources.notice.driver-class-name=org.h2.Driver",
                "mango.persistence.datasources.notice.username=sa",
                "mango.persistence.datasources.notice.password=",
                "mango.persistence.flyway.enabled=false",
                "mango.persistence.mybatis-plus.tenant.enabled=false",
                "mango.persistence.schema-validation.enabled=false"
        }
)
class PersistenceMybatisPlusMultiDataSourceIntegrationTest {

    @Autowired
    private MarkerMapper primaryMapper;

    @Autowired
    private io.mango.infra.persistence.starter.datasource.job.JobMarkerMapper jobMarkerMapper;

    @Autowired
    private io.mango.infra.persistence.starter.datasource.job.JobMarkerService jobMarkerService;

    @Autowired
    private io.mango.infra.persistence.starter.datasource.job.JobOverrideService jobOverrideService;

    @Autowired
    private io.mango.infra.persistence.starter.datasource.job.ClassAnnotatedJobService classAnnotatedJobService;

    @Autowired
    private io.mango.infra.persistence.starter.datasource.job.JobScenarioService jobScenarioService;

    @Autowired
    private io.mango.infra.persistence.starter.datasource.notice.NoticeMarkerService noticeMarkerService;

    @Autowired
    private PersistenceDataSourceRegistry registry;

    private JdbcTemplate primaryJdbc;

    private JdbcTemplate jobJdbc;

    private JdbcTemplate noticeJdbc;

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
    void moduleMapperWithoutTransaction_writesToModuleDatabase() {
        jobMarkerMapper.insert(new MarkerEntity(1L, "job"));

        assertThat(names(jobJdbc)).containsExactly("job");
        assertThat(names(primaryJdbc)).isEmpty();
    }

    @Test
    void defaultMapperStaysOnPrimaryDatabase() {
        primaryMapper.insert(new MarkerEntity(1L, "primary"));

        assertThat(names(primaryJdbc)).containsExactly("primary");
        assertThat(names(jobJdbc)).isEmpty();
    }

    @Test
    void annotationWinsOverModulePackageMapping() {
        jobOverrideService.save(1L, "override");

        assertThat(names(primaryJdbc)).containsExactly("override");
        assertThat(names(jobJdbc)).isEmpty();
    }

    @Test
    void rollbackOnlyAffectsTheModuleDatabase() {
        primaryMapper.insert(new MarkerEntity(2L, "primary-kept"));

        assertThatThrownBy(() -> jobMarkerService.saveThenFail(1L, "job-boom"))
                .isInstanceOf(IllegalStateException.class);

        assertThat(names(jobJdbc)).isEmpty();
        assertThat(names(primaryJdbc)).containsExactly("primary-kept");
    }

    @Test
    void transactionalWritesCommitInsideModuleDatabase() {
        jobMarkerService.save(1L, "committed");

        assertThat(names(jobJdbc)).containsExactly("committed");
        assertThat(names(primaryJdbc)).isEmpty();
    }


    @Test
    void classLevelAnnotationRoutesWholeServiceToPrimary() {
        classAnnotatedJobService.saveToPrimary(1L, "class-level");

        assertThat(names(primaryJdbc)).containsExactly("class-level");
        assertThat(names(jobJdbc)).isEmpty();
    }

    @Test
    void methodAnnotationOverridesClassAnnotation() {
        classAnnotatedJobService.saveBackToJob(1L, "method-level");

        assertThat(names(jobJdbc)).containsExactly("method-level");
        assertThat(names(primaryJdbc)).isEmpty();
    }

    @Test
    void unknownDatasourceFallsBackToModulePackage() {
        classAnnotatedJobService.saveWithUnknownDatasource(1L, "unknown");

        assertThat(names(jobJdbc)).containsExactly("unknown");
        assertThat(names(primaryJdbc)).isEmpty();
    }

    @Test
    void moduleTransactionReadsPrimaryWithoutLeakingIntoModuleDatabase() {
        primaryMapper.insert(new MarkerEntity(9L, "primary-seed"));

        int primaryRows = jobScenarioService.saveJobThenReadPrimary(1L, "job-reads-primary");

        assertThat(primaryRows).isEqualTo(1);
        assertThat(names(jobJdbc)).containsExactly("job-reads-primary");
        assertThat(names(primaryJdbc)).containsExactly("primary-seed");
    }

    @Test
    void crossDatabaseWriteCommitsIndependently() {
        assertThatThrownBy(() -> jobScenarioService.saveJobAndNoticeThenFail(1L, "job-rolled-back"))
                .isInstanceOf(IllegalStateException.class);

        assertThat(names(jobJdbc)).isEmpty();
        assertThat(names(noticeJdbc)).containsExactly("notice-committed");
        assertThat(names(primaryJdbc)).isEmpty();
    }

    @Test
    void requiresNewCrossDatabaseSurvivesOuterRollback() {
        assertThatThrownBy(() -> jobScenarioService.saveJobThenNoticeInNewTransactionThenFail(1L, "job-rolled-back"))
                .isInstanceOf(IllegalStateException.class);

        assertThat(names(jobJdbc)).isEmpty();
        assertThat(names(noticeJdbc)).containsExactly("notice-requires-new");
    }

    private static java.util.List<String> names(JdbcTemplate jdbc) {
        return jdbc.queryForList("SELECT name FROM mds_marker ORDER BY id", String.class);
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration(exclude = DataSourceAutoConfiguration.class)
    @MapperScan(basePackages = "io.mango.infra.persistence.starter.datasource")
    static class TestApplication {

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
                    JdbcTemplate jdbcTemplate = new JdbcTemplate(registry.get(name));
                    jdbcTemplate.execute("DROP TABLE IF EXISTS mds_marker");
                    jdbcTemplate.execute("""
                            CREATE TABLE mds_marker (
                                id BIGINT PRIMARY KEY,
                                name VARCHAR(64)
                            )
                            """);
                }
            };
        }

        @Bean
        io.mango.infra.persistence.starter.datasource.job.JobMarkerService jobMarkerService(
                io.mango.infra.persistence.starter.datasource.job.JobMarkerMapper mapper) {
            return new io.mango.infra.persistence.starter.datasource.job.JobMarkerService(mapper);
        }

        @Bean
        io.mango.infra.persistence.starter.datasource.notice.NoticeMarkerService noticeMarkerService(
                io.mango.infra.persistence.starter.datasource.notice.NoticeMarkerMapper mapper) {
            return new io.mango.infra.persistence.starter.datasource.notice.NoticeMarkerService(mapper);
        }

        @Bean
        io.mango.infra.persistence.starter.datasource.job.ClassAnnotatedJobService classAnnotatedJobService(
                io.mango.infra.persistence.starter.datasource.job.JobMarkerMapper mapper) {
            return new io.mango.infra.persistence.starter.datasource.job.ClassAnnotatedJobService(mapper);
        }

        @Bean
        io.mango.infra.persistence.starter.datasource.job.JobScenarioService jobScenarioService(
                io.mango.infra.persistence.starter.datasource.job.JobMarkerMapper jobMapper,
                MarkerMapper primaryMapper,
                io.mango.infra.persistence.starter.datasource.notice.NoticeMarkerService noticeMarkerService) {
            return new io.mango.infra.persistence.starter.datasource.job.JobScenarioService(
                    jobMapper, primaryMapper, noticeMarkerService);
        }

        @Bean
        io.mango.infra.persistence.starter.datasource.job.JobOverrideService jobOverrideService(
                io.mango.infra.persistence.starter.datasource.job.JobMarkerMapper mapper) {
            return new io.mango.infra.persistence.starter.datasource.job.JobOverrideService(mapper);
        }    }
}
