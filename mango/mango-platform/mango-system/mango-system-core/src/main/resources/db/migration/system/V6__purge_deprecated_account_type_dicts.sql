-- 账户类型字典收敛为两组：INTERNAL_USER / CUSTOMER_USER。
--
-- auth_actor_type 的声明已改为 sync-mode: SYNC_ONCE（清单只保证存在、不再覆盖既有数据），
-- 因此「从清单里移除」不会自动清理历史行，需要本迁移一次性物理删除。
-- 同时清理随 realm 维度一起下线的 auth_realm 字典（代码与前端已无消费者）。
-- 所有语句都可重复执行。

DELETE FROM `sys_dict_data`
WHERE `dict_type` = 'auth_actor_type'
  AND `dict_value` IN ('TENANT_USER', 'PARTNER_USER', 'FINANCIAL_USER');

DELETE FROM `sys_dict_data` WHERE `dict_type` = 'auth_realm';
DELETE FROM `sys_dict_type` WHERE `dict_type` = 'auth_realm';
