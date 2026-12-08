import type { FormItemRule } from 'element-plus';
import type {
  FormItem,
  FormItemType,
  FormItems,
  FormSubmitAreaConfig,
  FormSubmitMode,
  NormalizedFormItem,
  NormalizedSection,
  ResolvedSubmitAreaConfig,
} from './types';
import { builtinValidators } from './validators';

// 控件类型默认配置: _class 为样式钩子, _props 为组件内置的 ElementPlus 属性默认值
export interface TypeDefault {
  _class?: string;
  _props?: Record<string, unknown>;
}

// 各类型内置默认, 业务 item.props 同名键可覆盖
export const typeDefaults: Partial<Record<Exclude<FormItemType, 'title'>, TypeDefault>> = {
  input: { _class: 'mango-form__control--input', _props: { clearable: true } },
  textarea: { _class: 'mango-form__control--textarea', _props: {} },
  number: { _class: 'mango-form__control--number', _props: { controlsPosition: 'right' } },
  select: { _class: 'mango-form__control--select', _props: { filterable: true, clearable: true } },
  radio: { _class: 'mango-form__control--radio', _props: {} },
  checkbox: { _class: 'mango-form__control--checkbox', _props: {} },
  switch: { _class: 'mango-form__control--switch', _props: {} },
  date: { _class: 'mango-form__control--date', _props: { valueFormat: 'YYYY-MM-DD' } },
  datetime: {
    _class: 'mango-form__control--datetime',
    _props: { valueFormat: 'YYYY-MM-DD HH:mm:ss' },
  },
  daterange: {
    _class: 'mango-form__control--daterange',
    _props: { valueFormat: 'YYYY-MM-DD', rangeSeparator: '至' },
  },
  slot: { _class: 'mango-form__control--slot', _props: {} },
};

// title 项 key 同时是插槽名段, 只允许英文开头+字母数字短横线
const TITLE_KEY_PATTERN = /^[A-Za-z][A-Za-z0-9-]*$/;
const DEFAULT_SECTION_KEY = '__default';

// 需要触发 blur 校验和"请输入"文案的类型
const INPUT_LIKE_TYPES = ['input', 'textarea', 'number'] as const;
// 默认失焦 trim 的类型(number 的值非字符串, 不参与 trim)
const TRIM_TYPES = ['input', 'textarea'] as const;

// 归一化 items: 按 title 项切片为分区, 开头的散字段归入无标题首区
export function normalizeItems(items: FormItems): NormalizedSection[] {
  const sections: NormalizedSection[] = [createDefaultSection()];

  for (const item of items) {
    if (item.type === 'title') {
      sections.push(createTitleSection(item));
    } else {
      sections[sections.length - 1].items.push(normalizeItem(item));
    }
  }

  // 丢弃空的无标题首区(数组以 title 项开头时); 有标题的空分区保留, 由组件按 visible 结果过滤
  return sections.filter((section) => section.title || section.items.length > 0);
}

function createDefaultSection(): NormalizedSection {
  return {
    key: DEFAULT_SECTION_KEY,
    title: '',
    isSlot: false,
    titleItem: null,
    span: 24,
    items: [],
  };
}

function createTitleSection(item: FormItem): NormalizedSection {
  const name = item.key.trim();
  if (!name) throw new Error('MangoForm: title 项的 key 不能为空');
  if (!TITLE_KEY_PATTERN.test(name)) {
    throw new Error(`MangoForm: title 项 key "${name}" 必须以英文字母开头, 且只能包含字母、数字和短横线`);
  }
  return {
    key: name,
    title: item.label ?? '',
    isSlot: item.isSlot ?? false,
    titleItem: item,
    span: normalizeSpan(item.span, 24),
    xs: item.xs,
    sm: item.sm,
    md: item.md,
    lg: item.lg,
    xl: item.xl,
    items: [],
  };
}

// 归一化单项: 两级合并控件属性, 补齐 placeholder, 解析最终校验规则
export function normalizeItem(item: FormItem): NormalizedFormItem {
  const type = (item.type ?? 'input') as Exclude<FormItemType, 'title'>;
  const defaults = typeDefaults[type] ?? {};

  const { controlProps, controlClass } = resolveControlProps(item, type, defaults);

  return {
    ...item,
    type,
    span: normalizeSpan(item.span, 12),
    trim: item.trim ?? (TRIM_TYPES as readonly string[]).includes(type),
    rules: resolveRules(item, type),
    controlProps,
    controlClass,
  };
}

// 控件属性两级合并: 内置 _props < 业务 props(undefined 不覆盖); class 单独抽出合并
function resolveControlProps(
  item: FormItem,
  type: Exclude<FormItemType, 'title'>,
  defaults: TypeDefault,
): { controlProps: Record<string, unknown>; controlClass: string[] } {
  const business = item.props ?? {};
  const controlProps: Record<string, unknown> = { ...(defaults._props ?? {}) };

  for (const [key, value] of Object.entries(business)) {
    if (key === 'class') continue;
    if (value !== undefined) controlProps[key] = value;
  }

  // 业务未显式给 placeholder(含空串)时, 按类型与 label 自动生成
  if (type !== 'slot' && !('placeholder' in controlProps)) {
    controlProps.placeholder = defaultPlaceholder(type, item.label);
  }

  const controlClass = ['mango-form__control'];
  if (defaults._class) controlClass.push(defaults._class);
  if (business.class !== undefined) {
    if (Array.isArray(business.class)) controlClass.push(...business.class.map(String));
    else controlClass.push(String(business.class));
  }

  return { controlProps, controlClass };
}

// 24 栅格归一化: 缺省取 fallback, 越界或非整数兜底 24
function normalizeSpan(span: number | undefined, fallback: number): number {
  if (span === undefined) return fallback;
  return Number.isInteger(span) && span >= 1 && span <= 24 ? span : 24;
}

// 标签宽度归一化: 数字补 px, undefined 表示沿用 el-form 表单级配置
export function normalizeLabelWidth(width: string | number | undefined): string | undefined {
  if (width === undefined) return undefined;
  return typeof width === 'number' ? `${width}px` : width;
}

// 提交区配置归一化: false 标记为不渲染, 字符串为模式简写, 对象补齐默认值
export function resolveSubmitArea(
  value: false | FormSubmitMode | FormSubmitAreaConfig | undefined,
): ResolvedSubmitAreaConfig {
  const config: FormSubmitAreaConfig =
    typeof value === 'string' ? { mode: value } : value === false || value === undefined ? {} : value;
  return {
    enabled: value !== false,
    mode: config.mode ?? 'slot',
    showReset: config.showReset ?? true,
    submitText: config.submitText ?? '提交',
    resetText: config.resetText ?? '重置',
    submitLoading: config.submitLoading ?? false,
    align: config.align ?? 'right',
    submitProps: config.submitProps ?? {},
    resetProps: config.resetProps ?? {},
  };
}

function defaultPlaceholder(type: FormItemType, label?: string): string {
  if (type === 'slot' || type === 'title') return '';
  const prefix = isInputLike(type) ? '请输入' : '请选择';
  return label ? `${prefix}${label}` : prefix;
}

function isInputLike(type: FormItemType): boolean {
  return (INPUT_LIKE_TYPES as readonly string[]).includes(type);
}

// 最终规则 = required 自动规则 + 内置校验器 + 自定义对象规则, 追加不覆盖
function resolveRules(item: FormItem, type: Exclude<FormItemType, 'title'>): FormItemRule[] {
  const rules: FormItemRule[] = [];
  const trigger = isInputLike(type) ? 'blur' : 'change';
  if (item.required) {
    rules.push({ required: true, message: requiredMessage(type, item.label), trigger });
  }
  for (const rule of item.rules ?? []) {
    if (typeof rule === 'string') {
      rules.push({ validator: builtinValidators[rule], trigger });
    } else {
      rules.push(rule);
    }
  }
  return rules;
}

function requiredMessage(type: FormItemType, label?: string): string {
  const prefix = isInputLike(type) ? '请输入' : '请选择';
  return label ? `${prefix}${label}` : prefix;
}
