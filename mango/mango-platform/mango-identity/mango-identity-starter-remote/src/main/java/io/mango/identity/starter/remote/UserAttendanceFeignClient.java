package io.mango.identity.starter.remote;

import io.mango.common.result.R;
import io.mango.identity.api.UserAttendanceApi;
import io.mango.identity.api.command.SaveUserAttendanceCommand;
import io.mango.identity.api.vo.UserAttendanceVO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Map;

/**
 * 用户出勤状态远程客户端。
 */
@FeignClient(name = "mango-identity", contextId = "userAttendanceFeignClient", path = "/identity")
public interface UserAttendanceFeignClient extends UserAttendanceApi {

    @Override
    @PostMapping("/user-attendances/save")
    R<Long> save(@RequestBody SaveUserAttendanceCommand command);

    @Override
    @GetMapping("/user-attendances/current")
    R<UserAttendanceVO> current(@RequestParam("userId") Long userId);

    @Override
    @GetMapping("/user-attendances/current-batch")
    R<Map<Long, UserAttendanceVO>> currentBatch(@RequestParam("userIds") List<Long> userIds);

    @Override
    @GetMapping("/user-attendances/list")
    R<List<UserAttendanceVO>> list(@RequestParam("userId") Long userId);

    @Override
    @DeleteMapping("/user-attendances/delete")
    R<Boolean> delete(@RequestParam("id") Long id);
}
