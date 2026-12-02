---
'@mango/auth': minor
'@mango/pmo': minor
'@mango/admin-pages': patch
'@mango/admin-shell': patch
'@mango/ai': patch
'@mango/common': patch
'@mango/http-client': patch
'@mango/link': patch
'@mango/link-page': patch
'@mango/numgen': patch
'@mango/system': patch
---

批次补登记：自 v2026.11.24-maven-1.16.1 以来已合并但未声明 Changeset 的包，随 Maven 1.16.2 批次一并发布。

- `@mango/auth`（minor）：终端应用登录准入、删除登录域、跨应用令牌与客户自助注册（#1474）。
- `@mango/pmo`（minor）：新增 `mango-wrap-up` 收尾 Skill（#1492）。
- `@mango/admin-pages`、`@mango/admin-shell`、`@mango/system`、`@mango/common`、`@mango/http-client`、`@mango/link`、`@mango/link-page`、`@mango/ai`、`@mango/numgen`（patch）：随上述能力对齐的文档与实现微调。
