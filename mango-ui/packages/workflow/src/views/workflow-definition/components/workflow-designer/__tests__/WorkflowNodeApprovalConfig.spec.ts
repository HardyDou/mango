import { createApp, reactive, nextTick } from 'vue';
import { describe, expect, it } from 'vitest';
import WorkflowNodeApprovalConfig from '../WorkflowNodeApprovalConfig.vue';
import { defaultApprovalConfig, type WorkflowApprovalNodeConfig } from '../../../../../api/workflow';

describe('WorkflowNodeApprovalConfig', () => {
  it('shows pass ratio input for countersign mode only', async () => {
    const config = reactive<WorkflowApprovalNodeConfig>({
      ...defaultApprovalConfig(),
      assigneeType: 'SPECIFIED_USER' as const,
      assigneeIds: ['admin', 'zhangsan'],
      approvalMode: 'COUNTERSIGN' as const,
      passRatio: 60,
    });
    const { el, unmount } = await mountConfig(config);

    expect(el.textContent).toContain('% 通过后节点通过');
    expect(el.textContent).toContain('60');

    config.approvalMode = 'OR_SIGN';
    await nextTick();

    expect(el.textContent).not.toContain('% 通过后节点通过');
    unmount();
  });

  it('defaults legacy config to claim and shows selectable strategy for auto mode', async () => {
    const config = reactive<WorkflowApprovalNodeConfig>({
      ...defaultApprovalConfig(),
      assignmentMode: undefined,
    });
    const { el, unmount } = await mountConfig(config);

    expect(el.textContent).toContain('待领取');
    expect(el.textContent).not.toContain('任务量最少');

    config.assignmentMode = 'AUTO';
    await nextTick();
    expect(el.textContent).toContain('任务量最少');
    expect(el.textContent).toContain('流程亲和');
    expect(el.textContent).toContain('节点亲和');

    config.autoAssignmentStrategy = 'NODE_AFFINITY';
    await nextTick();
    expect(el.textContent).toContain('无历史办理人');
    expect(el.textContent).toContain('随机');
    expect(el.textContent).toContain('复用范围');
    expect(el.textContent).toContain('仅当前流程');
    expect(el.textContent).toContain('同亲和键');
    unmount();
  });


  it('shows workload options for total tasks and custom SPI strategy input', async () => {
    const config = reactive<WorkflowApprovalNodeConfig>({
      ...defaultApprovalConfig(),
      assignmentMode: 'AUTO',
      autoAssignmentStrategy: 'TOTAL_TASKS',
      workloadScope: 'PROCESS_DEFINITION',
      workloadProcessDefinitionKey: 'risk_process',
      workloadDefinition: 'COMPLETED_PROCESS',
      workloadTieBreaker: 'RANDOM',
    });
    const { el, unmount } = await mountConfig(config);

    expect(el.textContent).toContain('累计工作量最少');
    expect(el.textContent).toContain('统计范围');
    expect(el.textContent).toContain('已完成流程数');
    expect(el.textContent).toContain('平手规则');
    expect(
      el.querySelector<HTMLInputElement>('[data-field="workflow.workload-process-definition-key"]')?.value,
    ).toBe('risk_process');

    config.autoAssignmentStrategy = 'CUSTOM_PICK';
    await nextTick();
    expect(el.textContent).not.toContain('统计范围');
    expect(
      el.querySelector<HTMLInputElement>('[data-field="workflow.custom-assignment-strategy"]')?.value,
    ).toBe('CUSTOM_PICK');

    config.autoAssignmentStrategy = 'LEAST_TASKS';
    await nextTick();
    expect(el.textContent).toContain('平手规则');
    unmount();
  });

  it('shows attendance filter, runtime switch key and pool empty strategy', async () => {
    const config = reactive<WorkflowApprovalNodeConfig>({
      ...defaultApprovalConfig(),
      assignmentModeSwitchType: 'SYSTEM_CONFIG',
      assignmentModeSwitchKey: 'risk.initial.auto.dispatch',
      emptyAssigneeStrategy: 'FALLBACK_TO_CLAIM',
    });
    const { el, unmount } = await mountConfig(config);

    expect(el.textContent).toContain('出勤过滤');
    expect(el.textContent).toContain('过滤不在岗候选人');
    expect(el.textContent).toContain('运行时开关');
    expect(el.textContent).toContain('留在待领取池');
    expect(
      el.querySelector<HTMLInputElement>('[data-field="workflow.assignment-mode-switch-key"]')?.value,
    ).toBe('risk.initial.auto.dispatch');
    unmount();
  });
});

async function mountConfig(config: any) {
  const host = document.createElement('div');
  document.body.appendChild(host);
  const app = createApp(WorkflowNodeApprovalConfig, {
    config,
    assigneeTypeOptions: [{ label: '指定成员', value: 'SPECIFIED_USER' }],
    userOptions: [],
    roleOptions: [],
    postOptions: [],
    orgTreeOptions: [],
    targetLoading: { users: false, roles: false, posts: false, orgs: false },
    formVariables: [],
    showModeConfig: true,
  });
  registerElementStubs(app);
  app.mount(host);
  await nextTick();
  return {
    el: host,
    unmount: () => {
      app.unmount();
      host.remove();
    },
  };
}

function registerElementStubs(app: ReturnType<typeof createApp>) {
  app.component('ElCollapse', { template: '<div><slot /></div>' });
  app.component('ElCollapseItem', {
    props: ['title', 'name'],
    template: '<section><h3>{{ title }}</h3><slot /></section>',
  });
  app.component('ElRadioGroup', { props: ['modelValue'], template: '<div><slot /></div>' });
  app.component('ElRadio', { props: ['label'], template: '<label><slot /></label>' });
  app.component('ElInputNumber', {
    props: ['modelValue'],
    template: '<span class="input-number">{{ modelValue }}</span>',
  });
  app.component('ElSelect', { template: '<div><slot /></div>' });
  app.component('ElOption', { template: '<div />' });
  app.component('ElTreeSelect', { template: '<div />' });
  app.component('ElSwitch', {
    props: ['modelValue', 'activeText'],
    template: '<span>{{ modelValue ? activeText : \'\' }}</span>',
  });
  app.component('ElInput', { props: ['modelValue'], template: '<input :value="modelValue" />' });
}
