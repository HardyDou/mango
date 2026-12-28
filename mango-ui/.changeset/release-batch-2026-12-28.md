---
'@mango/cli': patch
'@mango/common': patch
'@mango/form': patch
'@mango/pmo': patch
'@mango/rbac': patch
'@mango/system': minor
'@mango/workflow': patch
---

- `@mango/common`: 修正 MangoSearchPanel 状态/样式与校验工具契约，补充组件契约和测试。
- `@mango/form`: 统一表单校验语义与样式行为，补充类型、校验器和回归测试。
- `@mango/rbac`: 角色数据范围页支持 includeChildren，并同步用户管理接口与页面细节。
- `@mango/system`: 新增个人出勤页面与管理端入口，用于查看每日上岗/下岗记录。
- `@mango/workflow`: 审批节点支持自动派单策略配置，补充任务分配相关接口。
- `@mango/cli`: 更新应用模板的拓扑、内部调用与 bootstrap 配置项，并校验生成配置。
- `@mango/pmo`: 同步模块路径校验工具、POM 继承测试与平台基线，纳入发布批次。
