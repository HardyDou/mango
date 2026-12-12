---
'@mango/admin-shell': patch
'@mango/app-runtime': patch
'@mango/cli': patch
---

- `@mango/admin-shell`：壳清单支持 `theme`/`layout`，同一壳产物按部署切换外观（#1581）。
- `@mango/app-runtime`：同步壳清单字段类型，微前端运行时按新字段解析。
- `@mango/cli`：迁移/资源/拓扑清单改以 classpath 为准（#1579），业务应用模板同步。
