-- 删除菜单套餐：租户管理员菜单统一由平台租户 ROLE_ADMIN 作为模板授权（P2）。
DROP TABLE IF EXISTS `authorization_menu_package_item`;
DROP TABLE IF EXISTS `authorization_menu_package`;
