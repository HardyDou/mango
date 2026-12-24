package io.mango.identity.api.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户每日出勤日志明细。
 */
@Data
public class UserAttendanceDailyItemVO {

    private Long id;
    private Long userId;
    private String displayName;
    private String attendanceStatus;
    private String attendanceStatusLabel;
    private LocalDateTime effectiveFrom;
    private LocalDateTime effectiveTo;
    private Boolean onDuty;
    private Long durationMinutes;
    private Boolean ongoing;
}
