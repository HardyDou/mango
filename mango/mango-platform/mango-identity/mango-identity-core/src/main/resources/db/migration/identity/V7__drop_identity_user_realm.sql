-- Drop the login-domain (realm) dimension from identity_user.
-- Accounts are identified by (actor_type, username) only; the backend no longer
-- has a realm concept. Every statement is guarded through information_schema so
-- the migration stays idempotent and safe on databases already migrated.

-- The unique key contains the column being dropped, so it goes first.
SET @identity_ddl = IF(
  EXISTS (
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'identity_user'
      AND index_name = 'uk_identity_user_realm_username'
  ),
  'ALTER TABLE `identity_user` DROP INDEX `uk_identity_user_realm_username`',
  'DO 0'
);
PREPARE identity_stmt FROM @identity_ddl;
EXECUTE identity_stmt;
DEALLOCATE PREPARE identity_stmt;

SET @identity_ddl = IF(
  EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'identity_user'
      AND column_name = 'realm'
  ),
  'ALTER TABLE `identity_user` DROP COLUMN `realm`',
  'DO 0'
);
PREPARE identity_stmt FROM @identity_ddl;
EXECUTE identity_stmt;
DEALLOCATE PREPARE identity_stmt;

SET @identity_ddl = IF(
  NOT EXISTS (
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'identity_user'
      AND index_name = 'uk_identity_user_actor_username'
  ),
  'ALTER TABLE `identity_user` ADD UNIQUE KEY `uk_identity_user_actor_username` (`actor_type`, `username`)',
  'DO 0'
);
PREPARE identity_stmt FROM @identity_ddl;
EXECUTE identity_stmt;
DEALLOCATE PREPARE identity_stmt;
