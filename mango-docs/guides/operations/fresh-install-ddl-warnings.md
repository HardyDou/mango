# 全新安装时的 5 条 DDL 警告

**适用对象：在空库上首次启动、执行 Flyway 迁移的 Mango 平台环境。** 现象只出现在全新安装，已有库升级不会新增这些输出。

## 1. 现象

全新库执行完迁移后，MySQL 侧会输出 5 条不影响结果的 DDL 提示：

| # | 输出位置 | 提示内容 |
|---|---|---|
| 1 | `mango-notice` `V2__notice_channel_resource_route_and_secret.sql` | `notice_channel_route_tag` 已存在（`V1__init_notice.sql` 已建） |
| 2 | 同上 | `notice_channel_config_route_tag` 已存在（`V1__init_notice.sql` 已建） |
| 3 | `mango-payment` `V1__payment_platform.sql` | `payment_order` 的 `idx_payment_order_tenant_status` 与 `idx_payment_order_tenant_status_audit_time` 列集合相同 |
| 4 | 同上 | `payment_order` 的 `idx_payment_order_cashier` 与 `idx_payment_order_cashier_audit_time` 列集合相同 |
| 5 | `mango-cms` `V2__drop_cms_banner.sql` | `cms_banner` 不存在（`DROP TABLE IF EXISTS` 对不存在的表回一条 note） |

## 2. 根因

- 上述 SQL 都是已发布的历史迁移，Flyway 用 checksum 校验已执行脚本；直接修改会让已部署环境在下次启动时报 `Migration checksum mismatch`。
- 因此这些重复建表、重复索引和多余 `DROP` 只能保留，等迁移压缩窗口统一处理。

## 3. 为什么判定为无害

- 重复建表使用 `CREATE TABLE IF NOT EXISTS`，表结构以首次创建为准，第二次不会重建或清空数据。
- 重复索引只是同一组列的第二个索引，MySQL 接受建表语句；查询计划可任选其一，结果和性能没有正确性差异。
- `DROP TABLE IF EXISTS` 对不存在的表是空操作。
- Flyway 迁移全部 `Success`，`flyway_schema_history` 无失败记录，库结构与同版本正常安装一致。

判定口径：只要迁移全部成功、`flyway_schema_history` 无 `failed` 行，这 5 条输出即可忽略，不需要手工执行 SQL 或修改历史迁移。

## 4. 什么时候消失

- 迁移压缩窗口（把历史 `V*.sql` 收敛成新的冷启动基线）时，重复建表、重复索引和多余 `DROP` 会随历史脚本一起清理。
- 压缩之前的增量开发不会再新增同类噪音：[`check-migration-duplicates.mjs`](../../../mango-pmo/tools/check-migration-duplicates.mjs) 在 CI 中阻断同一模块重复建表、同一 `CREATE TABLE` 内重复索引，以及 `DROP TABLE` 从未创建过的表；历史噪音登记在 [`migration-create-table-duplicates.txt`](../../../mango-pmo/baselines/migration-create-table-duplicates.txt)。

## 5. 相关入口

- 数据库与迁移约束：[数据库规范](../../../mango-pmo/rules/backend/04-db.md)
- 空库冷启动基线：[构建期 cold baseline](./build-time-cold-baseline.md)
- CMS Banner 清理背景：[CMS Banner 能力删除升级](./cms-banner-removal-upgrade.md)
