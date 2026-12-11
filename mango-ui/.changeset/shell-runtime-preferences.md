---
'@mango/app-runtime': patch
'@mango/admin-shell': patch
---

壳清单支持 `theme`/`layout`：同一个壳产物可按部署换主色与布局开关，壳在启动时写入 theme/layout store 并向已挂载微应用广播 `theme-change`。
