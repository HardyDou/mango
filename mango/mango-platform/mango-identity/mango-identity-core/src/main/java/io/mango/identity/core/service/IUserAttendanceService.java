package io.mango.identity.core.service;

import io.mango.identity.api.command.SaveUserAttendanceCommand;
import io.mango.identity.api.vo.UserAttendanceVO;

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
}
