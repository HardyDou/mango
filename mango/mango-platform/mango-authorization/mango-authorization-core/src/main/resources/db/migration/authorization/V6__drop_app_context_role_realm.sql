-- Drop the login-domain (realm) dimension from authorization tables.
-- Login contexts are unique per (app_code, actor_type); roles and subject-role
-- bindings no longer carry a realm. Every statement is guarded through
-- information_schema so the migration stays idempotent.

-- 1) authorization_app_login_context: unique key (app_code, actor_type).
SET @authorization_ddl = IF(
  EXISTS (
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'authorization_app_login_context'
      AND index_name = 'idx_authorization_app_context_realm'
  ),
  'ALTER TABLE `authorization_app_login_context` DROP INDEX `idx_authorization_app_context_realm`',
  'DO 0'
);
PREPARE authorization_stmt FROM @authorization_ddl;
EXECUTE authorization_stmt;
DEALLOCATE PREPARE authorization_stmt;

SET @authorization_ddl = IF(
  EXISTS (
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'authorization_app_login_context'
      AND index_name = 'uk_authorization_app_context'
  ),
  'ALTER TABLE `authorization_app_login_context` DROP INDEX `uk_authorization_app_context`',
  'DO 0'
);
PREPARE authorization_stmt FROM @authorization_ddl;
EXECUTE authorization_stmt;
DEALLOCATE PREPARE authorization_stmt;

SET @authorization_ddl = IF(
  EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'authorization_app_login_context'
      AND column_name = 'realm'
  ),
  'ALTER TABLE `authorization_app_login_context` DROP COLUMN `realm`',
  'DO 0'
);
PREPARE authorization_stmt FROM @authorization_ddl;
EXECUTE authorization_stmt;
DEALLOCATE PREPARE authorization_stmt;

SET @authorization_ddl = IF(
  NOT EXISTS (
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'authorization_app_login_context'
      AND index_name = 'uk_authorization_app_context'
  ),
  'ALTER TABLE `authorization_app_login_context` ADD UNIQUE KEY `uk_authorization_app_context` (`app_code`, `actor_type`)',
  'DO 0'
);
PREPARE authorization_stmt FROM @authorization_ddl;
EXECUTE authorization_stmt;
DEALLOCATE PREPARE authorization_stmt;

-- 2) authorization_role: no realm dimension, no realm index.
SET @authorization_ddl = IF(
  EXISTS (
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'authorization_role'
      AND index_name = 'idx_authorization_role_realm_actor'
  ),
  'ALTER TABLE `authorization_role` DROP INDEX `idx_authorization_role_realm_actor`',
  'DO 0'
);
PREPARE authorization_stmt FROM @authorization_ddl;
EXECUTE authorization_stmt;
DEALLOCATE PREPARE authorization_stmt;

SET @authorization_ddl = IF(
  EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'authorization_role'
      AND column_name = 'realm'
  ),
  'ALTER TABLE `authorization_role` DROP COLUMN `realm`',
  'DO 0'
);
PREPARE authorization_stmt FROM @authorization_ddl;
EXECUTE authorization_stmt;
DEALLOCATE PREPARE authorization_stmt;

-- 3) authorization_subject_role: bindings are located by actor_type only.
SET @authorization_ddl = IF(
  EXISTS (
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'authorization_subject_role'
      AND index_name = 'idx_authorization_subject_role_context'
  ),
  'ALTER TABLE `authorization_subject_role` DROP INDEX `idx_authorization_subject_role_context`',
  'DO 0'
);
PREPARE authorization_stmt FROM @authorization_ddl;
EXECUTE authorization_stmt;
DEALLOCATE PREPARE authorization_stmt;

SET @authorization_ddl = IF(
  EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'authorization_subject_role'
      AND column_name = 'realm'
  ),
  'ALTER TABLE `authorization_subject_role` DROP COLUMN `realm`',
  'DO 0'
);
PREPARE authorization_stmt FROM @authorization_ddl;
EXECUTE authorization_stmt;
DEALLOCATE PREPARE authorization_stmt;

-- 4) authorization_app: the application itself carries no login domain either.
SET @authorization_ddl = IF(
  EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'authorization_app'
      AND column_name = 'realm'
  ),
  'ALTER TABLE `authorization_app` DROP COLUMN `realm`',
  'DO 0'
);
PREPARE authorization_stmt FROM @authorization_ddl;
EXECUTE authorization_stmt;
DEALLOCATE PREPARE authorization_stmt;
