package io.mango.identity.starter.controller;

import io.mango.authorization.api.annotation.ApiAccess;
import io.mango.authorization.api.enums.ApiResourceAccessMode;
import io.mango.common.result.R;
import io.mango.identity.api.UserAttendanceApi;
import io.mango.identity.api.command.SaveUserAttendanceCommand;
import io.mango.identity.api.vo.UserAttendanceVO;
import io.mango.identity.core.service.impl.UserAttendanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 用户出勤状态维护接口。
 */
@RestController
@RequestMapping("/identity")
@RequiredArgsConstructor
@Tag(name = "用户出勤", description = "用户出勤状态维护接口")
public class UserAttendanceController implements UserAttendanceApi {

    private final UserAttendanceService userAttendanceService;

    @Override
    @PostMapping("/user-attendances/save")
    @ApiAccess(mode = ApiResourceAccessMode.PERMISSION, permission = "system:user:edit")
    @Operation(summary = "保存用户出勤状态")
    public R<Long> save(@RequestBody SaveUserAttendanceCommand command) {
        return R.ok(userAttendanceService.save(command));
    }

    @Override
    @GetMapping("/user-attendances/current")
    @ApiAccess(mode = ApiResourceAccessMode.PERMISSION, permission = "system:user:query")
    @Operation(summary = "查询用户当前出勤状态")
    public R<UserAttendanceVO> current(@RequestParam("userId") Long userId) {
        return R.ok(userAttendanceService.current(userId));
    }

    @Override
    @GetMapping("/user-attendances/current-batch")
    @ApiAccess(mode = ApiResourceAccessMode.PERMISSION, permission = "system:user:query")
    @Operation(summary = "批量查询用户当前出勤状态")
    public R<Map<Long, UserAttendanceVO>> currentBatch(@RequestParam("userIds") List<Long> userIds) {
        return R.ok(userAttendanceService.currentBatch(userIds));
    }

    @Override
    @GetMapping("/user-attendances/list")
    @ApiAccess(mode = ApiResourceAccessMode.PERMISSION, permission = "system:user:query")
    @Operation(summary = "查询用户出勤记录")
    public R<List<UserAttendanceVO>> list(@RequestParam("userId") Long userId) {
        return R.ok(userAttendanceService.list(userId));
    }

    @Override
    @DeleteMapping("/user-attendances/delete")
    @ApiAccess(mode = ApiResourceAccessMode.PERMISSION, permission = "system:user:edit")
    @Operation(summary = "删除用户出勤记录")
    public R<Boolean> delete(@RequestParam("id") Long id) {
        return R.ok(userAttendanceService.delete(id));
    }
}
