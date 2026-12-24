package io.mango.identity.starter.controller;

import io.mango.authorization.api.annotation.ApiAccess;
import io.mango.authorization.api.enums.ApiResourceAccessMode;
import io.mango.common.result.R;
import io.mango.identity.api.UserAttendanceApi;
import io.mango.identity.api.command.SaveUserAttendanceCommand;
import io.mango.identity.api.request.UserAttendanceBatchRequest;
import io.mango.identity.api.vo.UserAttendanceDailyVO;
import io.mango.identity.api.vo.UserAttendanceVO;
import io.mango.identity.core.service.IUserAttendanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 用户出勤状态维护接口。
 */
@RestController
@RequestMapping("/identity")
@RequiredArgsConstructor
@Validated
@Tag(name = "用户出勤", description = "用户出勤状态维护接口")
public class UserAttendanceController implements UserAttendanceApi {

    private final IUserAttendanceService userAttendanceService;

    @Override
    @PostMapping("/user-attendances/save")
    @ApiAccess(mode = ApiResourceAccessMode.PERMISSION, permission = "system:user:edit")
    @Operation(summary = "保存用户出勤状态", description = "新增或更新当前租户成员的出勤状态与生效时间")
    public R<Long> save(@RequestBody SaveUserAttendanceCommand command) {
        return R.ok(userAttendanceService.save(command));
    }

    @Override
    @GetMapping("/user-attendances/current")
    @ApiAccess(mode = ApiResourceAccessMode.PERMISSION, permission = "system:user:query")
    @Operation(summary = "查询用户当前出勤状态", description = "查询当前租户成员当前生效的出勤状态")
    public R<UserAttendanceVO> current(@Parameter(description = "用户ID") @RequestParam("userId") Long userId) {
        return R.ok(userAttendanceService.current(userId));
    }

    @Override
    @PostMapping("/user-attendances/current-batch")
    @ApiAccess(mode = ApiResourceAccessMode.PERMISSION, permission = "system:user:query")
    @Operation(summary = "批量查询用户当前出勤状态", description = "批量查询当前租户成员当前生效的出勤状态")
    public R<List<UserAttendanceVO>> currentBatch(@RequestBody UserAttendanceBatchRequest request) {
        return R.ok(userAttendanceService.currentBatch(request.getUserIds()));
    }

    @Override
    @GetMapping("/user-attendances/list")
    @ApiAccess(mode = ApiResourceAccessMode.PERMISSION, permission = "system:user:query")
    @Operation(summary = "查询用户出勤记录", description = "查询指定当前租户成员的全部出勤记录")
    public R<List<UserAttendanceVO>> list(@Parameter(description = "用户ID") @RequestParam("userId") Long userId) {
        return R.ok(userAttendanceService.list(userId));
    }

    @Override
    @DeleteMapping("/user-attendances/delete")
    @ApiAccess(mode = ApiResourceAccessMode.PERMISSION, permission = "system:user:edit")
    @Operation(summary = "删除用户出勤记录", description = "删除当前租户成员的指定出勤记录")
    public R<Boolean> delete(@Parameter(description = "记录ID") @RequestParam("id") Long id) {
        return R.ok(userAttendanceService.delete(id));
    }

    @Override
    @PostMapping("/user-attendances/clock-in")
    @ApiAccess(mode = ApiResourceAccessMode.LOGIN, desc = "当前登录用户自助上岗")
    @Operation(summary = "自助上岗", description = "当前登录用户打卡上岗，自动结束上一条不在岗状态")
    public R<UserAttendanceVO> clockIn() {
        return R.ok(userAttendanceService.clockIn());
    }

    @Override
    @PostMapping("/user-attendances/clock-out")
    @ApiAccess(mode = ApiResourceAccessMode.LOGIN, desc = "当前登录用户自助下岗")
    @Operation(summary = "自助下岗", description = "当前登录用户打卡下岗")
    public R<UserAttendanceVO> clockOut() {
        return R.ok(userAttendanceService.clockOut());
    }

    @Override
    @GetMapping("/user-attendances/my-current")
    @ApiAccess(mode = ApiResourceAccessMode.LOGIN, desc = "查询当前登录用户出勤状态")
    @Operation(summary = "查询我的当前出勤状态", description = "查询当前登录用户的当前生效出勤状态")
    public R<UserAttendanceVO> myCurrent() {
        return R.ok(userAttendanceService.myCurrent());
    }

    @Override
    @GetMapping("/user-attendances/my-daily")
    @ApiAccess(mode = ApiResourceAccessMode.LOGIN, desc = "查询当前登录用户每日上岗日志")
    @Operation(summary = "查询我的每日上岗日志", description = "查询当前登录用户指定日期的出勤记录")
    public R<UserAttendanceDailyVO> myDaily(
            @Parameter(description = "日期 yyyy-MM-dd")
            @RequestParam(value = "date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return R.ok(userAttendanceService.myDaily(date));
    }

    @Override
    @GetMapping("/user-attendances/daily")
    @ApiAccess(mode = ApiResourceAccessMode.PERMISSION, permission = "system:user:query")
    @Operation(summary = "查询每日上岗日志", description = "查询当前租户指定日期的全部出勤日志")
    public R<UserAttendanceDailyVO> daily(
            @Parameter(description = "日期 yyyy-MM-dd")
            @RequestParam(value = "date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return R.ok(userAttendanceService.daily(date));
    }
}
