package io.mango.infra.persistence.starter.datasource;

import io.mango.infra.persistence.api.datasource.PersistenceDataSourceContext;
import io.mango.infra.persistence.api.datasource.PersistenceModuleDataSourceResolver;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PersistenceDataSourceAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PersistenceDataSourceAutoConfiguration.class,
                    MangoDataSourceInfrastructureAutoConfiguration.class));

    @Test
    void whenNoMangoDatasourceConfigured_shouldNotCreateRegistry() {
        contextRunner.run(ctx -> assertThat(ctx).doesNotHaveBean(PersistenceDataSourceRegistry.class));
    }

    @Test
    void configuredDatasources_shouldExposePrimaryDataSourceAndRegistry() {
        contextRunner
                .withPropertyValues(
                        "mango.persistence.datasources.primary.primary=true",
                        "mango.persistence.datasources.primary.url=jdbc:h2:mem:primary_registry;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
                        "mango.persistence.datasources.primary.driver-class-name=org.h2.Driver",
                        "mango.persistence.datasources.primary.username=sa",
                        "mango.persistence.datasources.primary.password=",
                        "mango.persistence.datasources.job.url=jdbc:h2:mem:job_registry;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
                        "mango.persistence.datasources.job.driver-class-name=org.h2.Driver",
                        "mango.persistence.datasources.job.username=sa",
                        "mango.persistence.datasources.job.password=",
                        "mango.persistence.modules.mango-job.datasource=job")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(PersistenceDataSourceRegistry.class);
                    assertThat(ctx).hasSingleBean(DataSource.class);
                    assertThat(ctx.getBean(DataSource.class)).isInstanceOf(MangoRoutingDataSource.class);
                    assertThat(((MangoRoutingDataSource) ctx.getBean(DataSource.class)).registry().get("primary"))
                            .isSameAs(ctx.getBean(PersistenceDataSourceRegistry.class).get("primary"));

                    PersistenceDataSourceRegistry registry = ctx.getBean(PersistenceDataSourceRegistry.class);
                    assertThat(registry.primaryName()).isEqualTo("primary");
                    assertThat(registry.names()).containsExactly("primary", "job");

                    PersistenceModuleDataSourceResolver resolver = ctx.getBean(PersistenceModuleDataSourceResolver.class);
                    assertThat(resolver.resolveDataSource("mango-job")).contains("job");
                });
    }

    @Test
    void moduleResolver_shouldUseDeploymentOverrideBeforeModuleDefault() {
        contextRunner
                .withBean(PersistenceModuleDataSourceDefaults.class, () -> new PersistenceModuleDataSourceDefaults(Map.of(
                        "mango-job", "job")))
                .withPropertyValues(
                        "mango.persistence.datasources.primary.primary=true",
                        "mango.persistence.datasources.primary.url=jdbc:h2:mem:primary_override;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
                        "mango.persistence.datasources.primary.driver-class-name=org.h2.Driver",
                        "mango.persistence.datasources.primary.username=sa",
                        "mango.persistence.datasources.primary.password=",
                        "mango.persistence.datasources.job.url=jdbc:h2:mem:job_override;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
                        "mango.persistence.datasources.job.driver-class-name=org.h2.Driver",
                        "mango.persistence.datasources.job.username=sa",
                        "mango.persistence.datasources.job.password=",
                        "mango.persistence.modules.mango-job.datasource=primary")
                .run(ctx -> {
                    PersistenceModuleDataSourceResolver resolver = ctx.getBean(PersistenceModuleDataSourceResolver.class);
                    assertThat(resolver.resolveDataSource("mango-job")).contains("primary");
                });
    }

    @Test
    void moduleResolver_shouldUseModuleDefaultWhenDatasourceExists() {
        contextRunner
                .withBean(PersistenceModuleDataSourceDefaults.class, () -> new PersistenceModuleDataSourceDefaults(Map.of(
                        "mango-job", "job")))
                .withPropertyValues(
                        "mango.persistence.datasources.primary.primary=true",
                        "mango.persistence.datasources.primary.url=jdbc:h2:mem:primary_default;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
                        "mango.persistence.datasources.primary.driver-class-name=org.h2.Driver",
                        "mango.persistence.datasources.primary.username=sa",
                        "mango.persistence.datasources.primary.password=",
                        "mango.persistence.datasources.job.url=jdbc:h2:mem:job_default;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
                        "mango.persistence.datasources.job.driver-class-name=org.h2.Driver",
                        "mango.persistence.datasources.job.username=sa",
                        "mango.persistence.datasources.job.password=")
                .run(ctx -> {
                    PersistenceModuleDataSourceResolver resolver = ctx.getBean(PersistenceModuleDataSourceResolver.class);
                    assertThat(resolver.resolveDataSource("mango-job")).contains("job");
                });
    }

    @Test
    void moduleResolver_shouldFallbackToPrimaryWhenModuleDefaultDatasourceDoesNotExist() {
        contextRunner
                .withBean(PersistenceModuleDataSourceDefaults.class, () -> new PersistenceModuleDataSourceDefaults(Map.of(
                        "mango-job", "job")))
                .withPropertyValues(
                        "mango.persistence.datasources.primary.primary=true",
                        "mango.persistence.datasources.primary.url=jdbc:h2:mem:primary_fallback;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
                        "mango.persistence.datasources.primary.driver-class-name=org.h2.Driver",
                        "mango.persistence.datasources.primary.username=sa",
                        "mango.persistence.datasources.primary.password=")
                .run(ctx -> {
                    PersistenceModuleDataSourceResolver resolver = ctx.getBean(PersistenceModuleDataSourceResolver.class);
                    assertThat(resolver.resolveDataSource("mango-job")).contains("primary");
                });
    }

    @Test
    void eachDatasourceGetsItsOwnFactoryTemplateAndTransactionManager() {
        contextRunner
                .withPropertyValues(
                        "mango.persistence.datasources.primary.primary=true",
                        "mango.persistence.datasources.primary.url=jdbc:h2:mem:primary_infra;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
                        "mango.persistence.datasources.primary.driver-class-name=org.h2.Driver",
                        "mango.persistence.datasources.primary.username=sa",
                        "mango.persistence.datasources.primary.password=",
                        "mango.persistence.datasources.job.url=jdbc:h2:mem:job_infra;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
                        "mango.persistence.datasources.job.driver-class-name=org.h2.Driver",
                        "mango.persistence.datasources.job.username=sa",
                        "mango.persistence.datasources.job.password=")
                .run(ctx -> {
                    assertThat(ctx).hasBean("jobSqlSessionFactory");
                    assertThat(ctx).hasBean("jobSqlSessionTemplate");
                    assertThat(ctx).hasBean("jobTransactionManager");
                    assertThat(ctx).hasBean("moduleTransactionManager");
                    assertThat(ctx).hasBean("persistenceDataSourceRegistry");
                    if (ctx.containsBean("sqlSessionFactory")) {
                        assertThat(ctx.getBean("jobSqlSessionFactory")).isNotSameAs(ctx.getBean("sqlSessionFactory"));
                    }

                });
    }
}
