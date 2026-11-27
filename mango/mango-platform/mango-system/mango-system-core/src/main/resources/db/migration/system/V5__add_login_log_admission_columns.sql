-- 登录准入审计：记录登录所用应用与拒绝原因，使「拒绝事件」可按应用与原因检索。
-- 每条语句都做存在性判断，保证在已有库上可重复执行。

SET @login_log_ddl = IF(
  EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'sys_login_log'
      AND column_name = 'app_code'
  ),
  'DO 0',
  'ALTER TABLE `sys_login_log` ADD COLUMN `app_code` varchar(64) DEFAULT NULL COMMENT ''应用编码'' AFTER `login_type`'
);
PREPARE login_log_stmt FROM @login_log_ddl;
EXECUTE login_log_stmt;
DEALLOCATE PREPARE login_log_stmt;

SET @login_log_ddl = IF(
  EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'sys_login_log'
      AND column_name = 'reject_code'
  ),
  'DO 0',
  'ALTER TABLE `sys_login_log` ADD COLUMN `reject_code` varchar(64) DEFAULT NULL COMMENT ''拒绝码'' AFTER `app_code`'
);
PREPARE login_log_stmt FROM @login_log_ddl;
EXECUTE login_log_stmt;
DEALLOCATE PREPARE login_log_stmt;

SET @login_log_ddl = IF(
  EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'sys_login_log'
      AND column_name = 'detail_msg'
  ),
  'DO 0',
  'ALTER TABLE `sys_login_log` ADD COLUMN `detail_msg` varchar(512) DEFAULT NULL COMMENT ''拒绝明细（仅审计）'' AFTER `reject_code`'
);
PREPARE login_log_stmt FROM @login_log_ddl;
EXECUTE login_log_stmt;
DEALLOCATE PREPARE login_log_stmt;

SET @login_log_ddl = IF(
  EXISTS (
    SELECT 1 FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'sys_login_log'
      AND index_name = 'idx_sys_login_log_app_reject'
  ),
  'DO 0',
  'ALTER TABLE `sys_login_log` ADD KEY `idx_sys_login_log_app_reject` (`tenant_id`, `app_code`, `reject_code`)'
);
PREPARE login_log_stmt FROM @login_log_ddl;
EXECUTE login_log_stmt;
DEALLOCATE PREPARE login_log_stmt;
