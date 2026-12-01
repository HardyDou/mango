-- authorization_app.actor_type 自 V6 起已无任何读写方（登录维度整体迁到
-- authorization_app_login_context.actor_type），残留列只会让「应用本身能登录哪些
-- 账户类型」产生两种事实来源。这里显式删除，语句经 information_schema 守卫可重复执行。

SET @authorization_ddl = IF(
  EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'authorization_app'
      AND column_name = 'actor_type'
  ),
  'ALTER TABLE `authorization_app` DROP COLUMN `actor_type`',
  'DO 0'
);
PREPARE authorization_stmt FROM @authorization_ddl;
EXECUTE authorization_stmt;
DEALLOCATE PREPARE authorization_stmt;
