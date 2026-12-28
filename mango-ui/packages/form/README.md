# MangoForm

基于 Element Plus `el-form` 的配置驱动表单组件。业务只提供一份 `items` 配置数组和一个响应式 `model` 对象，组件负责渲染控件、两层 24 栅格、必填与格式校验、字段联动显隐和分区标题。

## 功能清单

- 配置驱动：一份 `items` 加一个响应式 `model` 渲染整张表单。
- 控件类型：input、textarea、number、select、radio、checkbox、switch、date、datetime、daterange、slot。
- 布局：两层 24 栅格、分区标题、分区折叠。
- 校验：required 自动规则、9 个内置校验器、Element Plus 规则对象。
- 联动：`visible(model)` 条件显隐，`onChange(value, model)` 值变更回调。
- 提交区：`false`、`builtin`、`slot` 三种形态。
- 独立性：不依赖宿主 store、router、i18n 或其它 Mango 包。

## 快速开始

```bash
pnpm add @mango/form element-plus vue
```

```ts
import { MangoForm } from '@mango/form';
import '@mango/form/style.css';
```

完整示例见下方「接入方式」。

## 配置说明

- `vue` 与 `element-plus` 为 peer 依赖，不随包内联。
- 必须引入 `@mango/form/style.css`；组件不自动注入 Element Plus 基础样式。
- `@mango/form` 未登记进 `@mango/admin` 样式聚合，因此在使用 `@mango/admin/style.css` 或 `@mango/common/style.css` 的管理端项目里，仍需单独 `import '@mango/form/style.css'`，否则 `MangoForm` 的分区、控件宽度和底部操作区样式缺失。
- 构建产物：`dist/index.js`、`dist/index.d.ts`、`dist/style.css`。
- 包元数据：`FE1 / foundation / platform`，构建 external 为 vue、element-plus、icons。
- 组件契约：见 [component-contracts.json](component-contracts.json)。

## 数据与初始化

- 组件不持有表单数据，所有值按 `item.key` 直接回写业务传入的响应式 `model`。
- `model` 必须是 `reactive` 或 `ref` 解包后的对象；普通字面量不会触发更新。
- `options` 由业务传入或由字典接口获取，组件不发起请求。
- 包本身无数据库、无后端资源、无初始化脚本。

## 管理入口

- 不注册菜单、页面或路由。
- 不进入 `@mango/admin/full`、CLI starter 或默认装配。
- 通过 npm 包导入，由业务页面或其它 Mango 包按需使用。

## 相关文档

- [Mango 能力地图](../../../mango-docs/capabilities/README.md)
- [组件契约](component-contracts.json)
- [交付记录](../../../mango-docs/delivery/2026-12-07-mango-form-package.md)
- [MangoSearchPanel 配置模式](../common/components/MangoSearchPanel/README.md)

## 概览

- 适用场景：中后台的弹窗表单、抽屉表单、内嵌表单，以及需要分区标题和批量字段的表单。
- 不适用场景：动态表单设计器、需要自由布局的复杂页面；这类场景请继续使用 `ElForm` 手写或 `@mango/information` 的 form-create 运行时。
- 设计原则：
  1. `items` 永远是一维数组，分区通过 `type: 'title'` 标题项切分。
  2. 控件属性统一写在 `item.props`，组件内置默认值可被业务覆盖。
  3. 组件不持有数据，所有值按 `key` 直接回写业务传入的响应式 `model`。
  4. 样式只使用 Element Plus 主题变量，不依赖宿主或其它 Mango 包。

## 接入方式

```bash
pnpm add @mango/form element-plus vue
```

```ts
import { MangoForm } from '@mango/form';
import type { FormItem, FormItems } from '@mango/form';
import '@mango/form/style.css';
```

最小示例：

```vue
<template>
  <MangoForm ref="formRef" :model="model" :items="items" />
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue';
import { MangoForm, type FormItems } from '@mango/form';

const formRef = ref<InstanceType<typeof MangoForm>>();
const model = reactive({ name: '', phone: '' });

const items: FormItems = [
  { key: 'name', label: '姓名', type: 'input', required: true, rules: ['chineseName'] },
  { key: 'phone', label: '手机号', type: 'input', required: true, rules: ['phone'] },
];
</script>
```

## API 与扩展

### Props

| 属性                       | 类型                                                   | 默认值      | 说明                                                                          |
| -------------------------- | ------------------------------------------------------ | ----------- | ----------------------------------------------------------------------------- |
| `model`                    | `Record<string, unknown>`                              | —           | 必填。响应式数据对象，组件按 `key` 回写。                                     |
| `items`                    | `FormItem[]`                                           | —           | 必填。一维表单项配置，用标题项分区。                                          |
| `bare`                     | `boolean`                                              | `false`     | 只渲染字段、不渲染 `el-form` 外壳，供 `MangoSearchPanel` 等外部表单容器承接。 |
| `labelWidth`               | `string \| number`                                     | `'120px'`   | 标签宽度，数字自动补 `px`。                                                   |
| `labelPosition`            | `'left' \| 'right' \| 'top'`                           | `'left'`    | 标签位置。                                                                    |
| `labelSuffix`              | `string`                                               | `'：'`      | 标签后缀。                                                                    |
| `size`                     | `'large' \| 'default' \| 'small'`                      | `'default'` | 控件尺寸。                                                                    |
| `gutter`                   | `number`                                               | `20`        | 两层栅格横向间距。                                                            |
| `disabled`                 | `boolean`                                              | `false`     | 整表禁用。                                                                    |
| `hideRequiredAsterisk`     | `boolean`                                              | `false`     | 是否隐藏必填星号。                                                            |
| `scrollToError`            | `boolean`                                              | `true`      | 校验失败时滚动到第一个错误字段。                                              |
| `rules`                    | `FormRules`                                            | —           | 透传 el-form 的整体规则表。                                                   |
| `dataPage`                 | `string`                                               | —           | 透传 `data-page` 埋点属性。                                                   |
| `submitArea`               | `false \| 'builtin' \| 'slot' \| FormSubmitAreaConfig` | `'slot'`    | 底部提交区配置。                                                              |
| `collapsible`              | `boolean`                                              | `false`     | 分区标题是否可折叠。                                                          |
| `defaultCollapsedSections` | `string[]`                                             | `[]`        | 初始折叠的分区 key。                                                          |

### FormItem 字段

| 字段                        | 说明                                                                   |
| --------------------------- | ---------------------------------------------------------------------- |
| `key`                       | 必填。model 键名与校验字段名；title 项同时是分区标识和插槽名段。       |
| `label`                     | 标签文本；title 项为标题文本。                                         |
| `type`                      | 控件类型，默认 `input`；`title` 为分区标题项。                         |
| `span`                      | 24 栅格占位：字段默认 12，title 项默认 24。                            |
| `xs/sm/md/lg/xl`            | 响应式栅格，透传 el-col。                                              |
| `required`                  | 是否必填，自动生成必填规则。                                           |
| `rules`                     | 内置校验器名或 Element Plus 规则对象数组。                             |
| `options`                   | select / radio / checkbox 选项，元素为 `{ label, value, disabled? }`。 |
| `visible`                   | `(model) => boolean`，返回 `false` 隐藏该项；title 项隐藏整个分区。    |
| `onChange`                  | `(value, model) => void`，值写入 model 后回调。                        |
| `trim`                      | input/textarea 失焦自动去首尾空格，默认 `true`。                       |
| `props`                     | Element Plus 控件属性唯一写入口，优先级最高。                          |
| `isSlot` / `slotName`       | 标题插槽开关与自定义字段插槽名。                                       |
| `prefixSlot` / `suffixSlot` | 输入框前缀/后缀插槽名。                                                |

### 支持的 type

`input`、`textarea`、`number`、`select`、`radio`、`checkbox`、`switch`、`date`、`datetime`、`daterange`、`slot`、`title`。

### 提交区

```ts
// 不渲染，操作交给页面骨架
submitArea: false

// 走 actions 插槽（默认）
submitArea: 'slot'

// 内置提交/重置按钮
submitArea: {
  mode: 'builtin',
  submitText: '保存',
  resetText: '重置',
  submitLoading: submitting,
  align: 'right',
}
```

内置模式行为：

- 点击提交先 `validate()`，通过后触发 `submit(model)`；失败由 el-form 展示错误。
- 点击重置执行 `resetFields()`，再触发 `reset`；重置是回到初始值，不是清空。
- 提交按钮固定 `primary`；`submitLoading` 为 true 时禁用，防重复提交。
- 内置模式忽略 `actions` 插槽。

### 事件、插槽与方法

事件（仅 `builtin` 模式自动触发）：`submit(model)`、`reset`。

| 插槽名                            | 作用域            | 用途                                            |
| --------------------------------- | ----------------- | ----------------------------------------------- |
| `title-${key}`                    | `{ item }`        | 自定义分区标题条内容（标题项 `isSlot: true`）。 |
| `item-${key}` 或自定义 `slotName` | `{ item, model }` | 完全自定义字段渲染（`type: 'slot'`）。          |
| `label-${key}`                    | `{ item }`        | 自定义标签（`labelType: 'slot'`）。             |
| `prefixSlot` / `suffixSlot`       | `{ item, model }` | 输入框前缀/后缀。                               |
| `actions`                         | —                 | 自定义底部操作区（`slot` 模式）。               |

| 方法             | 签名                        | 说明                    |
| ---------------- | --------------------------- | ----------------------- |
| `validate`       | `() => Promise<boolean>`    | 整表校验，失败 reject。 |
| `validateField`  | `(fields) => Promise<void>` | 校验指定字段。          |
| `resetFields`    | `(fields?) => void`         | 重置为初始值并清错误。  |
| `clearValidate`  | `(fields?) => void`         | 仅清错误状态。          |
| `scrollToField`  | `(field: string) => void`   | 滚动到指定字段。        |
| `setFieldsValue` | `(patch) => void`           | 批量写值。              |

### 内置校验器

`phone`、`email`、`idCard`、`bankCard`、`chineseName`、`url`、`ip`、`port`、`creditCode`。内置校验器对空值放行，空值校验交给 `required`。

校验语义与 `@mango/common` 的 `utils/toolsValidate` 保持一致：`idCard` 校验出生日期为真实日历日期，`chineseName` 为 2-10 位中文且不含间隔号，`port` 为 1-65535 的整数，`url` 仅支持 `http`/`https`。

### 与页面骨架配合

页面级表单使用 `MangoFormPage` 时，底部操作栏归页面骨架，表单必须传 `submitArea: false`，避免双操作区。

## 问题排查

- **字段不显示**：检查 `visible(model)` 返回值，以及 title 项是否隐藏了整个分区。
- **校验不生效**：确认 `model` 是响应式对象且包含该 `key`；组件按 `key` 回写，字面量或浅拷贝会失效。
- **样式缺失**：确认已引入 `@mango/form/style.css`，并已引入 Element Plus 基础样式。
- **提交按钮出现两个**：页面骨架已经有底部操作栏时，表单应设置 `submitArea: false`。
- **重置没有清空数据**：`resetFields` 是回到初始值并清校验，需要清空时监听 `reset` 自行处理。
- **select 远程搜索**：组件不内置远程搜索，使用 `type: 'slot'` 自行实现。
