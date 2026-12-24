package io.mango.identity.api.vo;

import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * 用户每日出勤日志。
 */
@Data
public class UserAttendanceDailyVO {

    private LocalDate date;
    private List<UserAttendanceDailyItemVO> items;
}
