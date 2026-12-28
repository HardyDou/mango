<template>
  <div class="workflow-approval-config">
    <div class="approval-drawer-section first">
      <div class="approval-section-title">审批人</div>
      <div class="assignment-mode-row">
        <span class="assignment-mode-label">办理方式</span>
        <el-radio-group
          :model-value="config.assignmentMode || 'CLAIM'"
          class="approval-radio-row"
          data-field="workflow.assignment-mode"
          @change="(value: WorkflowAssignmentMode) => $emit('update-config', { assignmentMode: value })"
        >
          <el-radio label="CLAIM">待领取</el-radio>
          <el-radio label="AUTO">自动派单</el-radio>
        </el-radio-group>
        <el-radio-group
          v-if="(config.assignmentMode || 'CLAIM') === 'AUTO'"
          :model-value="config.autoAssignmentStrategy || 'ROUND_ROBIN'"
          class="approval-radio-row assignment-strategy-row"
          data-field="workflow.assignment-strategy"
          @change="(value: WorkflowAutoAssignmentStrategy) => $emit('update-config', { autoAssignmentStrategy: value })"
        >
          <el-radio label="ROUND_ROBIN">轮询</el-radio>
          <el-radio label="LEAST_TASKS">任务量最少</el-radio>
          <el-radio label="AFFINITY">流程亲和</el-radio>
          <el-radio label="NODE_AFFINITY">节点亲和</el-radio>
          <el-radio label="TOTAL_TASKS">累计工作量最少</el-radio>
        </el-radio-group>
      </div>
      <div
        v-if="(config.assignmentMode || 'CLAIM') === 'AUTO'"
        class="assignment-mode-row"
      >
        <span class="assignment-mode-label">自定义策略</span>
        <el-input
          :model-value="customAssignmentStrategy()"
          placeholder="自定义 SPI 策略编码，留空使用上方内置策略"
          data-field="workflow.custom-assignment-strategy"
          @input="(value: string) => $emit('update-config', { autoAssignmentStrategy: value.trim() || 'ROUND_ROBIN' })"
        />
      </div>
      <template
        v-if="
          (config.assignmentMode || 'CLAIM') === 'AUTO' &&
          (config.autoAssignmentStrategy || 'ROUND_ROBIN') === 'TOTAL_TASKS'
        "
      >
        <div class="assignment-mode-row">
          <span class="assignment-mode-label">统计范围</span>
          <el-radio-group
            :model-value="config.workloadScope || 'ALL'"
            class="approval-radio-row assignment-strategy-row"
            data-field="workflow.workload-scope"
            @change="(value) => $emit('update-config', { workloadScope: value })"
          >
            <el-radio label="ALL">全部流程</el-radio>
            <el-radio label="PROCESS_DEFINITION">指定流程</el-radio>
            <el-radio label="NODE">指定节点</el-radio>
          </el-radio-group>
        </div>
        <div class="assignment-mode-row">
          <span class="assignment-mode-label">工作量口径</span>
          <el-radio-group
            :model-value="config.workloadDefinition || 'COMPLETED_TASK'"
            class="approval-radio-row assignment-strategy-row"
            data-field="workflow.workload-definition"
            @change="(value) => $emit('update-config', { workloadDefinition: value })"
          >
            <el-radio label="COMPLETED_TASK">已完成任务数</el-radio>
            <el-radio label="COMPLETED_PROCESS">已完成流程数</el-radio>
          </el-radio-group>
        </div>
        <div
          v-if="(config.workloadScope || 'ALL') === 'PROCESS_DEFINITION'"
          class="assignment-mode-row"
        >
          <span class="assignment-mode-label">流程定义 Key</span>
          <el-input
            :model-value="config.workloadProcessDefinitionKey"
            placeholder="留空取当前流程"
            data-field="workflow.workload-process-definition-key"
            @input="(value: string) => $emit('update-config', { workloadProcessDefinitionKey: value || undefined })"
          />
        </div>
        <div
          v-if="(config.workloadScope || 'ALL') === 'NODE'"
          class="assignment-mode-row"
        >
          <span class="assignment-mode-label">节点 Key</span>
          <el-input
            :model-value="config.workloadNodeKey"
            placeholder="留空取当前节点"
            data-field="workflow.workload-node-key"
            @input="(value: string) => $emit('update-config', { workloadNodeKey: value || undefined })"
          />
        </div>
      </template>
      <div
        v-if="
          (config.assignmentMode || 'CLAIM') === 'AUTO' &&
          ((config.autoAssignmentStrategy || 'ROUND_ROBIN') === 'TOTAL_TASKS' ||
            (config.autoAssignmentStrategy || 'ROUND_ROBIN') === 'LEAST_TASKS')
        "
        class="assignment-mode-row"
      >
        <span class="assignment-mode-label">平手规则</span>
        <el-radio-group
          :model-value="config.workloadTieBreaker || 'ROUND_ROBIN'"
          class="approval-radio-row assignment-strategy-row"
          data-field="workflow.workload-tie-breaker"
          @change="(value) => $emit('update-config', { workloadTieBreaker: value })"
        >
          <el-radio label="ROUND_ROBIN">轮询</el-radio>
          <el-radio label="RANDOM">随机</el-radio>
        </el-radio-group>
      </div>
      <div
        v-if="
          (config.assignmentMode || 'CLAIM') === 'AUTO' &&
          (config.autoAssignmentStrategy || 'ROUND_ROBIN') === 'NODE_AFFINITY'
        "
        class="assignment-mode-row"
      >
        <span class="assignment-mode-label">无历史办理人</span>
        <el-radio-group
          :model-value="config.nodeAffinityFallback || 'CLAIM'"
          class="approval-radio-row assignment-strategy-row"
          data-field="workflow.node-affinity-fallback"
          @change="(value: WorkflowNodeAffinityFallback) => $emit('update-config', { nodeAffinityFallback: value })"
        >
          <el-radio label="CLAIM">待领取</el-radio>
          <el-radio label="ROUND_ROBIN">轮询</el-radio>
          <el-radio label="RANDOM">随机</el-radio>
          <el-radio label="LEAST_TASKS">任务量最少</el-radio>
        </el-radio-group>
      </div>
      <div
        v-if="
          (config.assignmentMode || 'CLAIM') === 'AUTO' &&
          (config.autoAssignmentStrategy || 'ROUND_ROBIN') === 'NODE_AFFINITY'
        "
        class="assignment-mode-row"
      >
        <span class="assignment-mode-label">复用范围</span>
        <el-radio-group
          :model-value="config.nodeAffinityScope || 'PROCESS_INSTANCE'"
          class="approval-radio-row assignment-strategy-row"
          data-field="workflow.node-affinity-scope"
          @change="(value: WorkflowNodeAffinityScope) => $emit('update-config', { nodeAffinityScope: value })"
        >
          <el-radio label="PROCESS_INSTANCE">仅当前流程</el-radio>
          <el-radio label="BUSINESS_KEY">同业务单号</el-radio>
          <el-radio label="AFFINITY_KEY">同亲和键</el-radio>
        </el-radio-group>
      </div>
      <div class="assignment-mode-row">
        <span class="assignment-mode-label">出勤过滤</span>
        <el-switch
          :model-value="config.attendanceFilterEnabled !== false"
          active-text="过滤不在岗候选人"
          data-field="workflow.attendance-filter-enabled"
          @change="(value: boolean) => $emit('update-config', { attendanceFilterEnabled: Boolean(value) })"
        />
      </div>
      <div class="assignment-mode-row">
        <span class="assignment-mode-label">运行时开关</span>
        <el-select
          :model-value="config.assignmentModeSwitchType"
          clearable
          placeholder="不启用（按节点静态办理方式）"
          data-field="workflow.assignment-mode-switch-type"
          @change="
            (value: WorkflowAssignmentModeSwitchType | '') =>
              $emit('update-config', {
                assignmentModeSwitchType: value || undefined,
                assignmentModeSwitchKey: value ? config.assignmentModeSwitchKey : undefined,
              })
          "
        >
          <el-option label="系统参数" value="SYSTEM_CONFIG" />
          <el-option label="流程变量" value="PROCESS_VARIABLE" />
        </el-select>
        <el-input
          v-if="config.assignmentModeSwitchType"
          :model-value="config.assignmentModeSwitchKey"
          class="assignment-switch-key-input"
          :placeholder="
            config.assignmentModeSwitchType === 'SYSTEM_CONFIG'
              ? '系统参数名，如 risk.initial.auto.dispatch'
              : '流程变量名，如 autoDispatch'
          "
          data-field="workflow.assignment-mode-switch-key"
          @input="(value: string) => $emit('update-config', { assignmentModeSwitchKey: value })"
        />
      </div>
      <el-radio-group
        :model-value="config.assigneeType"
        class="approval-radio-grid assignee-grid"
        @change="(value) => $emit('update-assignee-type', value)"
      >
        <el-radio v-for="item in assigneeTypeOptions" :key="item.value" :label="item.value">
          {{ item.label }}
        </el-radio>
      </el-radio-group>

      <div v-if="config.assigneeType === 'SPECIFIED_USER'" class="approval-target-block">
        <el-select
          :model-value="config.assigneeIds || []"
          class="approval-target-select"
          multiple
          filterable
          collapse-tags
          collapse-tags-tooltip
          :loading="targetLoading.users"
          :teleported="false"
          placeholder="搜索用户名/姓名选择成员"
          @focus="$emit('ensure-users')"
          @visible-change="(visible) => visible && $emit('ensure-users')"
          @change="(value) => $emit('update-list', 'assigneeIds', value)"
        >
          <el-option v-for="item in userOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </div>

      <div v-if="config.assigneeType === 'SPECIFIED_ROLE'" class="approval-target-block">
        <el-select
          :model-value="config.roleIds || []"
          class="approval-target-select"
          multiple
          filterable
          collapse-tags
          collapse-tags-tooltip
          :loading="targetLoading.roles"
          :teleported="false"
          placeholder="选择角色"
          @focus="$emit('ensure-roles')"
          @visible-change="(visible) => visible && $emit('ensure-roles')"
          @change="(value) => $emit('update-list', 'roleIds', value)"
        >
          <el-option v-for="item in roleOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </div>

      <div v-if="config.assigneeType === 'SPECIFIED_POST'" class="approval-target-block">
        <el-select
          :model-value="config.postIds || []"
          class="approval-target-select"
          multiple
          filterable
          collapse-tags
          collapse-tags-tooltip
          :loading="targetLoading.posts"
          :teleported="false"
          placeholder="选择岗位"
          @focus="$emit('ensure-posts')"
          @visible-change="(visible) => visible && $emit('ensure-posts')"
          @change="(value) => $emit('update-list', 'postIds', value)"
        >
          <el-option v-for="item in postOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </div>

      <div v-if="config.assigneeType === 'SPECIFIED_ORG'" class="approval-target-block">
        <el-tree-select
          :model-value="config.orgIds || []"
          class="approval-target-select"
          :data="orgTreeOptions"
          :props="{ label: 'label', value: 'value', children: 'children' }"
          multiple
          filterable
          clearable
          check-strictly
          collapse-tags
          collapse-tags-tooltip
          :loading="targetLoading.orgs"
          :teleported="false"
          placeholder="选择部门"
          @focus="$emit('ensure-orgs')"
          @visible-change="(visible) => visible && $emit('ensure-orgs')"
          @change="(value) => $emit('update-list', 'orgIds', value)"
        />
      </div>

      <div v-if="config.assigneeType === 'ORG_LEADER'" class="approval-target-block">
        <el-switch
          :model-value="config.orgLeaderUseInitiatorOrg !== false"
          active-text="使用发起人所在组织"
          inactive-text="指定组织主管"
          @change="(value) => $emit('update-config', { orgLeaderUseInitiatorOrg: Boolean(value) })"
        />
        <el-tree-select
          v-if="config.orgLeaderUseInitiatorOrg === false"
          :model-value="config.orgIds || []"
          class="approval-target-select leader-org-select"
          :data="orgTreeOptions"
          :props="{ label: 'label', value: 'value', children: 'children' }"
          multiple
          filterable
          clearable
          check-strictly
          collapse-tags
          collapse-tags-tooltip
          :loading="targetLoading.orgs"
          :teleported="false"
          placeholder="选择主管所在组织"
          @focus="$emit('ensure-orgs')"
          @visible-change="(visible) => visible && $emit('ensure-orgs')"
          @change="(value) => $emit('update-list', 'orgIds', value)"
        />
      </div>

      <div v-if="config.assigneeType === 'FORM_USER'" class="approval-target-block">
        <el-radio-group
          :model-value="config.formUserFieldType || 'USER'"
          class="approval-radio-row form-field-type-row"
          @change="(value) => $emit('update-config', { formUserFieldType: value })"
        >
          <el-radio label="USER">人员</el-radio>
          <el-radio label="ORG">组织</el-radio>
          <el-radio label="ROLE">角色</el-radio>
          <el-radio label="POST">岗位</el-radio>
        </el-radio-group>
        <el-select
          :model-value="config.formUserField"
          class="approval-target-select"
          clearable
          filterable
          :teleported="false"
          placeholder="选择表单人员字段"
          @change="(value) => $emit('update-config', { formUserField: value })"
        >
          <el-option
            v-for="field in formVariables"
            :key="field.value"
            :label="`${field.label}（${field.value}）`"
            :value="field.value"
          />
        </el-select>
      </div>

      <div v-if="config.assigneeType === 'EXPRESSION'" class="approval-target-block">
        <el-input
          :model-value="config.expression"
          placeholder="${managerUserId}"
          @input="(value) => $emit('update-config', { expression: value })"
        />
      </div>
    </div>

    <el-collapse class="approval-advanced-collapse">
      <el-collapse-item v-if="config.assigneeType === 'INITIATOR_SELECT'" title="发起人自选" name="initiator-select">
        <el-radio-group
          :model-value="config.initiatorSelectMultiple ? 'MULTI' : 'SINGLE'"
          class="approval-radio-row"
          @change="(value) => $emit('update-config', { initiatorSelectMultiple: value === 'MULTI' })"
        >
          <el-radio label="SINGLE">单选</el-radio>
          <el-radio label="MULTI">多选</el-radio>
        </el-radio-group>
      </el-collapse-item>

      <el-collapse-item v-if="showModeConfig" title="多人审批" name="approval-mode">
        <el-radio-group
          :model-value="config.approvalMode"
          class="approval-radio-column"
          @change="(value) => $emit('update-config', { approvalMode: value })"
        >
          <el-radio label="COUNTERSIGN">
            <span class="countersign-radio-content">
              <span>会签</span>
              <template v-if="config.approvalMode === 'COUNTERSIGN'">
                <el-input-number
                  :model-value="config.passRatio ?? 100"
                  :min="1"
                  :max="100"
                  :step="5"
                  :precision="0"
                  controls-position="right"
                  size="small"
                  @change="(value) => $emit('update-config', { passRatio: Number(value || 100) })"
                />
                <span class="countersign-radio-tip">% 通过后节点通过</span>
              </template>
            </span>
          </el-radio>
          <el-radio label="OR_SIGN">或签，一名审批人同意即可</el-radio>
          <el-radio label="SEQUENTIAL">依次审批，按顺序处理</el-radio>
        </el-radio-group>
      </el-collapse-item>

      <el-collapse-item title="审批人为空" name="empty-assignee">
        <el-radio-group
          :model-value="config.emptyAssigneeStrategy"
          class="approval-radio-grid empty-strategy-grid"
          @change="(value) => $emit('update-empty-strategy', value)"
        >
          <el-radio label="AUTO_PASS">自动通过</el-radio>
          <el-radio label="AUTO_REJECT">自动驳回</el-radio>
          <el-radio label="AUTO_END">自动结束</el-radio>
          <el-radio label="TO_ADMIN">转交管理员</el-radio>
          <el-radio label="TO_USER">指定人员</el-radio>
          <el-radio label="FALLBACK_TO_CLAIM">留在待领取池</el-radio>
        </el-radio-group>
        <div v-if="config.emptyAssigneeStrategy === 'TO_USER'" class="approval-target-block">
          <el-select
            :model-value="config.emptyAssigneeUserIds || []"
            class="approval-target-select"
            multiple
            filterable
            collapse-tags
            collapse-tags-tooltip
            :loading="targetLoading.users"
            :teleported="false"
            placeholder="搜索用户名/姓名选择兜底成员"
            @focus="$emit('ensure-users')"
            @visible-change="(visible) => visible && $emit('ensure-users')"
            @change="(value) => $emit('update-list', 'emptyAssigneeUserIds', value)"
          >
            <el-option v-for="item in userOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </div>
      </el-collapse-item>

      <el-collapse-item title="驳回策略" name="reject-strategy">
        <el-radio-group
          :model-value="config.rejectStrategy"
          class="approval-radio-column"
          @change="(value) => $emit('update-config', { rejectStrategy: value })"
        >
          <el-radio label="END_PROCESS">直接结束流程</el-radio>
          <el-radio label="BACK_TO_START">驳回到发起人</el-radio>
        </el-radio-group>
      </el-collapse-item>
    </el-collapse>
  </div>
</template>

<script setup lang="ts">
import type {
  WorkflowApprovalNodeConfig,
  WorkflowAssignmentMode,
  WorkflowAssignmentModeSwitchType,
  WorkflowAutoAssignmentStrategy,
  WorkflowNodeAffinityFallback,
  WorkflowNodeAffinityScope,
} from '../../../../api/workflow';

const builtInStrategies = ['ROUND_ROBIN', 'LEAST_TASKS', 'AFFINITY', 'NODE_AFFINITY', 'TOTAL_TASKS'];
const customAssignmentStrategy = () => {
  const strategy = props.config.autoAssignmentStrategy || '';
  return builtInStrategies.includes(strategy) ? '' : strategy;
};
import type { ApprovalOrgTreeOption, ApprovalTargetOption, WorkflowVariableOption } from './types';

const props = defineProps<{
  config: WorkflowApprovalNodeConfig;
  assigneeTypeOptions: Array<{ label: string; value: string }>;
  userOptions: ApprovalTargetOption[];
  roleOptions: ApprovalTargetOption[];
  postOptions: ApprovalTargetOption[];
  orgTreeOptions: ApprovalOrgTreeOption[];
  targetLoading: { users: boolean; roles: boolean; posts: boolean; orgs: boolean };
  formVariables: WorkflowVariableOption[];
  showModeConfig: boolean;
}>();

defineEmits<{
  'update-assignee-type': [value: unknown];
  'update-config': [patch: Partial<WorkflowApprovalNodeConfig>];
  'update-empty-strategy': [value: unknown];
  'update-list': [key: keyof WorkflowApprovalNodeConfig, value: unknown];
  'ensure-users': [];
  'ensure-roles': [];
  'ensure-posts': [];
  'ensure-orgs': [];
}>();
</script>

<style scoped>
.approval-target-select {
  width: 100%;
}

.assignment-mode-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}

.assignment-mode-label {
  color: var(--el-text-color-regular);
  white-space: nowrap;
}

.assignment-mode-tip {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.approval-drawer-section {
  padding: 8px 0;
  border-top: 1px solid var(--el-border-color-light);
}

.approval-drawer-section.first {
  padding-top: 0;
  border-top: 0;
}

.approval-section-title {
  margin-bottom: 6px;
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 700;
}

.approval-radio-grid {
  display: grid;
  width: 100%;
  gap: 5px;
}

.assignee-grid,
.empty-strategy-grid {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.approval-radio-row {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
}

.approval-radio-column {
  display: grid;
  gap: 5px;
}

.countersign-radio-content {
  display: inline-grid;
  grid-template-columns: auto 82px minmax(0, 1fr);
  align-items: center;
  gap: 6px;
  width: 100%;
  min-width: 0;
}

.countersign-radio-content :deep(.el-input-number) {
  width: 82px;
}

.countersign-radio-tip {
  min-width: 0;
  white-space: normal;
  line-height: 1.35;
}

.approval-radio-grid :deep(.el-radio),
.approval-radio-row :deep(.el-radio),
.approval-radio-column :deep(.el-radio) {
  display: flex;
  align-items: center;
  min-height: 30px;
  height: auto;
  margin-right: 0;
  padding: 5px 7px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  background: var(--el-bg-color);
  color: var(--el-text-color-primary);
  font-size: 12px;
  font-weight: 600;
}

.approval-radio-grid :deep(.el-radio.is-checked),
.approval-radio-row :deep(.el-radio.is-checked),
.approval-radio-column :deep(.el-radio.is-checked) {
  border-color: var(--el-color-primary-light-5);
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
}

.approval-target-block {
  margin-top: 6px;
}

.leader-org-select,
.form-field-type-row {
  margin-top: 6px;
}

.approval-target-block :deep(.el-select-dropdown),
.approval-target-block :deep(.el-tree-select__popper) {
  max-width: 100%;
}

.drawer-form {
  padding: 4px 0;
}

.approval-advanced-collapse {
  margin-top: 6px;
  border-top: 1px solid var(--el-border-color-light);
}

.approval-advanced-collapse :deep(.el-collapse-item__header) {
  height: 32px;
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 700;
}

.approval-advanced-collapse :deep(.el-collapse-item__content) {
  padding-bottom: 8px;
}
</style>
