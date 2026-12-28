package io.mango.infra.persistence.starter.datasource;

import io.mango.infra.persistence.api.datasource.PersistenceDataSourceContext;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import javax.sql.DataSource;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MangoModuleTransactionManagerCrossDatabaseTest {

    private final DefaultTransactionDefinition definition = new DefaultTransactionDefinition();

    @AfterEach
    void clearContext() {
        PersistenceDataSourceContext.clear();
    }

    @Test
    void crossDatabaseTransactionCommitsIndependentlyWhenFailFastIsOff() {
        MangoModuleTransactionManager manager = manager(false);
        manager.getTransaction(definition);
        try (PersistenceDataSourceContext.Scope ignored = PersistenceDataSourceContext.use("order")) {
            assertThatCode(() -> manager.commit(manager.getTransaction(definition))).doesNotThrowAnyException();
        }
    }

    @Test
    void crossDatabaseTransactionIsRejectedWhenFailFastIsOn() {
        MangoModuleTransactionManager manager = manager(true);
        manager.getTransaction(definition);
        try (PersistenceDataSourceContext.Scope ignored = PersistenceDataSourceContext.use("order")) {
            assertThatThrownBy(() -> manager.getTransaction(definition))
                    .isInstanceOf(CrossDatabaseTransactionRejectedException.class)
                    .hasMessageContaining(CrossDatabaseTransactionRejectedException.CODE)
                    .hasMessageContaining("mango.persistence.cross-database.fail-fast=true");
        }
    }

    @Test
    void sameDatabaseTransactionIsAlwaysAllowed() {
        MangoModuleTransactionManager manager = manager(true);
        assertThatCode(() -> {
            manager.getTransaction(definition);
            manager.getTransaction(definition);
        }).doesNotThrowAnyException();
    }

    private MangoModuleTransactionManager manager(boolean failFast) {
        DataSource primary = new DriverManagerDataSource("jdbc:h2:mem:primary_tx;DB_CLOSE_DELAY=-1", "sa", "");
        DataSource order = new DriverManagerDataSource("jdbc:h2:mem:order_tx;DB_CLOSE_DELAY=-1", "sa", "");
        Map<String, DataSource> dataSources = new LinkedHashMap<>();
        dataSources.put("primary", primary);
        dataSources.put("order", order);
        PersistenceDataSourceRegistry registry = new DefaultPersistenceDataSourceRegistry("primary", dataSources);

        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory(Map.of(
                MangoModuleTransactionManager.PRIMARY_TRANSACTION_MANAGER_NAME,
                new DataSourceTransactionManager(primary),
                "order" + MangoModuleTransactionManager.TRANSACTION_MANAGER_SUFFIX,
                new DataSourceTransactionManager(order)));
        MangoModuleTransactionManager manager = new MangoModuleTransactionManager(registry, failFast);
        manager.setBeanFactory(beanFactory);
        assertThat(registry.names()).containsExactlyInAnyOrder("primary", "order");
        return manager;
    }
}
