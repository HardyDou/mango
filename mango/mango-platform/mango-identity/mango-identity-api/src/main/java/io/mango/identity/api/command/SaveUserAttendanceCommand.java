package io.mango.identity.api.command;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 维护用户出勤状态命令。
 */
@Data
@Schema(description = "维护用户出勤状态命令")
public class SaveUserAttendanceCommand implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "记录ID，更新时传")
    private Long id;

    @NotNull(message = "用户ID不能为空")
    @Schema(description = "用户ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long userId;

    @NotBlank(message = "出勤状态不能为空")
    @Schema(description = "出勤状态：ON_DUTY/BUSINESS_TRIP/LEAVE/VACATION/OFF_DUTY", requiredMode = Schema.RequiredMode.REQUIRED)
    private String attendanceStatus;

    @NotNull(message = "生效开始时间不能为空")
    @Schema(description = "生效开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime effectiveFrom;

    @Schema(description = "生效结束时间，空表示持续有效")
    private LocalDateTime effectiveTo;

    @Schema(description = "备注")
    private String remark;
}
