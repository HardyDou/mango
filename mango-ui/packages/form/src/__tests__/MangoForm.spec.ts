import { describe, it, expect, beforeEach } from 'vitest';
import { config, mount, flushPromises } from '@vue/test-utils';
import { nextTick, reactive } from 'vue';
import MangoForm from '../components/MangoForm/index.vue';
import MangoFormField from '../components/MangoFormField/index.vue';
import type { FormItems } from '../types';

// 测试中校验结果可切换, 用于覆盖提交成功和失败分支
let validateResult: 'pass' | 'fail' = 'pass';

const passthroughStub = { template: '<div><slot /></div>' };

const elFormStub = {
  name: 'ElForm',
  template: '<form><slot /></form>',
  methods: {
    validate: () => (validateResult === 'pass' ? Promise.resolve(true) : Promise.reject(new Error('validate failed'))),
    resetFields: () => undefined,
    clearValidate: () => undefined,
    scrollToField: () => undefined,
    validateField: () => Promise.resolve(),
  },
};

const elInputStub = {
  name: 'ElInput',
  props: ['modelValue'],
  emits: ['update:modelValue', 'blur'],
  template:
    '<input :value="modelValue" @input="$emit(\'update:modelValue\', $event.target.value)" @blur="$emit(\'blur\')" />',
};

config.global.stubs = {
  ElForm: elFormStub,
  ElFormItem: {
    name: 'ElFormItem',
    props: ['label', 'prop', 'labelWidth', 'dataField'],
    template: '<label :data-field="dataField"><span>{{ label }}</span><slot /></label>',
  },
  ElInput: elInputStub,
  ElInputNumber: passthroughStub,
  ElSelect: passthroughStub,
  ElOption: passthroughStub,
  ElRadio: passthroughStub,
  ElRadioGroup: passthroughStub,
  ElCheckbox: passthroughStub,
  ElCheckboxGroup: passthroughStub,
  ElSwitch: passthroughStub,
  ElDatePicker: passthroughStub,
  ElRow: passthroughStub,
  ElCol: passthroughStub,
  ElCollapseTransition: passthroughStub,
  ElIcon: passthroughStub,
  ElButton: { name: 'ElButton', emits: ['click'], template: '<button @click="$emit(\'click\')"><slot /></button>' },
};

function mountForm(items: FormItems, model: Record<string, unknown>, props: Record<string, unknown> = {}) {
  return mount(MangoForm, {
    props: { items, model, ...props },
  });
}

describe('MangoForm', () => {
  beforeEach(() => {
    validateResult = 'pass';
  });

  it('渲染字段标签和控件容器', () => {
    const wrapper = mountForm([{ key: 'name', label: '姓名', type: 'input' }], reactive({ name: '' }));

    expect(wrapper.text()).toContain('姓名');
    expect(wrapper.find('[data-field="name"]').exists()).toBe(true);
  });

  it('visible 返回 false 时隐藏字段, 条件满足后重新渲染', async () => {
    const model = reactive({ type: 'B', idCard: '' });
    const items: FormItems = [
      { key: 'type', label: '类型', type: 'input' },
      { key: 'idCard', label: '身份证号', type: 'input', visible: (value) => value.type === 'A' },
    ];
    const wrapper = mountForm(items, model);

    expect(wrapper.find('[data-field="idCard"]').exists()).toBe(false);

    model.type = 'A';
    await nextTick();

    expect(wrapper.find('[data-field="idCard"]').exists()).toBe(true);
  });

  it('控件值变化时回写 model 并触发 onChange', async () => {
    const model = reactive({ name: '' });
    const changed: unknown[] = [];
    const items: FormItems = [{ key: 'name', label: '姓名', type: 'input', onChange: (value) => changed.push(value) }];
    const wrapper = mountForm(items, model);

    await wrapper.findComponent({ name: 'ElInput' }).vm.$emit('update:modelValue', '张三');

    expect(model.name).toBe('张三');
    expect(changed).toEqual(['张三']);
  });

  it('submitArea 为 false 时不渲染提交区', () => {
    const wrapper = mountForm([{ key: 'name', label: '姓名', type: 'input' }], reactive({ name: '' }), {
      submitArea: false,
    });

    expect(wrapper.find('.mango-form__actions').exists()).toBe(false);
  });

  it('slot 模式下渲染 actions 插槽且不渲染内置按钮', () => {
    const wrapper = mount(MangoForm, {
      props: { items: [{ key: 'name', label: '姓名', type: 'input' }], model: reactive({ name: '' }) },
      slots: { actions: '<button class="business-save">保存</button>' },
    });

    expect(wrapper.find('.mango-form__actions').exists()).toBe(true);
    expect(wrapper.find('.business-save').exists()).toBe(true);
    expect(wrapper.findAll('button')).toHaveLength(1);
  });

  it('builtin 模式渲染内置按钮, 校验通过后触发 submit', async () => {
    const model = reactive({ name: '' });
    const wrapper = mountForm([{ key: 'name', label: '姓名', type: 'input' }], model, {
      submitArea: { mode: 'builtin', submitText: '保存' },
    });

    const buttons = wrapper.findAll('button');
    expect(buttons).toHaveLength(2);
    expect(buttons[1].text()).toBe('保存');

    await buttons[1].trigger('click');
    await flushPromises();

    expect(wrapper.emitted('submit')).toBeTruthy();
    expect(wrapper.emitted('submit')?.[0]).toEqual([model]);
  });

  it('builtin 模式校验失败时不触发 submit', async () => {
    validateResult = 'fail';
    const wrapper = mountForm([{ key: 'name', label: '姓名', type: 'input' }], reactive({ name: '' }), {
      submitArea: { mode: 'builtin' },
    });

    await wrapper.findAll('button')[1].trigger('click');
    await flushPromises();

    expect(wrapper.emitted('submit')).toBeUndefined();
  });

  it('builtin 模式重置后触发 reset', async () => {
    const wrapper = mountForm([{ key: 'name', label: '姓名', type: 'input' }], reactive({ name: '' }), {
      submitArea: { mode: 'builtin' },
    });

    await wrapper.findAll('button')[0].trigger('click');

    expect(wrapper.emitted('reset')).toBeTruthy();
  });

  it('setFieldsValue 批量写值', () => {
    const model = reactive({ name: '', phone: '' });
    const wrapper = mountForm([{ key: 'name', label: '姓名', type: 'input' }], model);

    wrapper.vm.setFieldsValue({ name: '李四', phone: '13800138000' });

    expect(model.name).toBe('李四');
    expect(model.phone).toBe('13800138000');
  });

  it('MangoFormField 失焦时 trim 字符串值', async () => {
    const model = reactive({ name: ' 张三 ' });
    const wrapper = mount(MangoFormField, {
      props: {
        item: {
          key: 'name',
          type: 'input',
          trim: true,
          span: 12,
          rules: [],
          controlProps: {},
          controlClass: ['mango-form__control'],
        },
        model,
      },
    });

    await wrapper.findComponent({ name: 'ElInput' }).vm.$emit('blur');

    expect(model.name).toBe('张三');
  });
});
