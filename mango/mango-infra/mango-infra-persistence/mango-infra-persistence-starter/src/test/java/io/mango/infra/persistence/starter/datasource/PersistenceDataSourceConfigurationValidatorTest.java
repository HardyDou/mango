package io.mango.infra.persistence.starter.datasource;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import javax.sql.DataSource;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThat;

class PersistenceDataSourceConfigurationValidatorTest {

    private final MockEnvironment environment = new MockEnvironment();

    @Test
    void reportsModuleDatasourceThatIsNotDeclared() {
        PersistenceDataSourceProperties properties = new PersistenceDataSourceProperties();
        properties.getDatasources().put("order", datasource(false));
        properties.getModules().put("order", module("orders"));

        PersistenceDataSourceConfigurationValidator validator =
                validator(properties, new PersistenceModuleDataSourceDefaults(Map.of()));
        assertThat(validator.undefinedReferences())
                .containsExactly("mango.persistence.modules.order.datasource -> orders");
        assertThatCode(validator::afterSingletonsInstantiated).doesNotThrowAnyException();
    }

    @Test
    void reportsModulePropertiesDatasourceThatIsNotDeclared() {
        PersistenceDataSourceProperties properties = new PersistenceDataSourceProperties();
        properties.getDatasources().put("order", datasource(false));

        assertThat(validator(properties, new PersistenceModuleDataSourceDefaults(Map.of("order", "job")))
                .undefinedReferences())
                .containsExactly("module.properties[order].persistence-datasource -> job");
    }

    @Test
    void acceptsDeclaredReferences() {
        PersistenceDataSourceProperties properties = new PersistenceDataSourceProperties();
        properties.getDatasources().put("order", datasource(false));
        properties.getModules().put("order", module("order"));

        assertThatCode(() -> validator(properties, new PersistenceModuleDataSourceDefaults(Map.of("order", "order")))
                .afterSingletonsInstantiated())
                .doesNotThrowAnyException();
    }

    @Test
    void acceptsApplicationWithoutExtraDatasources() {
        assertThatCode(() -> validator(new PersistenceDataSourceProperties(),
                new PersistenceModuleDataSourceDefaults(Map.of("mango-job", "job"))).afterSingletonsInstantiated())
                .doesNotThrowAnyException();
    }

    private PersistenceDataSourceConfigurationValidator validator(PersistenceDataSourceProperties properties,
            PersistenceModuleDataSourceDefaults moduleDefaults) {
        Map<String, DataSource> dataSources = new LinkedHashMap<>();
        dataSources.put("primary", new org.springframework.jdbc.datasource.DriverManagerDataSource(
                "jdbc:h2:mem:primary", "sa", ""));
        properties.getDatasources().keySet().forEach(name -> dataSources.put(name,
                new org.springframework.jdbc.datasource.DriverManagerDataSource("jdbc:h2:mem:" + name, "sa", "")));
        return new PersistenceDataSourceConfigurationValidator(
                new DefaultPersistenceDataSourceRegistry("primary", dataSources), properties, moduleDefaults,
                environment);
    }

    private static PersistenceDataSourceProperties.ModuleConfig module(String datasource) {
        PersistenceDataSourceProperties.ModuleConfig config = new PersistenceDataSourceProperties.ModuleConfig();
        config.setDatasource(datasource);
        return config;
    }

    private static PersistenceDataSourceProperties.DataSourceConfig datasource(boolean primary) {
        PersistenceDataSourceProperties.DataSourceConfig config = new PersistenceDataSourceProperties.DataSourceConfig();
        config.setPrimary(primary);
        config.setUrl("jdbc:h2:mem:test");
        config.setUsername("sa");
        config.setPassword("");
        return config;
    }
}
