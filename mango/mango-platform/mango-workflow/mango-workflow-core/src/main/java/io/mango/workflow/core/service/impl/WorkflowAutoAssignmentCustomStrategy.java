package io.mango.workflow.core.service.impl;

import io.mango.workflow.api.WorkflowAutoAssignmentStrategyProvider;
import io.mango.workflow.api.enums.WorkflowAssignmentMode;
import io.mango.workflow.api.enums.WorkflowAutoAssignmentStrategy;
import io.mango.workflow.api.enums.WorkflowNodeAffinityFallback;
import io.mango.workflow.api.enums.WorkflowNodeAffinityScope;
import io.mango.workflow.core.model.WorkflowApprovalNodeConfig;
import io.mango.workflow.core.model.WorkflowAutoAssignmentContextImpl;
import io.mango.workflow.core.entity.WorkflowAutoAssignmentStateEntity;
import org.flowable.engine.RepositoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.repository.ProcessDefinition;
import org.flowable.engine.runtime.ProcessInstance;
import org.flowable.task.api.Task;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/** 解析自定义自动派单策略并提供 ROUND_ROBIN 回落。 */
final class WorkflowAutoAssignmentCustomStrategy {

    private final ObjectProvider<WorkflowAutoAssignmentStrategyProvider> providers;
    private final RepositoryService repositoryService;
    private final RuntimeService runtimeService;
    private final Supplier<Long> tenantIdSupplier;
    private final Function<String, String> processKeyResolver;
    private final Function<String, String> businessKeyResolver;

    WorkflowAutoAssignmentCustomStrategy(ObjectProvider<WorkflowAutoAssignmentStrategyProvider> providers,
                                         RepositoryService repositoryService,
                                         RuntimeService runtimeService,
                                         Supplier<Long> tenantIdSupplier,
                                         Function<String, String> processKeyResolver,
                                         Function<String, String> businessKeyResolver) {
        this.providers = providers;
        this.repositoryService = repositoryService;
        this.runtimeService = runtimeService;
        this.tenantIdSupplier = tenantIdSupplier;
        this.processKeyResolver = processKeyResolver;
        this.businessKeyResolver = businessKeyResolver;
    }

    static Map<String, Object> audit(WorkflowAutoAssignmentStrategy strategy, String strategyCode, Long selected,
                                     WorkflowNodeAffinityFallback nodeAffinityFallback,
                                     WorkflowNodeAffinityScope nodeAffinityScope,
                                     WorkflowAutoAssignmentSelector.Decision decision) {
        Map<String, Object> audit = new LinkedHashMap<>();
        audit.put("assignmentMode", WorkflowAssignmentMode.AUTO.name());
        audit.put("strategy", strategy == null ? strategyCode : strategy.name());
        audit.put("assigneeUserId", selected);
        if (strategy == WorkflowAutoAssignmentStrategy.NODE_AFFINITY) {
            audit.put("nodeAffinityFallback", nodeAffinityFallback.name());
            audit.put("nodeAffinityScope", nodeAffinityScope.name());
            audit.put("nodeAffinityHit", decision.affinityScope() == null
                    ? "FALLBACK" : decision.affinityScope().name());
        }
        return audit;
    }

    WorkflowAutoAssignmentSelector.Decision resolveDecision(Task task, List<Long> candidates,
                                                          WorkflowApprovalNodeConfig config,
                                                          Map<String, Object> variables,
                                                          WorkflowAutoAssignmentStrategy strategy,
                                                          String strategyCode,
                                                          WorkflowAutoAssignmentStateEntity state,
                                                          WorkflowAutoAssignmentSelector selector) {
        Long previous = state == null ? null : state.getLastAssignedUserId();
        if (strategy == null && StringUtils.hasText(strategyCode)) {
            Long selected = select(task, candidates, config, variables, strategyCode);
            if (selected != null) {
                return new WorkflowAutoAssignmentSelector.Decision(selected, null, false);
            }
            return selector.decide(task, candidates, previous, WorkflowAutoAssignmentStrategy.ROUND_ROBIN,
                    WorkflowNodeAffinityFallback.CLAIM, WorkflowNodeAffinityScope.PROCESS_INSTANCE);
        }
        return selector.decide(task, candidates, previous, config);
    }

    private Long select(Task task, List<Long> candidates, WorkflowApprovalNodeConfig config,
                        Map<String, Object> variables, String strategyCode) {
        if (candidates.isEmpty()) {
            return null;
        }
        WorkflowAutoAssignmentStrategyProvider provider = findProvider(strategyCode);
        if (provider == null) {
            return null;
        }
        try {
            WorkflowAutoAssignmentContextImpl context = WorkflowAutoAssignmentContextImpl.builder()
                    .tenantId(tenantIdSupplier.get())
                    .processInstanceId(task.getProcessInstanceId())
                    .processDefinitionId(task.getProcessDefinitionId())
                    .processDefinitionKey(definitionKey(task))
                    .taskId(task.getId())
                    .taskDefinitionKey(task.getTaskDefinitionKey())
                    .taskName(task.getName())
                    .businessKey(instanceBusinessKey(task))
                    .strategyCode(strategyCode)
                    .candidates(List.copyOf(candidates))
                    .variables(variables == null ? Map.of() : variables)
                    .extension(config.getExtension() == null ? Map.of() : config.getExtension())
                    .build();
            Long selected = provider.select(context);
            return selected != null && candidates.contains(selected) ? selected : null;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private WorkflowAutoAssignmentStrategyProvider findProvider(String strategyCode) {
        if (providers == null) {
            return null;
        }
        return providers.orderedStream()
                .filter(candidate -> candidate != null && strategyCode.equalsIgnoreCase(candidate.strategyCode()))
                .findFirst()
                .orElse(null);
    }

    private String definitionKey(Task task) {
        String definitionKey = processKeyResolver.apply(task.getProcessInstanceId());
        if (!StringUtils.hasText(definitionKey) && StringUtils.hasText(task.getProcessDefinitionId())) {
            ProcessDefinition definition = repositoryService.createProcessDefinitionQuery()
                    .processDefinitionId(task.getProcessDefinitionId())
                    .singleResult();
            if (definition != null) {
                definitionKey = definition.getKey();
            }
        }
        return StringUtils.hasText(definitionKey) ? definitionKey : null;
    }

    private String instanceBusinessKey(Task task) {
        String businessKey = businessKeyResolver.apply(task.getProcessInstanceId());
        if (!StringUtils.hasText(businessKey)) {
            ProcessInstance instance = runtimeService.createProcessInstanceQuery()
                    .processInstanceId(task.getProcessInstanceId())
                    .singleResult();
            if (instance != null) {
                businessKey = instance.getBusinessKey();
            }
        }
        return StringUtils.hasText(businessKey) ? businessKey : null;
    }
}
