package io.mango.identity.api;

import io.mango.common.result.R;
import io.mango.identity.api.command.SaveUserAttendanceCommand;
import io.mango.identity.api.vo.UserAttendanceVO;

import java.util.List;
import java.util.Map;

/**
 * 用户出勤状态接口。
 */
public interface UserAttendanceApi {

    R<Long> save(SaveUserAttendanceCommand command);

    R<UserAttendanceVO> current(Long userId);

    R<Map<Long, UserAttendanceVO>> currentBatch(List<Long> userIds);

    R<List<UserAttendanceVO>> list(Long userId);

    R<Boolean> delete(Long id);
}
