-- 客户端接入配置：登录方式、令牌有效期（分钟，NULL 表示使用全局默认）。
SET @has_login_methods = (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'authorization_app' AND column_name = 'login_methods');
SET @sql = IF(@has_login_methods = 0,
    'ALTER TABLE authorization_app ADD COLUMN login_methods varchar(200) NULL COMMENT ''允许的登录方式，逗号分隔'' AFTER remark',
    'DO 0');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_access_token_ttl = (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'authorization_app' AND column_name = 'access_token_ttl');
SET @sql = IF(@has_access_token_ttl = 0,
    'ALTER TABLE authorization_app ADD COLUMN access_token_ttl int NULL COMMENT ''access token 有效期（分钟），NULL 使用全局默认'' AFTER login_methods',
    'DO 0');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_refresh_token_ttl = (SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'authorization_app' AND column_name = 'refresh_token_ttl');
SET @sql = IF(@has_refresh_token_ttl = 0,
    'ALTER TABLE authorization_app ADD COLUMN refresh_token_ttl int NULL COMMENT ''refresh token 有效期（分钟），NULL 使用全局默认'' AFTER access_token_ttl',
    'DO 0');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
