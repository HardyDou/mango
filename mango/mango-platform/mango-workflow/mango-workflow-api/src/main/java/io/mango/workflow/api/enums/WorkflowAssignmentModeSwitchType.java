package io.mango.workflow.api.enums;

/**
 * 节点派单模式运行时开关来源。
 */
public enum WorkflowAssignmentModeSwitchType {
    SYSTEM_CONFIG,
    PROCESS_VARIABLE;

    public static WorkflowAssignmentModeSwitchType fromCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String normalized = code.trim().toUpperCase();
        return switch (normalized) {
            case "SYSTEM_CONFIG", "SYSTEM", "CONFIG" -> SYSTEM_CONFIG;
            case "PROCESS_VARIABLE", "PROCESS", "VARIABLE", "VAR" -> PROCESS_VARIABLE;
            default -> null;
        };
    }
}
