import { describe, expect, it } from 'vitest';
import type { FormItemRule } from 'element-plus';
import { normalizeItem, normalizeItems, normalizeLabelWidth, resolveSubmitArea } from '../normalize';
import type { FormItem } from '../types';

type Validator = NonNullable<FormItemRule['validator']>;

function runValidator(validator: Validator, value: unknown): string | undefined {
  let message: string | undefined;
  (validator as (...args: unknown[]) => void)({}, value, (error?: string | Error) => {
    message = error instanceof Error ? error.message : error;
  });
  return message;
}

describe('normalizeItems', () => {
  it('无 title 时字段归入无标题首区', () => {
    const sections = normalizeItems([{ key: 'name' }]);

    expect(sections).toHaveLength(1);
    expect(sections[0].title).toBe('');
    expect(sections[0].items).toHaveLength(1);
  });

  it('按 title 项切分分区, 并丢弃空的无标题首区', () => {
    const sections = normalizeItems([
      { key: 'base', type: 'title', label: '基础信息' },
      { key: 'name' },
      { key: 'ext', type: 'title', label: '扩展信息', span: 12 },
      { key: 'remark', type: 'textarea' },
    ]);

    expect(sections.map((section) => section.key)).toEqual(['base', 'ext']);
    expect(sections[0].items.map((item) => item.key)).toEqual(['name']);
    expect(sections[1].span).toBe(12);
  });

  it('title key 非法时抛错', () => {
    expect(() => normalizeItems([{ key: '1-bad', type: 'title' }])).toThrow('必须以英文字母开头');
  });
});

describe('normalizeItem', () => {
  it('span 缺省 12, 越界兜底 24', () => {
    expect(normalizeItem({ key: 'name' }).span).toBe(12);
    expect(normalizeItem({ key: 'name', span: 8 }).span).toBe(8);
    expect(normalizeItem({ key: 'name', span: 30 } as unknown as FormItem).span).toBe(24);
  });

  it('透传响应式栅格配置', () => {
    const item = normalizeItem({ key: 'name', xs: 24, md: 12 });

    expect(item.xs).toBe(24);
    expect(item.md).toBe(12);
  });

  it('input/textarea 默认 trim, 其他类型不 trim', () => {
    expect(normalizeItem({ key: 'name' }).trim).toBe(true);
    expect(normalizeItem({ key: 'remark', type: 'textarea' }).trim).toBe(true);
    expect(normalizeItem({ key: 'age', type: 'number' }).trim).toBe(false);
    expect(normalizeItem({ key: 'name', trim: false }).trim).toBe(false);
  });

  it('控件属性合并内置默认与业务 props, class 单独合并', () => {
    const item = normalizeItem({ key: 'status', type: 'select', props: { clearable: false, class: ['biz'] } });

    expect(item.controlProps.clearable).toBe(false);
    expect(item.controlProps.filterable).toBe(true);
    expect(item.controlClass).toEqual(['mango-form__control', 'mango-form__control--select', 'biz']);
  });

  it('未显式给 placeholder 时按 label 生成', () => {
    expect(normalizeItem({ key: 'name', label: '姓名' }).controlProps.placeholder).toBe('请输入姓名');
    expect(normalizeItem({ key: 'status', type: 'select', label: '状态' }).controlProps.placeholder).toBe('请选择状态');
    expect(normalizeItem({ key: 'name', props: { placeholder: '' } }).controlProps.placeholder).toBe('');
  });
});

describe('resolveRules', () => {
  it('required 与内置校验器按顺序追加', () => {
    const item = normalizeItem({ key: 'phone', label: '手机号', required: true, rules: ['phone'] });

    expect(item.rules).toHaveLength(2);
    expect(item.rules[0]).toMatchObject({ required: true, message: '请输入手机号', trigger: 'blur' });
    expect(typeof item.rules[1].validator).toBe('function');
    expect(runValidator(item.rules[1].validator as Validator, '123')).toBe('请输入正确的手机号');
  });

  it('自定义对象规则原样保留', () => {
    const rule: FormItemRule = { min: 3, message: '至少 3 个字符', trigger: 'change' };
    const item = normalizeItem({ key: 'name', rules: [rule] });

    expect(item.rules).toEqual([rule]);
  });

  it('非输入类字段使用 change 触发', () => {
    const item = normalizeItem({ key: 'status', type: 'select', required: true });

    expect(item.rules[0].trigger).toBe('change');
  });
});

describe('normalizeLabelWidth', () => {
  it('数字补 px, 字符串原样返回', () => {
    expect(normalizeLabelWidth(120)).toBe('120px');
    expect(normalizeLabelWidth('8em')).toBe('8em');
    expect(normalizeLabelWidth(undefined)).toBeUndefined();
  });
});

describe('resolveSubmitArea', () => {
  it('false 关闭提交区', () => {
    expect(resolveSubmitArea(false).enabled).toBe(false);
  });

  it('字符串按模式简写处理', () => {
    expect(resolveSubmitArea('builtin')).toMatchObject({ enabled: true, mode: 'builtin' });
  });

  it('对象配置补齐默认值', () => {
    expect(resolveSubmitArea({ submitText: '保存' })).toMatchObject({
      enabled: true,
      mode: 'slot',
      showReset: true,
      submitText: '保存',
      resetText: '重置',
      align: 'right',
    });
  });
});
