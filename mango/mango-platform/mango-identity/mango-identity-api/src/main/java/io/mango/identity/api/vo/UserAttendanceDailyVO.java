package io.mango.identity.api.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * 用户每日出勤日志。
 */
@Data
@Schema(description = "用户每日出勤日志")
public class UserAttendanceDailyVO {

    @Schema(description = "日期")
    private LocalDate date;
    @Schema(description = "出勤日志明细")
    private List<UserAttendanceDailyItemVO> items;
}
