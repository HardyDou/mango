package io.mango.identity.api;

import io.mango.common.result.R;
import io.mango.identity.api.command.SaveUserAttendanceCommand;
import io.mango.identity.api.request.UserAttendanceBatchRequest;
import io.mango.identity.api.vo.UserAttendanceDailyVO;
import io.mango.identity.api.vo.UserAttendanceVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

/**
 * 用户出勤状态接口。
 */
public interface UserAttendanceApi {

    R<Long> save(@Valid SaveUserAttendanceCommand command);

    R<UserAttendanceVO> current(@NotNull Long userId);

    R<List<UserAttendanceVO>> currentBatch(@Valid UserAttendanceBatchRequest request);

    R<List<UserAttendanceVO>> list(@NotNull Long userId);

    R<Boolean> delete(@NotNull Long id);

    R<UserAttendanceVO> clockIn();

    R<UserAttendanceVO> clockOut();

    R<UserAttendanceVO> myCurrent();

    R<UserAttendanceDailyVO> myDaily(@NotNull LocalDate date);

    R<UserAttendanceDailyVO> daily(@NotNull LocalDate date);
}
