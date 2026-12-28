# @mango/workflow

> **场景 / 路径：** `注册页面或组件 -> 发起/查询 Workflow API -> 展示进度 -> 刷新业务状态`。
>
> **边界 / 源码：** 注册表不是权限控制；前端不访问 Workflow 内部服务或数据库。入口为 [`WorkflowLayout.vue`](./src/components/business-ui/WorkflowLayout.vue)。先看“3. 集成形态”和“4. 接入方式”。

## 1. 概览

`@mango/workflow` 提供管理页面、业务组件和 Workflow API，接入后端 `mango-workflow`。

| 标识                 | 内容                                                                            | 适合谁使用                               |
| -------------------- | ------------------------------------------------------------------------------- | ---------------------------------------- |
| `admin-pages`        | 流程定义、流程模板、任务列表、任务详情、发起流程、自定义申请页面。              | Mango Admin 或业务后台。                 |
| `business-component` | 运行时表单、审批进度、审批时间线、业务申请组件注册、业务审批组件注册。          | 需要在业务页面中嵌入审批能力的前端模块。 |
| `api-client`         | workflow 后端接口封装和 TypeScript 类型；业务申请日期-only 范围会补齐整日边界。 | 需要直接调用 workflow 接口的前端代码。   |

`admin-pages` 适配 Mango 管理后台，不适合作为官网、门户站点的通用页面组件。官网类项目如果只需要展示审批进度，应优先使用 `business-component` 中的轨迹组件或自行封装展示层。

## 2. 功能清单

| 能力                           | 使用方式                                                                                                                                |
| ------------------------------ | --------------------------------------------------------------------------------------------------------------------------------------- |
| 注册流程管理页面               | 调用 `registerMangoWorkflowAdminPages()`。                                                                                              |
| 管理流程定义和流程模板         | 使用注册后的页面 key 和后端 workflow 接口。                                                                                             |
| 展示待办、已办、抄送和任务详情 | 使用任务列表页、任务详情页或 `workflowApi`。                                                                                            |
| 展示待办统计                   | 使用 `workflowApi.todoSummary()` 读取待审批、待处理、待确认和已超时数量。                                                               |
| 展示我的任务统计               | 使用 `workflowApi.myTaskSummary()` 读取任务总数、待完成、进行中、已完成和已逾期数量。                                                   |
| 展示我的申请统计               | 使用 `workflowApi.businessApplyMySummary()` 读取审核中、已完成、已驳回和已撤回数量。                                                    |
| 注册首页工作流小组件           | 通过 admin registrar 暴露 `workflow.my-todo`、`workflow.my-task`、`workflow.my-process`，由首页统一按权限和菜单入口控制。               |
| 发起流程                       | 使用发起流程页、自定义申请页、`workflowApi.startProcess()` 或业务一体化入口 `workflowApi.startBusinessWorkflow()`。                     |
| 提交业务审批动作并刷新进度     | 使用 `completeTaskWithResult()`、`rejectTaskWithResult()`、`saveTaskWithResult()`、`claimTaskWithResult()`、`unclaimTaskWithResult()`。 |
| 渲染动态表单                   | 使用 `RuntimeFormRenderer`、`parseRuntimeForm()`、`createDefaultVariables()`。                                                          |
| 接入业务自定义申请页           | 使用 `registerBusinessApplyComponent()`。                                                                                               |
| 接入业务自定义审批页           | 使用 `registerBusinessApprovalComponent()`。                                                                                            |
| 展示审批进度和审批记录         | 使用 `WorkflowProgressTree`、`WorkflowApprovalTimeline`、`WorkflowNodeTimeline`、`WorkflowLayout`、`WorkflowSidebar`。                  |
| 展示办理人身份                 | 优先显示 `assigneeDisplayName`，其次 `assigneeName`；未认领候选任务显示“待领取”，无值显示 `-`。后端 ID 按字符串处理。                   |

## 3. 集成形态

`admin-pages`：

- 依赖 `@mango/admin-pages` 的页面注册机制。
- 页面 key 需要和后端菜单 `component` 或前端动态路由匹配。
- 页面数据来自后端 `mango-workflow`、`mango-identity`、`mango-domain`、`mango-file` 等接口。

`business-component`：

- 可被业务后台页面复用。
- 业务申请和业务审批组件通过 key 注册，流程定义中的 `applyPageKey`、`approvePageKey` 决定运行时加载哪个组件。
- 组件注册不是权限控制；权限仍由后端任务接口和业务接口校验。

`api-client`：

- 从 `@mango/workflow` 导出 workflow API 类型和请求函数。
- 请求基于 `@mango/common` 的 request 工具。

## 4. 接入方式

安装依赖：

```bash
pnpm add @mango/workflow
```

注册管理后台页面：

```ts
import { registerMangoWorkflowAdminPages } from '@mango/workflow/admin-pages';
import '@mango/workflow/style.css';

registerMangoWorkflowAdminPages();
```

注册业务申请页：

```ts
import { registerBusinessApplyComponent } from '@mango/workflow';
import ContractApplyView from './ContractApplyView.vue';

registerBusinessApplyComponent('contract.apply', {
  title: '合同申请',
  component: ContractApplyView,
});
```

注册业务审批页：

```ts
import { registerBusinessApprovalComponent } from '@mango/workflow';
import ContractApprovalView from './ContractApprovalView.vue';

registerBusinessApprovalComponent('contract.approve', {
  component: ContractApprovalView,
  commentMode: 'BUSINESS_FORM',
  collectVariables: (context) => ({
    approvedAmount: context.variables.approvedAmount,
  }),
  collectComment: (context) => context.variables.approvalComment,
});
```

查询业务流程进度：

```ts
import { workflowApi } from '@mango/workflow';

const progress = await workflowApi.businessApplyLatestProgress('contract', contractId);
```

嵌入业务详情审批面板：

```vue
<script setup lang="ts">
import { WorkflowLayout, WorkflowSidebar } from '@mango/workflow';
</script>

<template>
  <WorkflowLayout title="合同用印详情" @back="$router.back()">
    <ContractSealDetailForm />

    <template #sidebar>
      <WorkflowSidebar
        :summary="summary"
        :node="definitionNode"
        :current-node-key="currentNodeKey"
        :visited-node-keys="visitedNodeKeys"
        :status="status"
        :records="records"
        :business-type="businessType"
        :business-key="businessKey"
      />
    </template>
  </WorkflowLayout>
</template>
```

`WorkflowLayout` 内置顶部 header、右侧返回按钮、header/body 灰色分割线、左侧业务内容区和右侧审批区。`WorkflowSidebar` 内置流程基础信息、流程图弹窗按钮、历史申请弹窗按钮和当前审批进度展示。详细 props 和插槽见 [组件 README](./src/components/README.md)。

## 5. 快速开始

1. 后端启用 `mango-workflow-starter` 并完成菜单、权限初始化。
2. 前端安装 `@mango/workflow`，注册管理页面和自定义申请/审批组件。
3. 流程定义选择动态表单或自定义页面；对应组件使用 `RuntimeFormRenderer` 或注册表。
4. 业务列表用 `workflowApi.businessApplyLatestProgressBatch()` 获取审批状态。

## 6. 配置说明

本包没有独立环境变量。可配置内容来自页面注册、流程定义表单 JSON 和业务组件注册。

| 配置位置                                                               | 字段或参数                                                                              | 含义                                                                                                                                                                                                                                                                                                                                                                                                     |
| ---------------------------------------------------------------------- | --------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `registerMangoWorkflowAdminPages()`                                    | 无入参                                                                                  | 幂等注册 `mango-workflow` 页面 key 和动态路由。                                                                                                                                                                                                                                                                                                                                                          |
| 流程定义 `startEntryVisible`                                           | `true` / `false`                                                                        | 是否展示在审批管理发起流程入口；默认 `true`，业务内嵌流程可设为 `false`。                                                                                                                                                                                                                                                                                                                                |
| 流程定义 `formJson.mode`                                               | `DYNAMIC_FORM`                                                                          | 使用动态表单渲染。                                                                                                                                                                                                                                                                                                                                                                                       |
| 流程定义 `formJson.mode`                                               | `CUSTOM_PAGE`                                                                           | 使用业务自定义申请页或审批页。                                                                                                                                                                                                                                                                                                                                                                           |
| 流程定义 `formJson.customConfig.submitPath`                            | 路由 path                                                                               | 自定义申请页路由。                                                                                                                                                                                                                                                                                                                                                                                       |
| 流程定义 `formJson.customConfig.viewPath`                              | 路由 path                                                                               | 自定义查看页路由。                                                                                                                                                                                                                                                                                                                                                                                       |
| 流程定义 `formJson.customConfig.applyPageKey`                          | 注册 key                                                                                | 匹配 `registerBusinessApplyComponent()`。                                                                                                                                                                                                                                                                                                                                                                |
| 流程定义 `formJson.customConfig.approvePageKey`                        | 注册 key                                                                                | 匹配 `registerBusinessApprovalComponent()`。                                                                                                                                                                                                                                                                                                                                                             |
| 任务变量 `businessType` 或 `bizType`                                   | 字符串                                                                                  | 任务详情解析业务类型。                                                                                                                                                                                                                                                                                                                                                                                   |
| 任务变量 `applyId`、`workflowApplyId`、`businessApplyId`、`snapshotId` | 字符串                                                                                  | 任务详情解析业务申请记录 ID。                                                                                                                                                                                                                                                                                                                                                                            |
| 任务变量 `businessPermissions`                                         | 字段权限对象                                                                            | 字段级权限，支持 `HIDDEN`、`READONLY`、`EDITABLE`。                                                                                                                                                                                                                                                                                                                                                      |
| 待办列表查询                                                           | `todoType`                                                                              | `ASSIGNED` 查询待审批，`CLAIMABLE` 查询待处理，`ALL` 查询全部待办。                                                                                                                                                                                                                                                                                                                                      |
| 待办列表查询                                                           | `overdue`                                                                               | 为 `true` 时只查询已超时待办。                                                                                                                                                                                                                                                                                                                                                                           |
| 抄送列表查询                                                           | `unread`                                                                                | 为 `true` 时只查询未读抄送。                                                                                                                                                                                                                                                                                                                                                                             |
| 首页我的待办小组件                                                     | `workflow:task:list` + `/workflow/task/todo` + `/workflow/task/copied`                  | 权限或页面入口缺失时，首页卡片显示“缺少权限”，编辑器中不可新增。                                                                                                                                                                                                                                                                                                                                         |
| 首页我的任务小组件                                                     | `workflow:task:list` + `/workflow/task/todo` + `/workflow/task/done`                    | 权限或页面入口缺失时，首页卡片显示“缺少权限”，编辑器中不可新增。                                                                                                                                                                                                                                                                                                                                         |
| 首页我的申请小组件                                                     | `workflow:task:list` + `/workflow/task/initiated`                                       | 与后端摘要接口权限保持一致，缺失时不请求摘要接口、不允许点击跳转。                                                                                                                                                                                                                                                                                                                                       |
| 业务申请进度                                                           | `assigneeName`、`assigneeId`、`assigneeDisplayName`                                     | `assigneeName` 是原始 Flowable key；ID 和显示名由当前租户批量解析，缺失时不影响任务展示。                                                                                                                                                                                                                                                                                                                |
| 业务申请进度                                                           | `claimStatus`                                                                           | 当前任务认领状态，取值来自后端 `WorkflowTaskClaimStatus`。                                                                                                                                                                                                                                                                                                                                               |
| 业务申请进度                                                           | `candidateUsers`、`candidateGroups`                                                     | 当前任务候选用户和候选用户组，用于业务页判断待处理、可认领和按钮状态。                                                                                                                                                                                                                                                                                                                                   |
| 流程节点分配                                                           | `assignmentMode` (`CLAIM` / `AUTO`)                                                     | 缺失时按 `CLAIM`；`AUTO` 按 `autoAssignmentStrategy` 选择候选人，缺失时兼容 `ROUND_ROBIN`。                                                                                                                                                                                                                                                                                                              |
| 自动派单策略                                                           | `autoAssignmentStrategy` (`ROUND_ROBIN` / `LEAST_TASKS` / `AFFINITY` / `NODE_AFFINITY` / `TOTAL_TASKS` 或自定义策略码) | `ROUND_ROBIN` 按稳定用户 ID 轮询并推进游标；`LEAST_TASKS` 按当前租户活动任务最少者批量选择，平手按 `workloadTieBreaker`；`AFFINITY` 优先选择同一流程实例最近完成任务且仍在候选集中的用户，否则回退到 `LEAST_TASKS`；`NODE_AFFINITY` 在先配置的作用域内按“当前实例 → 同一业务键 → 同一亲和键”逐层派回同节点最近办理人，亲和命中不推进轮询游标；`TOTAL_TASKS` 按累计有效工作量选择并支持范围/口径/平手配置；业务 SPI 自定义策略码同样可填，失败或失效时回落 `ROUND_ROBIN`。                                                                                                                                |
| 自动派单工作量配置                                                     | `workloadScope` (`ALL` / `PROCESS_DEFINITION` / `NODE`)、`workloadProcessDefinitionKey`、`workloadNodeKey`、`workloadDefinition` (`COMPLETED_TASK` / `COMPLETED_PROCESS`)、`workloadTieBreaker` (`ROUND_ROBIN` / `RANDOM`) | 仅 `TOTAL_TASKS` 使用；`workloadScope` 默认 `ALL`，流程/节点范围未指定 key 时取当前流程定义/当前节点；`workloadDefinition` 默认 `COMPLETED_TASK`（完成任务记录去重），`COMPLETED_PROCESS` 按完成流程参与人去重；`workloadTieBreaker` 默认 `ROUND_ROBIN`，可配 `RANDOM`。`LEAST_TASKS` 平手复用 `workloadTieBreaker`。                                                                                                                                                                                                                                                                                   |
| 节点亲和回退                                                           | `nodeAffinityFallback` (`CLAIM` / `ROUND_ROBIN` / `RANDOM` / `LEAST_TASKS`)             | 仅 `NODE_AFFINITY` 使用；无历史办理人或历史办理人不在候选范围时，默认 `CLAIM` 待领取，也可配置轮询、随机或任务量最少。                                                                                                                                                                                                                                                                                   |
| 节点亲和复用范围                                                       | `nodeAffinityScope` (`PROCESS_INSTANCE` / `BUSINESS_KEY` / `AFFINITY_KEY`)              | 仅 `NODE_AFFINITY` 使用，缺失时按 `PROCESS_INSTANCE` 兼容；只查当前实例。`BUSINESS_KEY` 先当前实例、再同一 `businessType + businessKey` 的其他实例；`AFFINITY_KEY` 再向前查同一 `affinityKey` 的全部历史实例。跨实例查询先取最近实例、再取该实例内最近办理人，最多回溯 200 条；命中者必须仍在当前候选集。流程设计器在 `AUTO + NODE_AFFINITY` 时展示“复用范围”，稳定锚点 `workflow.node-affinity-scope`。 |

`parseWorkflowFormConfig()` 支持数组式表单 JSON，也支持包含 `mode`、`rules`、`fields`、`customConfig` 的对象结构。非法 JSON 会按空动态表单处理。

## 7. API 与扩展

页面注册入口：

| 导出                                | 来源                          | 作用                               |
| ----------------------------------- | ----------------------------- | ---------------------------------- |
| `registerMangoWorkflowAdminPages()` | `@mango/workflow/admin-pages` | 注册 workflow 管理页面和动态路由。 |

页面 key：

| 页面 key                           | 用途               |
| ---------------------------------- | ------------------ |
| `workflow/definition/index`        | 流程定义管理。     |
| `system/workflow-definition/index` | 流程定义兼容入口。 |
| `workflow/template/index`          | 流程模板管理。     |
| `workflow-template/index`          | 流程模板兼容入口。 |
| `workflow/task/todo/index`         | 待办任务。         |
| `workflow/task/initiated/index`    | 已发起任务入口。   |
| `workflow/task/done/index`         | 已办任务。         |
| `workflow/task/copied/index`       | 抄送任务。         |
| `workflow/task-list/index`         | 通用任务列表。     |
| `workflow/task/detail/index`       | 任务详情。         |
| `workflow/start-process/index`     | 发起流程。         |
| `workflow/custom-apply/index`      | 自定义申请容器页。 |

组件导出：

| 导出                            | 标识                 | 作用                 |
| ------------------------------- | -------------------- | -------------------- |
| `WorkflowDefinitionView`        | `admin-pages`        | 流程定义管理页面。   |
| `WorkflowTemplateView`          | `admin-pages`        | 流程模板管理页面。   |
| `WorkflowTaskListView`          | `admin-pages`        | 任务列表页面。       |
| `WorkflowTaskDetailView`        | `admin-pages`        | 任务详情页面。       |
| `WorkflowStartProcessView`      | `admin-pages`        | 发起流程页面。       |
| `WorkflowCustomApplyView`       | `admin-pages`        | 自定义申请容器页面。 |
| `RuntimeFormRenderer`           | `business-component` | 动态表单渲染组件。   |
| `WorkflowProgressTree`          | `business-component` | 审批进度树。         |
| `WorkflowApprovalTimeline`      | `business-component` | 审批时间线。         |
| `WorkflowNodeTimeline`          | `business-component` | 节点时间线。         |
| `WorkflowLayout`                | `business-component` | 工作流详情布局。     |
| `WorkflowSidebar`               | `business-component` | 工作流侧栏。         |
| `WorkflowInstanceSummary`       | `business-component` | 流程实例概要。       |
| `WorkflowInstanceProgress`      | `business-component` | 当前流程实例进度。   |
| `WorkflowDefinitionGraph`       | `business-component` | 流程定义图。         |
| `WorkflowDefinitionGraphDialog` | `business-component` | 流程定义图弹窗。     |
| `WorkflowInstanceHistory`       | `business-component` | 历史申请记录。       |
| `WorkflowInstanceHistoryDialog` | `business-component` | 历史申请弹窗。       |

业务扩展导出：

| 导出                                                                          | 作用                              |
| ----------------------------------------------------------------------------- | --------------------------------- |
| `registerBusinessApplyComponent()`、`registerBusinessApplyComponents()`       | 注册一个或多个业务申请组件。      |
| `resolveBusinessApplyRegistration()`                                          | 按 key 查询业务申请组件注册信息。 |
| `registerBusinessApprovalComponent()`、`registerBusinessApprovalComponents()` | 注册一个或多个业务审批组件。      |
| `resolveBusinessApprovalRegistration()`、`resolveBusinessApprovalComponent()` | 按 key 查询业务审批组件注册信息。 |
| `collectBusinessApprovalVariables()`                                          | 动作提交前采集业务审批变量。      |
| `collectBusinessApprovalComment()`                                            | 动作提交前采集审批意见。          |
| `businessTypeOf()`                                                            | 从任务变量解析业务类型。          |
| `applyIdOf()`                                                                 | 从任务变量解析申请 ID。           |
| `businessPermissionsOf()`                                                     | 从任务变量解析字段权限。          |

主要 API 封装：

| 分类       | 方法                                                                                                                                                                                                                                                                      |
| ---------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 分类和定义 | `categoriesPage()`、`categoriesList()`、`definitionDetail()`、`definitionsPage()`、`saveDefinition()`、`updateDefinition()`、`deleteDefinition()`、`deployDefinition()`、`nodeCatalog()`、`designerOptions()`                                                             |
| 模板       | `templatesPage()`、`templateDetail()`、`saveTemplate()`、`deleteTemplate()`、`createTemplateFromDefinition()`、`createDefinitionFromTemplate()`、`importTemplates()`、`pushTemplates()`                                                                                   |
| 任务       | `todoTasks()`、`todoSummary()`、`myTaskSummary()`、`initiatedTasks()`、`doneTasks()`、`copiedTasks()`、`taskDetail()`                                                                                                                                                     |
| 动作       | `completeTask()`、`completeTaskWithResult()`、`rejectTask()`、`rejectTaskWithResult()`、`saveTask()`、`saveTaskWithResult()`、`transferTask()`、`addSignTask()`、`claimTask()`、`claimTaskWithResult()`、`unclaimTask()`、`unclaimTaskWithResult()`、`readCopiedTask()`   |
| 流程实例   | `startProcess()`、`startBusinessWorkflow()`、`initiatedProcesses()`、`processHistoryByBusinessKey()`、`processDetail()`                                                                                                                                                   |
| 参与关系   | `participationAccess()`、`participationMy()`、`replaceBusinessParticipants()`                                                                                                                                                                                             |
| 业务申请   | `createBusinessApply()`、`businessAppliesPage()`、`businessApplyMySummary()`、`businessApplyDetail()`、`businessApplyHistory()`、`businessApplyLatestProgress()`、`businessApplyLatestProgressBatch()`、`businessApplyLatestByKeys()`、`businessApplyByProcessInstance()` |
| 候选项     | `designerOptions()`（定义设计器的用户、角色、岗位、组织、字典）、`users()`（发起流程兼容入口）、`tenants()`（模板推送目标机构）、`enabledDomains()`                                                                                                                       |

`taskDetail()` 和 `processDetail()` 是业务详情渲染入口，对应后端接口只要求登录，不要求 `workflow:definition:*`、`workflow:task:detail` 或 `workflow:process:detail` 资源权限。响应中的可选 `designerJson` 来自流程实例实际运行的不可变发布版本，`WorkflowProgressTree`、`WorkflowSidebar` 和流程图弹窗可直接消费；字段缺失时继续降级展示审批记录，不应调用流程定义管理 API 补取最新定义。

## 8. 数据与初始化

这个前端包不包含数据库 migration，也不初始化菜单。

| 数据                                           | 来源                                                                                                        |
| ---------------------------------------------- | ----------------------------------------------------------------------------------------------------------- |
| 流程分类、定义、版本、模板、任务、业务申请记录 | 后端 `mango-workflow`。                                                                                     |
| workflow 菜单和权限                            | 后端 migration 写入 `authorization_menu`。                                                                  |
| 流程定义设计器候选项                           | 后端 `/workflow/definitions/designer-options`；只使用 Workflow 权限，一次返回用户、角色、岗位、组织和字典。 |
| 发起流程用户候选项                             | 后端 `/identity/users/page` 兼容入口。                                                                      |
| 业务域候选项                                   | 后端 `/domain/domains/enabled-tree`。                                                                       |
| 文件上传、图片上传、附件预览                   | `@mango/file` 和后端 `mango-file`。                                                                         |

## 9. 管理入口

后端默认写入的菜单 component 是：

| 菜单     | 后端菜单 component                      | 前端页面 key                |
| -------- | --------------------------------------- | --------------------------- |
| 流程模板 | `@/views/workflow/template/index.vue`   | `workflow/template/index`   |
| 流程定义 | `@/views/workflow/definition/index.vue` | `workflow/definition/index` |

`registerMangoWorkflowAdminPages()` 还注册两个动态路由：

| 路由                     | 页面 key                      | 权限码                  |
| ------------------------ | ----------------------------- | ----------------------- |
| `/workflow/task/detail`  | `workflow/task/detail/index`  | `workflow:task:detail`  |
| `/workflow/custom-apply` | `workflow/custom-apply/index` | `workflow:custom-apply` |

常用权限码来自后端 workflow 菜单和按钮权限，例如 `workflow:definition:list`、`workflow:definition:deploy`、`workflow:template:list`、`workflow:task:list`、`workflow:task:complete`、`workflow:task:return`。

流程定义设计器加载候选项只需要 `workflow:definition:query`。页面不会直接请求 `/identity/users/page`、`/authorization/roles`、`/post/page`、`/org/tree` 或 `/system/dict/type/list`，不要通过给 Workflow 菜单追加跨域权限解决候选项 403。后端 Provider 缺失或加载失败会明确报错，前端不会回退为空数据。

待办任务相关公开 API：

| API                                       | 后端接口                                    | 说明                                                                                                                                              |
| ----------------------------------------- | ------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------- |
| `workflowApi.todoTasks(params)`           | `GET /workflow/tasks/todo`                  | 支持 `todoType` 和 `overdue` 筛选。                                                                                                               |
| `workflowApi.todoSummary()`               | `GET /workflow/tasks/todo/summary`          | 返回 `WorkflowTaskSummary`，字段为 `pendingApproval`、`pendingHandle`、`pendingConfirm`、`overdue`。                                              |
| `workflowApi.myTaskSummary()`             | `GET /workflow/tasks/my/summary`            | 返回 `WorkflowMyTaskSummary`，字段为 `total`、`pending`、`processing`、`completed`、`overdue`。                                                   |
| `workflowApi.copiedTasks(params)`         | `GET /workflow/tasks/copied`                | 支持 `unread` 筛选未读抄送。                                                                                                                      |
| `workflowApi.returnTask(data)`            | `POST /workflow/tasks/return`               | 退回到最近已完成历史节点或 `targetTaskDefinitionKey` 指定节点，并返回刷新后的当前任务快照。复杂流程建议在退回动作配置中显式指定目标节点定义 key。 |
| `workflowApi.businessApplyMySummary()`    | `GET /workflow/business-applies/my/summary` | 返回 `WorkflowBusinessApplySummary`，字段为 `inReview`、`completed`、`rejected`、`withdrawn`。                                                    |
| `workflowApi.businessAppliesPage(params)` | `POST /workflow/business-applies/page`      | 我的申请页面的业务申请数据源，支持 `statuses` 筛选申请状态。                                                                                      |
| `workflowApi.initiatedProcesses(params)`  | `GET /workflow/processes/initiated`         | 我的申请默认列表兼容直接发起的流程实例，并按流程实例 ID 与业务申请记录去重。                                                                      |

## 10. 问题排查

**菜单打开后提示页面不存在**

确认已经调用 `registerMangoWorkflowAdminPages()`，并引入 `@mango/workflow/style.css`。

**发起流程列表为空**

检查后端流程定义是否已发布，当前租户是否有可用定义，当前账号是否有流程定义或发起流程权限。声明为“仅业务内嵌”的流程不会显示在审批管理发起流程列表中，需要从业务页面按业务上下文发起。

**自定义申请页打不开**

检查流程定义 `formJson.mode` 是否为 `CUSTOM_PAGE`，`customConfig.applyPageKey` 是否和 `registerBusinessApplyComponent()` 的 key 一致。

**任务详情找不到业务审批组件**

检查 `approvePageKey`、任务变量中的 `businessType`，以及业务包是否已经执行 `registerBusinessApprovalComponent()`。

**业务列表当前节点或认领按钮状态不准**

业务页面不要直接读取 workflow 表。查询当前进度使用 `businessApplyLatestProgress()` 或 `businessApplyLatestProgressBatch()`；审批、保存、认领和取消认领后需要立即刷新时，使用带 `WithResult` 的任务动作 API，读取返回值里的 `progress.currentTask`、`claimStatus`、`candidateUsers` 和 `candidateGroups`。

**字段权限不生效**

检查任务变量 `businessPermissions` 是否按字段 key 输出 `HIDDEN`、`READONLY`、`EDITABLE`。前端字段权限只控制渲染，提交后的业务校验仍应由后端完成。

**上传或图片字段不可用**

确认前端安装并打包了 `@mango/file`，后端启用了 `mango-file`，表单字段类型为 `upload` 或 `imageUpload`。

## 11. 相关文档

- [Workflow 后端 README](../../../mango/mango-platform/mango-workflow/README.md)
- [@mango/workflow 组件 README](src/components/README.md)
- [能力说明维护规范](../../../mango-pmo/rules/08-capability-docs.md)

## 12. 变更影响记录

| 版本 / 事项                         | 影响                                                                                                                              |
| ----------------------------------- | --------------------------------------------------------------------------------------------------------------------------------- |
| 2026-08-28                          | 办理人展示优先 `assigneeDisplayName`；见[升级指南](../../../mango-docs/guides/operations/workflow-assignee-identity-upgrade.md)。 |
| Issue #732                          | 新增 `assignmentMode` 和三种自动派单策略；候选项改为单次 Provider 查询，权限由后端校验。                                          |
| Issue #890                          | `tenants()` 改用 `/workflow/templates/tenant-options`，仅打开推送弹窗时请求。                                                     |
| `@mango/workflow@1.0.27` / `1.0.37` | 对齐依赖版本；页面 key、API、组件、权限和租户语义保持不变。                                                                       |
| Issue #1529                         | `WorkflowApprovalTimeline` 不再把内部 `taskDefinitionKey` 渲染为用户可见文案；仅展示操作人、动作和意见。 |
| Issue #1636                         | 节点审批配置新增出勤过滤开关及系统参数/流程变量派单开关字段；流程撤回入口按同租户用户权限控制，未改页面 key 与租户边界。 |
