import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import { nextTick, reactive } from 'vue';
import MangoSearchPanel from '../index.vue';

const ElFormStub = {
  name: 'ElForm',
  props: { model: [Object, Array] },
  template: '<form class="el-form"><slot /></form>',
};

const ElFormItemStub = {
  name: 'ElFormItem',
  props: {
    label: String,
    labelWidth: [String, Number],
    prop: String,
    dataField: String,
  },
  template:
    '<label class="el-form-item" :data-field="dataField"><span v-if="label" class="el-form-item__label">{{ label }}</span><span class="el-form-item__content"><slot /></span></label>',
};

const ElInputStub = {
  name: 'ElInput',
  props: ['modelValue'],
  emits: ['update:modelValue', 'blur'],
  template: '<input :value="modelValue" @input="$emit(\'update:modelValue\', $event.target.value)" />',
};

const passthroughStub = {
  template: '<span><slot /></span>',
};

const ElButtonStub = {
  name: 'ElButton',
  emits: ['click'],
  template: '<button type="button" @click="$emit(\'click\')"><slot /></button>',
};

const global = {
  stubs: {
    ElForm: ElFormStub,
    ElFormItem: ElFormItemStub,
    ElInput: ElInputStub,
    ElInputNumber: passthroughStub,
    ElSelect: passthroughStub,
    ElOption: passthroughStub,
    ElRadioGroup: passthroughStub,
    ElRadio: passthroughStub,
    ElCheckboxGroup: passthroughStub,
    ElCheckbox: passthroughStub,
    ElSwitch: passthroughStub,
    ElDatePicker: passthroughStub,
    ElRow: passthroughStub,
    ElCol: passthroughStub,
    ElCollapseTransition: passthroughStub,
    ElButton: ElButtonStub,
    ElIcon: passthroughStub,
    Search: passthroughStub,
    Refresh: passthroughStub,
    ArrowDownBold: passthroughStub,
    ArrowUpBold: passthroughStub,
  },
};

describe('MangoSearchPanel 配置驱动模式', () => {
  it('不传 items 时保持模板插槽用法', () => {
    const wrapper = mount(MangoSearchPanel, {
      props: { model: { keyword: '' } },
      slots: { default: '<el-form-item label="关键字"><input class="template-field" /></el-form-item>' },
      global,
    });

    expect(wrapper.find('.template-field').exists()).toBe(true);
    expect(wrapper.find('[data-field="keyword"]').exists()).toBe(false);
  });

  it('传入 items 时渲染配置字段并回写 model', async () => {
    const model = reactive({ keyword: '' });
    const wrapper = mount(MangoSearchPanel, {
      props: {
        model,
        items: [{ key: 'keyword', label: '关键词', type: 'input' }],
      },
      global,
    });

    expect(wrapper.text()).toContain('关键词');
    expect(wrapper.find('[data-field="keyword"]').exists()).toBe(true);
    expect(wrapper.findComponent({ name: 'ElForm' }).props('model')).toBe(model);

    await wrapper.findComponent({ name: 'ElInput' }).vm.$emit('update:modelValue', '保函');

    expect(model.keyword).toBe('保函');
  });

  it('配置模式下 default 插槽不参与渲染', () => {
    const wrapper = mount(MangoSearchPanel, {
      props: {
        model: { keyword: '' },
        items: [{ key: 'keyword', label: '关键词', type: 'input' }],
      },
      slots: { default: '<span class="template-only">模板字段</span>' },
      global,
    });

    expect(wrapper.find('.template-only').exists()).toBe(false);
    expect(wrapper.find('[data-field="keyword"]').exists()).toBe(true);
  });

  it('配置模式下字段插槽透传给内部表单', () => {
    const wrapper = mount(MangoSearchPanel, {
      props: {
        model: { keyword: '' },
        items: [{ key: 'keyword', label: '关键词', type: 'slot' }],
      },
      slots: { 'item-keyword': '<span class="custom-field">自定义字段</span>' },
      global,
    });

    expect(wrapper.find('.custom-field').exists()).toBe(true);
  });

  it('配置模式下查询和重置事件仍可用', () => {
    const wrapper = mount(MangoSearchPanel, {
      props: {
        model: { keyword: '' },
        items: [{ key: 'keyword', label: '关键词', type: 'input' }],
      },
      global,
    });

    const buttons = wrapper.findAllComponents(ElButtonStub);
    buttons[0].vm.$emit('click');
    buttons[1].vm.$emit('click');

    expect(wrapper.emitted('search')).toHaveLength(1);
    expect(wrapper.emitted('reset')).toHaveLength(1);
  });

  it('未传 model 时各实例使用独立内部对象', async () => {
    const createItems = () => [{ key: 'keyword', label: '关键词', type: 'input' as const }];
    const first = mount(MangoSearchPanel, { props: { items: createItems() }, global });
    const second = mount(MangoSearchPanel, { props: { items: createItems() }, global });

    await first.findComponent({ name: 'ElInput' }).vm.$emit('update:modelValue', '保函');
    await nextTick();

    expect(first.findComponent({ name: 'ElInput' }).props('modelValue')).toBe('保函');
    expect(second.findComponent({ name: 'ElInput' }).props('modelValue')).toBeUndefined();
  });

  it('未传 model 时外层 el-form 绑定实例内部对象', async () => {
    const wrapper = mount(MangoSearchPanel, {
      props: { items: [{ key: 'keyword', label: '关键词', type: 'input' }] },
      global,
    });

    expect(wrapper.findComponent({ name: 'ElForm' }).props('model')).toEqual({});
    await wrapper.findComponent({ name: 'ElInput' }).vm.$emit('update:modelValue', '保函');
    await nextTick();
    expect(wrapper.findComponent({ name: 'ElForm' }).props('model')).toEqual({ keyword: '保函' });
  });

  it('items 为空数组时回落 default 插槽', () => {
    const wrapper = mount(MangoSearchPanel, {
      props: { model: { keyword: '' }, items: [] },
      slots: { default: '<span class="template-only">模板字段</span>' },
      global,
    });

    expect(wrapper.find('.template-only').exists()).toBe(true);
  });
});
