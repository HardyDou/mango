package io.mango.identity.api.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 用户出勤状态。
 */
@Getter
@AllArgsConstructor
public enum UserAttendanceStatus {

    ON_DUTY("正常上班", true),
    BUSINESS_TRIP("出差", true),
    LEAVE("请假", false),
    VACATION("休假", false),
    OFF_DUTY("不在岗", false);

    private final String label;
    private final boolean onDuty;

    public static UserAttendanceStatus fromCode(String code, UserAttendanceStatus fallback) {
        if (code == null || code.isBlank()) {
            return fallback;
        }
        String normalized = code.trim();
        for (UserAttendanceStatus status : values()) {
            if (status.name().equalsIgnoreCase(normalized)) {
                return status;
            }
        }
        return switch (normalized.toUpperCase()) {
            case "NORMAL", "WORKING", "ON" -> ON_DUTY;
            case "TRIP", "TRAVEL" -> BUSINESS_TRIP;
            case "ABSENT", "OFF" -> OFF_DUTY;
            default -> fallback;
        };
    }

    public static boolean isOnDuty(String code) {
        UserAttendanceStatus status = fromCode(code, ON_DUTY);
        return status.onDuty;
    }
}
