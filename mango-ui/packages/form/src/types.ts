import type { FormItemRule, FormRules } from 'element-plus';

// 表单控件类型; title 为分区标题项, slot 为完全自定义渲染
export type FormItemType =
  | 'title'
  | 'input'
  | 'textarea'
  | 'number'
  | 'select'
  | 'radio'
  | 'checkbox'
  | 'switch'
  | 'date'
  | 'datetime'
  | 'daterange'
  | 'slot';

// 选项结构, 字段与平台字典归一化结果保持一致
export interface FormOption {
  label: string;
  value: string | number | boolean;
  disabled?: boolean;
}

// 内置校验器名
export type BuiltinValidatorName =
  'phone' | 'email' | 'idCard' | 'bankCard' | 'chineseName' | 'url' | 'ip' | 'port' | 'creditCode';

// 单项规则: 内置校验器名或 ElementPlus 规则对象
export type FormRuleInput = BuiltinValidatorName | FormItemRule;

// 24 栅格合法取值
export type GridSpan =
  1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 | 10 | 11 | 12 | 13 | 14 | 15 | 16 | 17 | 18 | 19 | 20 | 21 | 22 | 23 | 24;

export interface FormItem {
  // ===== 框架字段: 组件自有语义, 不透传给 ElementPlus 控件 =====
  key: string;
  label?: string;
  type?: FormItemType;
  // 24 栅格占位: 字段项默认 12(半行), title 项表示分组宽度默认 24(整行)
  span?: GridSpan;
  labelWidth?: string | number;
  labelType?: 'text' | 'slot';
  required?: boolean;
  rules?: FormRuleInput[];
  options?: FormOption[];
  // 仅 title 项生效: 标题内容是否走 title-${key} 插槽, 默认 false
  isSlot?: boolean;
  // type:'slot' 时的插槽名, 默认 item-${key}
  slotName?: string;
  prefixSlot?: string;
  suffixSlot?: string;
  // 字段联动: 返回 false 时隐藏该表单项; title 项隐藏时整个分区隐藏
  visible?: (model: Record<string, unknown>) => boolean;
  // 值变更回调: 值写入 model 后调用, 第一个参数为新值, 第二个参数为当前 model 引用
  // 适用于选择后联动其他字段、调接口等场景; 不要在回调里给当前字段赋值(会死循环)
  onChange?: (value: unknown, model: Record<string, unknown>) => void;
  // 框架行为: input/textarea 失焦自动 trim, 默认 true, 其他类型不 trim
  trim?: boolean;
  // 响应式栅格, 透传 el-col; title 项上作用于分组层, 字段项上作用于组内层
  xs?: number;
  sm?: number;
  md?: number;
  lg?: number;
  xl?: number;

  // ===== ElementPlus 控件属性唯一写入口: 追加或覆盖组件内置默认 =====
  props?: Record<string, unknown>;
}

// items 永远是一维扁平数组, 分区由 title 项切分
export type FormItems = FormItem[];

// 提交区模式: builtin 内置提交/重置按钮, slot 走 actions 插槽
export type FormSubmitMode = 'builtin' | 'slot';

// 提交区对齐方式
export type FormSubmitAlign = 'left' | 'center' | 'right';

// 提交区配置: false 不渲染; 字符串为模式简写; 对象为完整配置
export interface FormSubmitAreaConfig {
  // 默认 'slot'
  mode?: FormSubmitMode;
  // 内置模式是否显示重置按钮, 默认 true
  showReset?: boolean;
  // 默认 '提交'
  submitText?: string;
  // 默认 '重置'
  resetText?: string;
  // 内置提交按钮 loading, 用于防重复提交
  submitLoading?: boolean;
  // 操作区对齐, 默认 'right'
  align?: FormSubmitAlign;
  // 透传 el-button 属性; type/loading 由组件控制
  submitProps?: Record<string, unknown>;
  // 透传 el-button 属性
  resetProps?: Record<string, unknown>;
}

// 归一化后的提交区配置: 默认值已补齐, 组件模板直接消费
export interface ResolvedSubmitAreaConfig {
  // false 时不渲染提交区
  enabled: boolean;
  mode: FormSubmitMode;
  showReset: boolean;
  submitText: string;
  resetText: string;
  submitLoading: boolean;
  align: FormSubmitAlign;
  submitProps: Record<string, unknown>;
  resetProps: Record<string, unknown>;
}

export interface MangoFormProps {
  model: Record<string, unknown>;
  items: FormItems;
  // 只渲染字段、不渲染 el-form 外壳, 供 MangoSearchPanel 等外部表单容器承接
  bare?: boolean;
  labelWidth?: string | number;
  labelPosition?: 'left' | 'right' | 'top';
  labelSuffix?: string;
  size?: 'large' | 'default' | 'small';
  gutter?: number;
  disabled?: boolean;
  hideRequiredAsterisk?: boolean;
  scrollToError?: boolean;
  rules?: FormRules;
  dataPage?: string;
  // 底部提交区: false 不渲染 / 'builtin' 内置按钮 / 'slot' 插槽; 默认 'slot'
  submitArea?: false | FormSubmitMode | FormSubmitAreaConfig;
  // 是否开启分区标题折叠: 为 true 时所有 title 分区可点击折叠/展开
  collapsible?: boolean;
  // 初始即折叠的分区 key 列表, 仅 collapsible=true 时生效
  defaultCollapsedSections?: string[];
}

// 归一化后的字段项: 默认配置已合并, 控件属性收敛到 controlProps
export interface NormalizedFormItem extends Omit<FormItem, 'type' | 'span' | 'rules' | 'trim' | 'props'> {
  type: Exclude<FormItemType, 'title'>;
  span: number;
  trim: boolean;
  rules: FormItemRule[];
  // 最终透传给控件的属性(内置默认被业务 props 覆盖后)
  controlProps: Record<string, unknown>;
  // 控件 class: mango-form__control + 类型 class + 业务 props.class
  controlClass: string[];
}

// 归一化后的分区: 由 title 项切片产生, 扁平数组开头的散字段归入无标题首区
export interface NormalizedSection {
  key: string;
  title: string;
  isSlot: boolean;
  titleItem: FormItem | null;
  // 第一层栅格: 分组宽度, 默认 24, 无标题首区固定 24
  span: number;
  xs?: number;
  sm?: number;
  md?: number;
  lg?: number;
  xl?: number;
  items: NormalizedFormItem[];
}
