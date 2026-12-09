package io.mango.infra.persistence.starter.datasource;

/**
 * 跨库事务被拒绝：在一个事务里切换到了另一个库的事务管理器，而
 * {@code mango.persistence.cross-database.fail-fast=true}。
 *
 * <p>跨库不提供分布式事务，内层提交不会被外层回滚撤销，因此拒绝发生在**内层事务开启之前**：
 * 外层事务会完整回滚，内层一行都不会落库。</p>
 */
public class CrossDatabaseTransactionRejectedException extends IllegalStateException {

    public static final String CODE = "CROSS_DATABASE_TRANSACTION_REJECTED";

    public CrossDatabaseTransactionRejectedException(String message) {
        super(message);
    }

    /**
     * 业务码，便于网关与前端按码处理。
     */
    public String code() {
        return CODE;
    }
}
