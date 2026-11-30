-- 删除前端运行单元登记与模块运行策略：运行时配置由静态 runtime-config 提供，两表无运行时消费者
DROP TABLE IF EXISTS authorization_frontend_module_runtime_strategy;
DROP TABLE IF EXISTS authorization_frontend_app_registry;
