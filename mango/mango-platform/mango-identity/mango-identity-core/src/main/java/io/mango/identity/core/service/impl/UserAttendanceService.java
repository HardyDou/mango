package io.mango.identity.core.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.mango.common.result.Require;
import io.mango.identity.api.command.SaveUserAttendanceCommand;
import io.mango.identity.api.enums.IdentityCode;
import io.mango.identity.api.enums.UserAttendanceStatus;
import io.mango.identity.api.vo.UserAttendanceDailyItemVO;
import io.mango.identity.api.vo.UserAttendanceDailyVO;
import io.mango.identity.api.vo.UserAttendanceVO;
import io.mango.identity.core.entity.TenantMemberEntity;
import io.mango.identity.core.entity.UserAttendanceEntity;
import io.mango.identity.core.mapper.TenantMemberMapper;
import io.mango.identity.core.mapper.UserAttendanceMapper;
import io.mango.identity.core.service.IUserAttendanceService;
import io.mango.infra.context.api.MangoContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 用户出勤状态维护服务。
 */
@Service
@RequiredArgsConstructor(onConstructor_ = @SuppressFBWarnings(value = "EI_EXPOSE_REP2",
        justification = "Spring singleton mappers are injected dependencies"))
public class UserAttendanceService implements IUserAttendanceService {

    private final UserAttendanceMapper userAttendanceMapper;
    private final TenantMemberMapper tenantMemberMapper;

    @Transactional(rollbackFor = Exception.class)
    public Long save(SaveUserAttendanceCommand command) {
        Require.notNull(command, IdentityCode.VALIDATION_ERROR, "出勤命令不能为空");
        Require.notNull(command.getUserId(), IdentityCode.VALIDATION_ERROR, "用户ID不能为空");
        Require.notBlank(command.getAttendanceStatus(), IdentityCode.VALIDATION_ERROR, "出勤状态不能为空");
        Require.notNull(command.getEffectiveFrom(), IdentityCode.VALIDATION_ERROR, "生效开始时间不能为空");
        UserAttendanceStatus status = UserAttendanceStatus.fromCode(command.getAttendanceStatus(), null);
        Require.isTrue(status != null, IdentityCode.VALIDATION_ERROR, "不支持的出勤状态");
        LocalDateTime effectiveFrom = truncateToSecond(command.getEffectiveFrom());
        LocalDateTime effectiveTo = truncateToSecond(command.getEffectiveTo());
        if (effectiveTo != null) {
            Require.isTrue(effectiveTo.isAfter(effectiveFrom),
                    IdentityCode.VALIDATION_ERROR, "生效结束时间必须晚于开始时间");
        }
        String tenantId = MangoContextHolder.tenantId();
        Require.notBlank(tenantId, IdentityCode.VALIDATION_ERROR, "当前租户上下文无效");
        lockActiveMember(tenantId, command.getUserId());
        ensureNoOverlap(tenantId, command.getUserId(), effectiveFrom, effectiveTo, command.getId());
        if (command.getId() != null) {
            int updated = userAttendanceMapper.update(null, new LambdaUpdateWrapper<UserAttendanceEntity>()
                    .eq(UserAttendanceEntity::getId, command.getId())
                    .eq(UserAttendanceEntity::getTenantId, tenantId)
                    .set(UserAttendanceEntity::getUserId, command.getUserId())
                    .set(UserAttendanceEntity::getAttendanceStatus, status.name())
                    .set(UserAttendanceEntity::getEffectiveFrom, effectiveFrom)
                    .set(UserAttendanceEntity::getEffectiveTo, effectiveTo)
                    .set(UserAttendanceEntity::getRemark, command.getRemark()));
            Require.isTrue(updated > 0, IdentityCode.NOT_FOUND, "出勤记录不存在");
            return command.getId();
        }
        UserAttendanceEntity entity = new UserAttendanceEntity();
        entity.setTenantId(tenantId);
        entity.setUserId(command.getUserId());
        entity.setAttendanceStatus(status.name());
        entity.setEffectiveFrom(effectiveFrom);
        entity.setEffectiveTo(effectiveTo);
        entity.setRemark(command.getRemark());
        userAttendanceMapper.insert(entity);
        return entity.getId();
    }

    public UserAttendanceVO current(Long userId) {
        Require.notNull(userId, IdentityCode.VALIDATION_ERROR, "用户ID不能为空");
        UserAttendanceEntity entity = findCurrent(requireTenantId(), userId, nowToSecond());
        return entity == null ? null : toVo(entity);
    }

    @Override
    public List<UserAttendanceVO> currentBatch(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        List<Long> ids = userIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        LocalDateTime now = nowToSecond();
        List<UserAttendanceEntity> entities = userAttendanceMapper.selectList(new LambdaQueryWrapper<UserAttendanceEntity>()
                .eq(UserAttendanceEntity::getTenantId, MangoContextHolder.tenantId())
                .in(UserAttendanceEntity::getUserId, ids)
                .le(UserAttendanceEntity::getEffectiveFrom, now)
                .and(wrapper -> wrapper.isNull(UserAttendanceEntity::getEffectiveTo)
                        .or().gt(UserAttendanceEntity::getEffectiveTo, now))
                .orderByDesc(UserAttendanceEntity::getEffectiveFrom)
                .orderByDesc(UserAttendanceEntity::getId));
        Map<Long, UserAttendanceVO> result = new LinkedHashMap<>();
        for (UserAttendanceEntity entity : entities) {
            result.putIfAbsent(entity.getUserId(), toVo(entity));
        }
        return List.copyOf(result.values());
    }

    public List<UserAttendanceVO> list(Long userId) {
        Require.notNull(userId, IdentityCode.VALIDATION_ERROR, "用户ID不能为空");
        return userAttendanceMapper.selectList(new LambdaQueryWrapper<UserAttendanceEntity>()
                        .eq(UserAttendanceEntity::getTenantId, MangoContextHolder.tenantId())
                        .eq(UserAttendanceEntity::getUserId, userId)
                        .orderByDesc(UserAttendanceEntity::getEffectiveFrom)
                        .orderByDesc(UserAttendanceEntity::getId))
                .stream().map(this::toVo).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Boolean delete(Long id) {
        Require.notNull(id, IdentityCode.VALIDATION_ERROR, "记录ID不能为空");
        int deleted = userAttendanceMapper.delete(new LambdaQueryWrapper<UserAttendanceEntity>()
                .eq(UserAttendanceEntity::getId, id)
                .eq(UserAttendanceEntity::getTenantId, MangoContextHolder.tenantId()));
        Require.isTrue(deleted > 0, IdentityCode.NOT_FOUND, "出勤记录不存在");
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserAttendanceVO clockIn() {
        Long userId = currentUserId();
        String tenantId = requireTenantId();
        lockActiveMember(tenantId, userId);
        LocalDateTime now = nowToSecond();
        UserAttendanceEntity current = findCurrent(tenantId, userId, now);
        if (current != null) {
            UserAttendanceStatus status = UserAttendanceStatus.fromCode(current.getAttendanceStatus(), UserAttendanceStatus.ON_DUTY);
            if (status == UserAttendanceStatus.ON_DUTY) {
                return toVo(current);
            }
            Require.isTrue(status == UserAttendanceStatus.OFF_DUTY, IdentityCode.VALIDATION_ERROR,
                    "当前出勤状态为" + status.getLabel() + "，无法自助上岗");
            closeCurrent(tenantId, current, now);
        }
        UserAttendanceEntity entity = new UserAttendanceEntity();
        entity.setTenantId(tenantId);
        entity.setUserId(userId);
        entity.setAttendanceStatus(UserAttendanceStatus.ON_DUTY.name());
        entity.setEffectiveFrom(now);
        userAttendanceMapper.insert(entity);
        return toVo(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserAttendanceVO clockOut() {
        Long userId = currentUserId();
        String tenantId = requireTenantId();
        lockActiveMember(tenantId, userId);
        LocalDateTime now = nowToSecond();
        UserAttendanceEntity current = findCurrent(tenantId, userId, now);
        if (current != null) {
            UserAttendanceStatus status = UserAttendanceStatus.fromCode(current.getAttendanceStatus(), UserAttendanceStatus.ON_DUTY);
            if (status == UserAttendanceStatus.OFF_DUTY) {
                return toVo(current);
            }
            Require.isTrue(status == UserAttendanceStatus.ON_DUTY, IdentityCode.VALIDATION_ERROR,
                    "当前出勤状态为" + status.getLabel() + "，无法自助下岗");
            closeCurrent(tenantId, current, now);
        }
        UserAttendanceEntity entity = new UserAttendanceEntity();
        entity.setTenantId(tenantId);
        entity.setUserId(userId);
        entity.setAttendanceStatus(UserAttendanceStatus.OFF_DUTY.name());
        entity.setEffectiveFrom(now);
        userAttendanceMapper.insert(entity);
        return toVo(entity);
    }

    @Override
    public UserAttendanceVO myCurrent() {
        return current(currentUserId());
    }

    /**
     * 查询指定日期的出勤区间记录；没有记录时由调用方按默认正常上班处理。
     */
    @Override
    public UserAttendanceDailyVO myDaily(LocalDate date) {
        return dailyForUser(requireTenantId(), currentUserId(), date);
    }

    /**
     * 查询租户指定日期的出勤区间记录；没有记录不代表不在岗。
     */
    @Override
    public UserAttendanceDailyVO daily(LocalDate date) {
        return dailyForUser(requireTenantId(), null, date);
    }

    private void lockActiveMember(String tenantId, Long userId) {
        TenantMemberEntity member = tenantMemberMapper.selectOne(new LambdaQueryWrapper<TenantMemberEntity>()
                .eq(TenantMemberEntity::getTenantId, tenantId)
                .eq(TenantMemberEntity::getUserId, userId)
                .eq(TenantMemberEntity::getStatus, 1)
                .isNull(TenantMemberEntity::getLeftAt)
                .last("limit 1 for update"));
        Require.isTrue(member != null, IdentityCode.VALIDATION_ERROR, "用户不是当前租户启用成员");
    }

    private void ensureNoOverlap(String tenantId, Long userId, LocalDateTime from, LocalDateTime to, Long excludeId) {
        LambdaQueryWrapper<UserAttendanceEntity> query = new LambdaQueryWrapper<UserAttendanceEntity>()
                .eq(UserAttendanceEntity::getTenantId, tenantId)
                .eq(UserAttendanceEntity::getUserId, userId)
                .lt(to != null, UserAttendanceEntity::getEffectiveFrom, to)
                .and(wrapper -> wrapper.isNull(UserAttendanceEntity::getEffectiveTo)
                        .or().gt(UserAttendanceEntity::getEffectiveTo, from));
        if (excludeId != null) {
            query.ne(UserAttendanceEntity::getId, excludeId);
        }
        Long overlap = userAttendanceMapper.selectCount(query);
        Require.isTrue(overlap == null || overlap == 0, IdentityCode.VALIDATION_ERROR,
                "该用户在此时间范围内已有出勤记录");
    }

    private UserAttendanceEntity findCurrent(String tenantId, Long userId, LocalDateTime at) {
        return userAttendanceMapper.selectOne(new LambdaQueryWrapper<UserAttendanceEntity>()
                .eq(UserAttendanceEntity::getTenantId, tenantId)
                .eq(UserAttendanceEntity::getUserId, userId)
                .le(UserAttendanceEntity::getEffectiveFrom, at)
                .and(wrapper -> wrapper.isNull(UserAttendanceEntity::getEffectiveTo)
                        .or().gt(UserAttendanceEntity::getEffectiveTo, at))
                .orderByDesc(UserAttendanceEntity::getEffectiveFrom)
                .orderByDesc(UserAttendanceEntity::getId)
                .last("limit 1"));
    }

    private void closeCurrent(String tenantId, UserAttendanceEntity current, LocalDateTime at) {
        int updated = userAttendanceMapper.update(null, new LambdaUpdateWrapper<UserAttendanceEntity>()
                .eq(UserAttendanceEntity::getId, current.getId())
                .eq(UserAttendanceEntity::getTenantId, tenantId)
                .set(UserAttendanceEntity::getEffectiveTo, at));
        Require.isTrue(updated > 0, IdentityCode.NOT_FOUND, "出勤记录不存在");
    }

    private UserAttendanceDailyVO dailyForUser(String tenantId, Long userId, LocalDate date) {
        LocalDate targetDate = date == null ? LocalDate.now() : date;
        LocalDateTime dayStart = targetDate.atStartOfDay();
        LocalDateTime dayEnd = dayStart.plusDays(1);
        LambdaQueryWrapper<UserAttendanceEntity> query = new LambdaQueryWrapper<UserAttendanceEntity>()
                .eq(UserAttendanceEntity::getTenantId, tenantId)
                .lt(UserAttendanceEntity::getEffectiveFrom, dayEnd)
                .and(wrapper -> wrapper.isNull(UserAttendanceEntity::getEffectiveTo)
                        .or().gt(UserAttendanceEntity::getEffectiveTo, dayStart))
                .orderByAsc(UserAttendanceEntity::getUserId)
                .orderByAsc(UserAttendanceEntity::getEffectiveFrom)
                .orderByAsc(UserAttendanceEntity::getId);
        if (userId != null) {
            query.eq(UserAttendanceEntity::getUserId, userId);
        }
        List<UserAttendanceEntity> entities = userAttendanceMapper.selectList(query);
        List<Long> memberIds = entities.stream()
                .map(UserAttendanceEntity::getUserId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, String> displayNames = new HashMap<>();
        if (!memberIds.isEmpty()) {
            tenantMemberMapper.selectList(new LambdaQueryWrapper<TenantMemberEntity>()
                            .eq(TenantMemberEntity::getTenantId, tenantId)
                            .in(TenantMemberEntity::getUserId, memberIds))
                    .forEach(member -> displayNames.putIfAbsent(member.getUserId(), member.getDisplayName()));
        }
        LocalDateTime now = nowToSecond();
        List<UserAttendanceDailyItemVO> items = new ArrayList<>(entities.size());
        for (UserAttendanceEntity entity : entities) {
            UserAttendanceStatus status = UserAttendanceStatus.fromCode(entity.getAttendanceStatus(), UserAttendanceStatus.ON_DUTY);
            LocalDateTime start = entity.getEffectiveFrom().isBefore(dayStart) ? dayStart : entity.getEffectiveFrom();
            LocalDateTime end;
            if (entity.getEffectiveTo() != null) {
                end = entity.getEffectiveTo().isAfter(dayEnd) ? dayEnd : entity.getEffectiveTo();
            } else if (now.isBefore(dayEnd)) {
                end = now.isBefore(start) ? start : now;
            } else {
                end = dayEnd;
            }
            if (end.isBefore(start)) {
                end = start;
            }
            UserAttendanceDailyItemVO item = new UserAttendanceDailyItemVO();
            item.setId(entity.getId());
            item.setUserId(entity.getUserId());
            item.setDisplayName(displayNames.get(entity.getUserId()));
            item.setAttendanceStatus(status.name());
            item.setAttendanceStatusLabel(status.getLabel());
            item.setEffectiveFrom(start);
            item.setEffectiveTo(end);
            item.setOnDuty(status.isOnDuty());
            item.setDurationMinutes(Math.max(0, Duration.between(start, end).toMinutes()));
            item.setOngoing(entity.getEffectiveTo() == null && !now.isAfter(dayEnd));
            items.add(item);
        }
        UserAttendanceDailyVO result = new UserAttendanceDailyVO();
        result.setDate(targetDate);
        result.setItems(items);
        return result;
    }

    private LocalDateTime nowToSecond() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    }

    private LocalDateTime truncateToSecond(LocalDateTime value) {
        return value == null ? null : value.truncatedTo(ChronoUnit.SECONDS);
    }

    private String requireTenantId() {
        String tenantId = MangoContextHolder.tenantId();
        Require.notBlank(tenantId, IdentityCode.VALIDATION_ERROR, "当前租户上下文无效");
        return tenantId;
    }

    private Long currentUserId() {
        Long userId = MangoContextHolder.userId();
        Require.notNull(userId, IdentityCode.VALIDATION_ERROR, "当前用户上下文无效");
        return userId;
    }

    private UserAttendanceVO toVo(UserAttendanceEntity entity) {
        UserAttendanceVO vo = new UserAttendanceVO();
        vo.setId(entity.getId());
        vo.setUserId(entity.getUserId());
        vo.setAttendanceStatus(entity.getAttendanceStatus());
        UserAttendanceStatus status = UserAttendanceStatus.fromCode(entity.getAttendanceStatus(), UserAttendanceStatus.ON_DUTY);
        vo.setAttendanceStatusLabel(status.getLabel());
        vo.setEffectiveFrom(entity.getEffectiveFrom());
        vo.setEffectiveTo(entity.getEffectiveTo());
        vo.setRemark(entity.getRemark());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        return vo;
    }
}
