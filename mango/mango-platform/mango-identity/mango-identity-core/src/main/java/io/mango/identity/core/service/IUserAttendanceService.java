package io.mango.identity.core.service;

import io.mango.identity.api.command.SaveUserAttendanceCommand;
import io.mango.identity.api.vo.UserAttendanceDailyVO;
import io.mango.identity.api.vo.UserAttendanceVO;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * 用户出勤状态服务接口。
 */
public interface IUserAttendanceService {

    Long save(SaveUserAttendanceCommand command);

    UserAttendanceVO current(Long userId);

    List<UserAttendanceVO> currentBatch(Collection<Long> userIds);

    List<UserAttendanceVO> list(Long userId);

    Boolean delete(Long id);

    UserAttendanceVO clockIn();

    UserAttendanceVO clockOut();

    UserAttendanceVO myCurrent();

    UserAttendanceDailyVO myDaily(LocalDate date);

    UserAttendanceDailyVO daily(LocalDate date);
}
