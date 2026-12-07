<template>
  <!-- bare 模式: 不提供 el-form 外壳, 平铺字段供外部表单容器直接承接 -->
  <template v-if="bare">
    <MangoFormField v-for="item in visibleFields" :key="item.key" :item="item" :model="model">
      <template v-for="slotName in passthroughSlotNames" :key="slotName" #[slotName]="scope">
        <slot :name="slotName" v-bind="scope ?? {}" />
      </template>
    </MangoFormField>
  </template>

  <!-- 完整模式: el-form + 两层 24 栅格分区 -->
  <el-form
    v-else
    ref="formRef"
    class="mango-form"
    :model="model"
    :rules="rules"
    :label-width="formLabelWidth"
    :label-position="labelPosition"
    :label-suffix="labelSuffix"
    :size="size"
    :disabled="disabled"
    :hide-required-asterisk="hideRequiredAsterisk"
    :scroll-to-error="scrollToError"
    :data-page="dataPage"
  >
    <!-- 第一层栅格: 分区行, 分组可一行多个 -->
    <el-row class="mango-form__sections" :gutter="gutter">
      <el-col
        v-for="section in visibleSections"
        :key="section.key"
        :span="section.span"
        :xs="section.xs"
        :sm="section.sm"
        :md="section.md"
        :lg="section.lg"
        :xl="section.xl"
      >
        <section class="mango-form__section">
          <!-- 分区标题条: 无标题首区不渲染 -->
          <div
            v-if="section.title"
            class="mango-form__section-header"
            :class="{
              'mango-form__section-header--collapsible': collapsible,
              'is-expanded': collapsible && !isCollapsed(section),
              'is-collapsed': collapsible && isCollapsed(section),
            }"
            :tabindex="collapsible ? 0 : undefined"
            :role="collapsible ? 'button' : undefined"
            :aria-expanded="collapsible ? !isCollapsed(section) : undefined"
            @click="collapsible && toggleSection(section)"
            @keydown.enter.prevent="collapsible && toggleSection(section)"
          >
            <div v-if="section.isSlot" class="mango-form__section-header-slot">
              <slot :name="`title-${section.key}`" :item="section.titleItem">
                <strong class="mango-form__section-title">{{ section.title }}</strong>
              </slot>
            </div>
            <strong v-else class="mango-form__section-title">{{ section.title }}</strong>
            <el-icon
              v-if="collapsible"
              class="mango-form__section-arrow"
              :class="{ 'is-collapsed': isCollapsed(section) }"
            >
              <ArrowRight />
            </el-icon>
          </div>

          <!-- 第二层栅格: 组内字段行, 单层 el-form-item; el-collapse-transition 提供高度过渡 -->
          <el-collapse-transition>
            <div
              v-show="!collapsible || !isCollapsed(section)"
              class="mango-form__section-body"
              :class="{ 'mango-form__section-body--bare': !section.title }"
            >
              <el-row :gutter="gutter">
                <el-col
                  v-for="item in section.items"
                  :key="item.key"
                  :span="item.span"
                  :xs="item.xs"
                  :sm="item.sm"
                  :md="item.md"
                  :lg="item.lg"
                  :xl="item.xl"
                >
                  <MangoFormField :item="item" :model="model">
                    <template v-for="slotName in passthroughSlotNames" :key="slotName" #[slotName]="scope">
                      <slot :name="slotName" v-bind="scope ?? {}" />
                    </template>
                  </MangoFormField>
                </el-col>
              </el-row>
            </div>
          </el-collapse-transition>
        </section>
      </el-col>
    </el-row>

    <!-- 提交区: false 不渲染; builtin 渲染内置按钮; slot 渲染 actions 插槽 -->
    <div
      v-if="resolvedSubmitArea.enabled && (resolvedSubmitArea.mode === 'builtin' || $slots.actions)"
      class="mango-form__actions"
      :style="{ justifyContent: submitAreaAlign }"
    >
      <template v-if="resolvedSubmitArea.mode === 'builtin'">
        <el-button
          v-if="resolvedSubmitArea.showReset"
          v-bind="resolvedSubmitArea.resetProps"
          @click="handleBuiltinReset"
        >
          {{ resolvedSubmitArea.resetText }}
        </el-button>
        <el-button
          v-bind="resolvedSubmitArea.submitProps"
          type="primary"
          :loading="resolvedSubmitArea.submitLoading"
          @click="handleBuiltinSubmit"
        >
          {{ resolvedSubmitArea.submitText }}
        </el-button>
      </template>
      <slot v-else name="actions" />
    </div>
  </el-form>
</template>

<script setup lang="ts">
import { computed, inject, ref, useSlots } from 'vue';
import { formContextKey, type FormInstance } from 'element-plus';
import { ArrowRight } from '@element-plus/icons-vue';
import MangoFormField from '../MangoFormField/index.vue';
import { normalizeItems, normalizeLabelWidth, resolveSubmitArea } from '../../normalize';
import type { MangoFormProps, NormalizedFormItem, NormalizedSection } from '../../types';

defineOptions({ name: 'MangoForm' });

// 内置提交区事件: 仅 submitArea.mode === 'builtin' 时触发
const emit = defineEmits<{
  submit: [model: Record<string, unknown>];
  reset: [];
}>();

const props = withDefaults(defineProps<MangoFormProps & { bare?: boolean }>(), {
  bare: false,
  labelWidth: '120px',
  labelPosition: 'left',
  labelSuffix: '：',
  size: 'default',
  gutter: 20,
  disabled: false,
  hideRequiredAsterisk: false,
  scrollToError: true,
  rules: undefined,
  dataPage: undefined,
  collapsible: false,
  defaultCollapsedSections: () => [],
  submitArea: 'slot',
});

const formRef = ref<FormInstance>();
// bare 模式下字段位于外部 el-form 内, 方法转发给外层 form 实例
const parentForm = inject(formContextKey, undefined);

// 完整模式: items 归一化为分区, 标题 visible=false 移除整区, 字段全隐藏的分区不渲染
const visibleSections = computed<NormalizedSection[]>(() =>
  normalizeItems(props.items)
    .map((section) => {
      if (section.titleItem?.visible && !section.titleItem.visible(props.model)) return null;
      const items = section.items.filter((item) => !item.visible || item.visible(props.model));
      return items.length ? { ...section, items } : null;
    })
    .filter((section): section is NormalizedSection => section !== null),
);

// bare 模式: 跨分区拍平为字段列表(title 项在该模式下不生效), 仅做字段级 visible 过滤
const visibleFields = computed<NormalizedFormItem[]>(() =>
  normalizeItems(props.items)
    .flatMap((section) => section.items)
    .filter((item) => !item.visible || item.visible(props.model)),
);

// 分区折叠状态: key -> 是否折叠, 初始值取自 defaultCollapsedSections
const collapsedState = ref<Record<string, boolean>>({});

function isCollapsed(section: NormalizedSection): boolean {
  if (!props.collapsible) return false;
  // 首次访问时按 defaultCollapsedSections 懒初始化
  if (!Object.prototype.hasOwnProperty.call(collapsedState.value, section.key)) {
    collapsedState.value[section.key] = props.defaultCollapsedSections.includes(section.key);
  }
  return collapsedState.value[section.key];
}

function toggleSection(section: NormalizedSection) {
  if (!props.collapsible) return;
  // 先确保 key 已初始化, 再取反
  if (!Object.prototype.hasOwnProperty.call(collapsedState.value, section.key)) {
    collapsedState.value[section.key] = props.defaultCollapsedSections.includes(section.key);
  }
  collapsedState.value[section.key] = !collapsedState.value[section.key];
}

const formLabelWidth = computed(() => normalizeLabelWidth(props.labelWidth));

// 提交区: false 不渲染; 'slot' 走 actions 插槽; 'builtin' 渲染内置按钮
const resolvedSubmitArea = computed(() => resolveSubmitArea(props.submitArea));
const submitAreaAlign = computed(() => {
  const alignMap = { left: 'flex-start', center: 'center', right: 'flex-end' } as const;
  return alignMap[resolvedSubmitArea.value.align];
});

// 透传给 MangoFormField 的业务插槽名(title/actions 由 MangoForm 自身消费, 不下发)
const slots = useSlots();
const passthroughSlotNames = computed(() =>
  Object.keys(slots).filter((name) => name !== 'title' && !name.startsWith('title-') && name !== 'actions'),
);

// bare 模式校验/重置转发外层 FormContext, 完整模式转发内部 FormInstance; 二者方法签名不同需分别适配
function validate(): Promise<boolean> | undefined {
  if (props.bare) return parentForm?.validateField(undefined);
  return formRef.value?.validate();
}
// 校验指定字段
function validateField(fields: string | string[]) {
  if (props.bare) return parentForm?.validateField(fields);
  return formRef.value?.validateField(fields);
}
// 重置指定字段
function resetFields(fields?: string | string[]) {
  if (props.bare) return parentForm?.resetFields(fields);
  return formRef.value?.resetFields(fields);
}
// 清除指定字段校验结果
function clearValidate(fields?: string | string[]) {
  if (props.bare) return parentForm?.clearValidate(fields);
  return formRef.value?.clearValidate(fields);
}

// 内置提交: 校验通过后抛出 submit, 失败由 el-form 展示错误
async function handleBuiltinSubmit() {
  try {
    await validate();
  } catch {
    return;
  }
  emit('submit', props.model);
}

// 内置重置: resetFields 回到初始值并清校验, 再抛出 reset
function handleBuiltinReset() {
  resetFields();
  emit('reset');
}

// FormContext 不提供滚动能力, bare 模式下该方法为空操作(消费方应直接使用外壳表单实例)
function scrollToField(field: string) {
  if (!props.bare) formRef.value?.scrollToField(field);
}

defineExpose({
  validate,
  validateField,
  resetFields,
  clearValidate,
  scrollToField,
  setFieldsValue: (patch: Record<string, unknown>) => {
    // eslint-disable-next-line vue/no-mutating-props -- 有意回写父组件传入的响应式 model 对象
    Object.assign(props.model, patch);
  },
});
</script>
