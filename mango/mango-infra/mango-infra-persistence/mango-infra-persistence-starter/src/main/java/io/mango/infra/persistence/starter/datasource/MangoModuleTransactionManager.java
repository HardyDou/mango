package io.mango.infra.persistence.starter.datasource;

import io.mango.infra.persistence.api.datasource.PersistenceDataSourceContext;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;

/**
 * 默认事务管理器：按当前线程的数据源上下文选择真正的事务管理器。
 *
 * <p>模块没有声明独立库时解析到主库的事务管理器，行为与单库部署完全一致；声明了独立库时，
 * 模块包内的 {@code @Transactional} 走该库自己的事务管理器，因此库内提交/回滚是原子的。
 *
 * <p>跨库不提供分布式事务：内层事务独立提交，外层回滚不会撤销它。默认只打一条带 traceId 的 WARN；
 * {@code mango.persistence.cross-database.fail-fast=true} 时改为在内层事务开启前抛出
 * {@link CrossDatabaseTransactionRejectedException}，外层事务完整回滚、内层不落库。
 */
public class MangoModuleTransactionManager implements PlatformTransactionManager, BeanFactoryAware {

    private static final Logger LOGGER = LoggerFactory.getLogger(MangoModuleTransactionManager.class);

    static final String PRIMARY_TRANSACTION_MANAGER_NAME = "transactionManager";

    static final String TRANSACTION_MANAGER_SUFFIX = "TransactionManager";

    private final PersistenceDataSourceRegistry registry;

    private final boolean crossDatabaseFailFast;

    private BeanFactory beanFactory;

    private final ThreadLocal<Deque<Entry>> entries = ThreadLocal.withInitial(ArrayDeque::new);

    public MangoModuleTransactionManager(PersistenceDataSourceRegistry registry) {
        this(registry, false);
    }

    public MangoModuleTransactionManager(PersistenceDataSourceRegistry registry, boolean crossDatabaseFailFast) {
        this.registry = registry;
        this.crossDatabaseFailFast = crossDatabaseFailFast;
    }

    @Override
    public void setBeanFactory(BeanFactory beanFactory) throws BeansException {
        this.beanFactory = beanFactory;
    }

    @Override
    public TransactionStatus getTransaction(TransactionDefinition definition) {
        PlatformTransactionManager delegate = resolve();
        Entry outer = entries.get().peek();
        if (outer != null && !outer.manager().equals(delegate)) {
            rejectOrWarnCrossDatabaseTransaction(outer.manager(), delegate);
        }
        TransactionStatus status = delegate.getTransaction(definition);
        entries.get().push(new Entry(delegate, status));
        return status;
    }

    private void rejectOrWarnCrossDatabaseTransaction(PlatformTransactionManager outer,
            PlatformTransactionManager inner) {
        String context = "traceId=" + MDC.get("traceId") + ", requestId=" + MDC.get("requestId")
                + ", userId=" + MDC.get("userId") + ", thread=" + Thread.currentThread().getName();
        String topology = "outer=" + outer + ", inner=" + inner;
        if (crossDatabaseFailFast) {
            throw new CrossDatabaseTransactionRejectedException(CrossDatabaseTransactionRejectedException.CODE
                    + ": cross-database transaction is not supported with "
                    + "mango.persistence.cross-database.fail-fast=true; " + topology + "; " + context);
        }
        LOGGER.warn("Independent transaction started inside an active one: {}; the inner transaction commits "
                + "separately and the outer rollback will not undo it; {}", topology, context);
    }

    @Override
    public void commit(TransactionStatus status) {
        PlatformTransactionManager delegate = take(status);
        entries.get().poll();
        try {
            delegate.commit(status);
        } finally {
            if (entries.get().isEmpty()) {
                entries.remove();
            }
        }
    }

    @Override
    public void rollback(TransactionStatus status) {
        PlatformTransactionManager delegate = take(status);
        entries.get().poll();
        try {
            delegate.rollback(status);
        } finally {
            if (entries.get().isEmpty()) {
                entries.remove();
            }
        }
    }

    private PlatformTransactionManager take(TransactionStatus status) {
        for (Entry entry : entries.get()) {
            if (entry.status().equals(status)) {
                return entry.manager();
            }
        }
        throw new IllegalStateException("Unknown Mango transaction status: " + status);
    }

    private PlatformTransactionManager resolve() {
        Optional<String> dataSourceName = PersistenceDataSourceContext.current().filter(registry::contains);
        String name = dataSourceName.orElse(registry.primaryName());
        String beanName = name.equals(registry.primaryName())
                ? PRIMARY_TRANSACTION_MANAGER_NAME
                : name + TRANSACTION_MANAGER_SUFFIX;
        return beanFactory.getBean(beanName, PlatformTransactionManager.class);
    }

    record Entry(PlatformTransactionManager manager, TransactionStatus status) {
    }
}
