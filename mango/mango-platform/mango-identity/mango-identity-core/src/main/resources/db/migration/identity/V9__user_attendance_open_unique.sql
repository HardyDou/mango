ALTER TABLE `identity_user_attendance`
  ADD COLUMN `open_record_flag` tinyint GENERATED ALWAYS AS (IF(`effective_to` IS NULL, 1, NULL)) STORED COMMENT '未结束记录唯一标记',
  ADD UNIQUE KEY `uk_identity_user_attendance_open` (`tenant_id`, `user_id`, `open_record_flag`);
