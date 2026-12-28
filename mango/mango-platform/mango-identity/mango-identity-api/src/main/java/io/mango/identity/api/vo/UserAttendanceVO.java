package io.mango.identity.api.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户出勤状态。
 */
@Data
@Schema(description = "用户出勤状态")
public class UserAttendanceVO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "记录ID")
    private Long id;
    @Schema(description = "用户ID")
    private Long userId;
    @Schema(description = "出勤状态编码")
    private String attendanceStatus;
    @Schema(description = "出勤状态名称")
    private String attendanceStatusLabel;
    @Schema(description = "生效开始时间")
    private LocalDateTime effectiveFrom;
    @Schema(description = "生效结束时间")
    private LocalDateTime effectiveTo;
    @Schema(description = "备注")
    private String remark;
    @Schema(description = "创建时间")
    private LocalDateTime createdAt;
    @Schema(description = "更新时间")
    private LocalDateTime updatedAt;
}
