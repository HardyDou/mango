package io.mango.infra.bootstrap.starter;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

class BootstrapControlStoreTest {

    @Test
    void returnsNullWhenControlDatabaseIsNotConfigured() {
        BootstrapProperties properties = new BootstrapProperties();

        assertNull(BootstrapControlStore.resolve(properties));
    }

    @Test
    void buildsDataSourceFromConfiguredControlDatabase() {
        BootstrapProperties properties = new BootstrapProperties();
        properties.getControl().setUrl("jdbc:mysql://127.0.0.1:3306/mango_dev_mango_001");
        properties.getControl().setUsername("mango_dev");
        properties.getControl().setPassword("secret");
        properties.getControl().setDriverClassName(org.springframework.jdbc.datasource.DriverManagerDataSource.class.getName());

        DataSource dataSource = BootstrapControlStore.resolve(properties);

        DriverManagerDataSource driverManagerDataSource = assertInstanceOf(DriverManagerDataSource.class, dataSource);
        assertEquals("jdbc:mysql://127.0.0.1:3306/mango_dev_mango_001", driverManagerDataSource.getUrl());
        assertEquals("mango_dev", driverManagerDataSource.getUsername());
    }

    @Test
    void ignoresBlankControlUrl() {
        BootstrapProperties properties = new BootstrapProperties();
        properties.getControl().setUrl("   ");

        assertNull(BootstrapControlStore.resolve(properties));
    }
}
