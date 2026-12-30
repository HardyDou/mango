package io.mango.infra.persistence.starter;

import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatNoException;

class SchemaValidationRunnerTest {

    @Test
    void run_withStandardColumns_passes() throws Exception {
        DataSource dataSource = dataSource("standard");
        execute(dataSource, """
                CREATE TABLE demo_user (
                    id BIGINT PRIMARY KEY,
                    created_by BIGINT,
                    created_at TIMESTAMP,
                    updated_by BIGINT,
                    updated_at TIMESTAMP,
                    tenant_id VARCHAR(64),
                    org_id BIGINT
                )
                """);

        SchemaValidationRunner runner = new SchemaValidationRunner(dataSource, newProperties(false));

        assertThatNoException().isThrownBy(runner::run);
    }

    @Test
    void run_withMissingColumnsAndWarnMode_doesNotFailStartup() throws Exception {
        DataSource dataSource = dataSource("warn_mode");
        execute(dataSource, """
                CREATE TABLE demo_user (
                    id BIGINT PRIMARY KEY,
                    username VARCHAR(64)
                )
                """);

        SchemaValidationRunner runner = new SchemaValidationRunner(dataSource, newProperties(false));

        assertThatNoException().isThrownBy(runner::run);
    }

    @Test
    void run_withMissingColumnsAndFailFast_failsStartup() throws Exception {
        DataSource dataSource = dataSource("fail_fast");
        execute(dataSource, """
                CREATE TABLE demo_user (
                    id BIGINT PRIMARY KEY,
                    username VARCHAR(64)
                )
                """);

        SchemaValidationRunner runner = new SchemaValidationRunner(dataSource, newProperties(true));

        assertThatThrownBy(runner::run)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("demo_user")
                .hasMessageContaining("created_by")
                .hasMessageContaining("tenant_id")
                .hasMessageContaining("org_id");
    }

    @Test
    void run_withoutStandardId_failsStartup() throws Exception {
        DataSource dataSource = dataSource("missing_standard_id");
        execute(dataSource, """
                CREATE TABLE demo_user (
                    user_id BIGINT PRIMARY KEY,
                    created_by BIGINT,
                    created_at TIMESTAMP,
                    updated_by BIGINT,
                    updated_at TIMESTAMP,
                    tenant_id VARCHAR(64),
                    org_id BIGINT
                )
                """);

        SchemaValidationRunner runner = new SchemaValidationRunner(dataSource, newProperties(true));

        assertThatThrownBy(runner::run)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("demo_user")
                .hasMessageContaining("标准主键字段 id");
    }

    @Test
    void run_withNonBigintId_failsStartup() throws Exception {
        DataSource dataSource = dataSource("non_bigint_id");
        execute(dataSource, """
                CREATE TABLE demo_user (
                    id VARCHAR(64) PRIMARY KEY,
                    created_by BIGINT,
                    created_at TIMESTAMP,
                    updated_by BIGINT,
                    updated_at TIMESTAMP,
                    tenant_id VARCHAR(64),
                    org_id BIGINT
                )
                """);

        SchemaValidationRunner runner = new SchemaValidationRunner(dataSource, newProperties(true));

        assertThatThrownBy(runner::run)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("demo_user")
                .hasMessageContaining("id 必须为 BIGINT");
    }

    @Test
    void run_withIdNotPrimaryKey_failsStartup() throws Exception {
        DataSource dataSource = dataSource("id_not_primary_key");
        execute(dataSource, """
                CREATE TABLE demo_user (
                    id BIGINT NOT NULL,
                    code VARCHAR(64) PRIMARY KEY,
                    created_by BIGINT,
                    created_at TIMESTAMP,
                    updated_by BIGINT,
                    updated_at TIMESTAMP,
                    tenant_id VARCHAR(64),
                    org_id BIGINT
                )
                """);

        SchemaValidationRunner runner = new SchemaValidationRunner(dataSource, newProperties(true));

        assertThatThrownBy(runner::run)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("demo_user")
                .hasMessageContaining("必须以 id 作为主键");
    }

    @Test
    void run_withCompositePrimaryKeyNotStartingWithId_failsStartup() throws Exception {
        DataSource dataSource = dataSource("composite_primary_key_not_id_first");
        execute(dataSource, """
                CREATE TABLE demo_user (
                    id BIGINT NOT NULL,
                    collected_at TIMESTAMP NOT NULL,
                    created_by BIGINT,
                    created_at TIMESTAMP,
                    updated_by BIGINT,
                    updated_at TIMESTAMP,
                    tenant_id VARCHAR(64),
                    org_id BIGINT,
                    PRIMARY KEY (collected_at, id)
                )
                """);

        SchemaValidationRunner runner = new SchemaValidationRunner(dataSource, newProperties(true));

        assertThatThrownBy(runner::run)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("demo_user")
                .hasMessageContaining("必须以 id 作为主键");
    }

    @Test
    void run_withCompositePrimaryKeyStartingWithId_passes() throws Exception {
        DataSource dataSource = dataSource("composite_primary_key_id_first");
        execute(dataSource, """
                CREATE TABLE demo_user (
                    id BIGINT NOT NULL,
                    collected_at TIMESTAMP NOT NULL,
                    created_by BIGINT,
                    created_at TIMESTAMP,
                    updated_by BIGINT,
                    updated_at TIMESTAMP,
                    tenant_id VARCHAR(64),
                    org_id BIGINT,
                    PRIMARY KEY (id, collected_at)
                )
                """);

        SchemaValidationRunner runner = new SchemaValidationRunner(dataSource, newProperties(true));

        assertThatNoException().isThrownBy(runner::run);
    }

    @Test
    void run_withExcludedTablePrefix_skipsTable() throws Exception {
        DataSource dataSource = dataSource("excluded_table_prefix");
        execute(dataSource, """
                CREATE TABLE flyway_schema_history_org (
                    installed_rank INT PRIMARY KEY,
                    version VARCHAR(50)
                )
                """);

        SchemaValidationRunner runner = new SchemaValidationRunner(dataSource, newProperties(true));

        assertThatNoException().isThrownBy(runner::run);
    }

    @Test
    void run_withResourceRegistryTables_skipsSchemaValidationByDefault() throws Exception {
        DataSource dataSource = dataSource("resource_registry_tables");
        execute(dataSource, """
                CREATE TABLE resource_registry (
                    id BIGINT PRIMARY KEY,
                    resource_id VARCHAR(64),
                    resource_type VARCHAR(64),
                    biz_key VARCHAR(128)
                )
                """);
        execute(dataSource, """
                CREATE TABLE resource_sync_log (
                    id BIGINT PRIMARY KEY,
                    resource_id BIGINT
                )
                """);
        execute(dataSource, """
                CREATE TABLE resource_change_log (
                    id BIGINT PRIMARY KEY,
                    resource_id BIGINT
                )
                """);

        SchemaValidationRunner runner = new SchemaValidationRunner(dataSource, newProperties(true));

        assertThatNoException().isThrownBy(runner::run);
    }

    @Test
    void run_withAuditColumnsExemptTable_skipsColumnChecksButKeepsIdRules() throws Exception {
        DataSource dataSource = dataSource("audit_columns_exempt");
        execute(dataSource, """
                CREATE TABLE notice_send_record (
                    id BIGINT PRIMARY KEY,
                    tenant_id VARCHAR(64),
                    created_at TIMESTAMP,
                    updated_at TIMESTAMP
                )
                """);

        SchemaValidationRunner runner = new SchemaValidationRunner(dataSource, newProperties(true));

        assertThatNoException().isThrownBy(runner::run);
    }

    @Test
    void run_withAuditColumnsExemptTable_stillRejectsAutoIncrementId() throws Exception {
        DataSource dataSource = dataSource("audit_columns_exempt_auto_increment");
        execute(dataSource, """
                CREATE TABLE notice_send_record (
                    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                    tenant_id VARCHAR(64)
                )
                """);

        SchemaValidationRunner runner = new SchemaValidationRunner(dataSource, newProperties(true));

        assertThatThrownBy(runner::run)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("notice_send_record")
                .hasMessageContaining("AUTO_INCREMENT")
                .satisfies(error -> org.assertj.core.api.Assertions.assertThat(error.getMessage())
                        .doesNotContain("缺少字段 created_by"));
    }

    @Test
    void run_withFrameworkBookkeepingTables_skipsSchemaValidationByDefault() throws Exception {
        DataSource dataSource = dataSource("bookkeeping_tables");
        execute(dataSource, """
                CREATE TABLE mango_bootstrap_control (
                    environment_key VARCHAR(128) PRIMARY KEY,
                    stable_generation INT
                )
                """);
        execute(dataSource, """
                CREATE TABLE mango_runtime_instance (
                    instance_key VARCHAR(128) PRIMARY KEY,
                    started_at TIMESTAMP
                )
                """);

        SchemaValidationRunner runner = new SchemaValidationRunner(dataSource, newProperties(true));

        assertThatNoException().isThrownBy(runner::run);
    }

    @Test
    void run_withFlowableEngineTables_skipsSchemaValidationByDefault() throws Exception {
        DataSource dataSource = dataSource("flowable_engine_tables");
        execute(dataSource, """
                CREATE TABLE ACT_EVT_LOG (
                    LOG_NR_ BIGINT PRIMARY KEY,
                    TYPE_ VARCHAR(64)
                )
                """);
        execute(dataSource, """
                CREATE TABLE FLW_RU_BATCH (
                    ID_ VARCHAR(64) PRIMARY KEY,
                    TYPE_ VARCHAR(64)
                )
                """);

        SchemaValidationRunner runner = new SchemaValidationRunner(dataSource, newProperties(true));

        assertThatNoException().isThrownBy(runner::run);
    }

    @Test
    void run_withMangoWorkflowTable_stillValidatesSchema() throws Exception {
        DataSource dataSource = dataSource("mango_workflow_table");
        execute(dataSource, """
                CREATE TABLE workflow_definition (
                    definition_id BIGINT PRIMARY KEY,
                    definition_key VARCHAR(64)
                )
                """);

        SchemaValidationRunner runner = new SchemaValidationRunner(dataSource, newProperties(true));

        assertThatThrownBy(runner::run)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("workflow_definition")
                .hasMessageContaining("标准主键字段 id");
    }

    private PersistenceProperties.SchemaValidation newProperties(boolean failFast) {
        PersistenceProperties.SchemaValidation properties = new PersistenceProperties.SchemaValidation();
        properties.setFailFast(failFast);
        return properties;
    }

    private DataSource dataSource(String name) {
        org.h2.jdbcx.JdbcDataSource dataSource = new org.h2.jdbcx.JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + name + ";DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
        dataSource.setUser("sa");
        dataSource.setPassword("");
        return dataSource;
    }

    private void execute(DataSource dataSource, String sql) throws Exception {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
