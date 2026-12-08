<template>
  <el-form-item
    :prop="item.key"
    :label="item.label"
    :label-width="itemLabelWidth"
    :rules="item.rules.length ? item.rules : undefined"
    :data-field="item.key"
  >
    <template v-if="item.labelType === 'slot'" #label>
      <slot :name="`label-${item.key}`" :item="item" />
    </template>
    <!-- 自定义插槽 -->
    <slot v-if="item.type === 'slot'" :name="item.slotName || `item-${item.key}`" :item="item" :model="model" />
    <!-- 文本输入框 -->
    <el-input
      v-else-if="item.type === 'input' || item.type === 'textarea'"
      :class="item.controlClass"
      :type="item.type === 'textarea' ? 'textarea' : 'text'"
      :model-value="stringValue"
      v-bind="item.controlProps"
      @update:model-value="setFieldValue($event)"
      @blur="handleBlur"
    >
      <template v-if="item.prefixSlot" #prefix>
        <slot :name="item.prefixSlot" :item="item" :model="model" />
      </template>
      <template v-if="item.suffixSlot" #suffix>
        <slot :name="item.suffixSlot" :item="item" :model="model" />
      </template>
    </el-input>
    <!-- 数字输入框 -->
    <el-input-number
      v-else-if="item.type === 'number'"
      align="left"
      :class="item.controlClass"
      :model-value="numberValue"
      v-bind="item.controlProps"
      @update:model-value="setFieldValue($event)"
    />
    <!-- 下拉选择器 -->
    <el-select
      v-else-if="item.type === 'select'"
      :class="item.controlClass"
      :model-value="selectValue"
      v-bind="item.controlProps"
      @update:model-value="setFieldValue($event)"
    >
      <el-option
        v-for="opt in item.options"
        :key="String(opt.value)"
        :label="opt.label"
        :value="opt.value"
        :disabled="opt.disabled"
      />
    </el-select>
    <!-- 单选框组 -->
    <el-radio-group
      v-else-if="item.type === 'radio'"
      :class="item.controlClass"
      :model-value="selectValue"
      v-bind="item.controlProps"
      @update:model-value="setFieldValue($event)"
    >
      <el-radio v-for="opt in item.options" :key="String(opt.value)" :value="opt.value" :disabled="opt.disabled">
        {{ opt.label }}
      </el-radio>
    </el-radio-group>
    <!-- 复选框组 -->
    <el-checkbox-group
      v-else-if="item.type === 'checkbox'"
      :class="item.controlClass"
      :model-value="checkboxValue"
      v-bind="item.controlProps"
      @update:model-value="setFieldValue($event)"
    >
      <el-checkbox v-for="opt in item.options" :key="String(opt.value)" :value="opt.value" :disabled="opt.disabled">
        {{ opt.label }}
      </el-checkbox>
    </el-checkbox-group>
    <!-- 开关选择器 -->
    <el-switch
      v-else-if="item.type === 'switch'"
      :class="item.controlClass"
      :model-value="switchValue"
      v-bind="item.controlProps"
      @update:model-value="setFieldValue($event)"
    />
    <!-- 日期选择器: 日期、时间、日期范围选择器 -->
    <el-date-picker
      v-else-if="item.type === 'date' || item.type === 'datetime' || item.type === 'daterange'"
      :class="item.controlClass"
      :type="item.type"
      :model-value="item.type === 'daterange' ? rangeValue : stringValue"
      v-bind="item.controlProps"
      @update:model-value="setFieldValue($event)"
    />
  </el-form-item>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import { normalizeLabelWidth } from '../../normalize';
import type { NormalizedFormItem } from '../../types';

defineOptions({ name: 'MangoFormField' });

// 单个字段的渲染单元: 唯一一层 el-form-item, 供完整模式和 bare 模式共用
const props = defineProps<{
  item: NormalizedFormItem;
  model: Record<string, unknown>;
}>();

const itemLabelWidth = computed(() => normalizeLabelWidth(props.item.labelWidth));

const stringValue = computed(() => props.model[props.item.key] as string | undefined);
const numberValue = computed(() => props.model[props.item.key] as number | undefined);
// 开关值默认 boolean; 业务可通过 props.activeValue/inactiveValue 改为 1/0 等, 此处原样透传
const switchValue = computed(() => props.model[props.item.key] as boolean | number | string | undefined);
const rangeValue = computed(() => props.model[props.item.key] as [string, string] | undefined);
const selectValue = computed(
  () => props.model[props.item.key] as string | number | boolean | Array<string | number | boolean> | undefined,
);
const checkboxValue = computed(() => props.model[props.item.key] as Array<string | number | boolean> | undefined);

// 按 key 回写父组件传入的响应式 model(配置驱动表单的核心契约, 与 el-form :model 所有权一致)
function setFieldValue(value: unknown): void {
  // eslint-disable-next-line vue/no-mutating-props -- 有意回写父组件传入的响应式 model 对象
  props.model[props.item.key] = value;
  // 值写入后触发业务 onChange 回调, 此时 model 已更新, 回调内可读最新值
  props.item.onChange?.(value, props.model);
}

function handleBlur(): void {
  if (!props.item.trim) return;
  const value = props.model[props.item.key];
  if (typeof value !== 'string') return;
  const trimmed = value.trim();
  if (trimmed === value) return; // 无空格不触发变更
  // eslint-disable-next-line vue/no-mutating-props -- 有意回写父组件传入的响应式 model 对象
  props.model[props.item.key] = trimmed;
  // trim 修正了值, 也触发 onChange
  props.item.onChange?.(trimmed, props.model);
}
</script>
