package io.mango.infra.persistence.starter.datasource;

import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;

/**
 * 按数据源生成事务管理器。
 *
 * <p>事务管理器必须与数据源一一对应：Spring 把连接绑定在「事务管理器所持有的那个 DataSource 对象」上，
 * 两个模块各自一个 TM 才能在同一个线程里同时持有两条连接（各自提交、各自回滚）。
 */
public class MangoModuleTransactionManagerFactoryBean
        implements FactoryBean<DataSourceTransactionManager>, InitializingBean {

    private final String dataSourceName;

    private final PersistenceDataSourceRegistry registry;

    private DataSourceTransactionManager transactionManager;

    public MangoModuleTransactionManagerFactoryBean(String dataSourceName, PersistenceDataSourceRegistry registry) {
        this.dataSourceName = dataSourceName;
        this.registry = registry;
    }

    @Override
    public void afterPropertiesSet() {
        this.transactionManager = new DataSourceTransactionManager(registry.get(dataSourceName));
    }

    @Override
    public DataSourceTransactionManager getObject() {
        return transactionManager;
    }

    @Override
    public Class<?> getObjectType() {
        return DataSourceTransactionManager.class;
    }
}
