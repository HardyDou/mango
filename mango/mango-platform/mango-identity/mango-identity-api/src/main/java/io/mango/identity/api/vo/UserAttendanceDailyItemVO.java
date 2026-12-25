package io.mango.identity.api.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户每日出勤日志明细。
 */
@Data
@Schema(description = "用户每日出勤日志明细")
public class UserAttendanceDailyItemVO {

    @Schema(description = "记录ID")
    private Long id;
    @Schema(description = "用户ID")
    private Long userId;
    @Schema(description = "用户姓名")
    private String displayName;
    @Schema(description = "出勤状态编码")
    private String attendanceStatus;
    @Schema(description = "出勤状态名称")
    private String attendanceStatusLabel;
    @Schema(description = "生效开始时间")
    private LocalDateTime effectiveFrom;
    @Schema(description = "生效结束时间")
    private LocalDateTime effectiveTo;
    @Schema(description = "是否在岗")
    private Boolean onDuty;
    @Schema(description = "持续分钟数")
    private Long durationMinutes;
    @Schema(description = "是否仍在进行中")
    private Boolean ongoing;
}
