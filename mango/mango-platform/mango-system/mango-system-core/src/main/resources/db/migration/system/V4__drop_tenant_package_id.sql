-- 删除租户套餐绑定列：套餐能力已下线，租户管理员菜单统一共享平台模板。
ALTER TABLE `sys_tenant`
    DROP COLUMN `package_id`;
