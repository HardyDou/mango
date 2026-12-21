package io.mango.identity.core.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.mango.common.result.Require;
import io.mango.identity.api.command.SaveUserAttendanceCommand;
import io.mango.identity.api.enums.IdentityCode;
import io.mango.identity.api.enums.UserAttendanceStatus;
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
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Collection;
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
        if (command.getEffectiveTo() != null) {
            Require.isTrue(command.getEffectiveTo().isAfter(command.getEffectiveFrom()),
                    IdentityCode.VALIDATION_ERROR, "生效结束时间必须晚于开始时间");
        }
        String tenantId = MangoContextHolder.tenantId();
        Require.notBlank(tenantId, IdentityCode.VALIDATION_ERROR, "当前租户上下文无效");
        Long memberCount = tenantMemberMapper.selectCount(new LambdaQueryWrapper<TenantMemberEntity>()
                .eq(TenantMemberEntity::getTenantId, tenantId)
                .eq(TenantMemberEntity::getUserId, command.getUserId())
                .eq(TenantMemberEntity::getStatus, 1)
                .isNull(TenantMemberEntity::getLeftAt));
        Require.isTrue(memberCount != null && memberCount > 0, IdentityCode.VALIDATION_ERROR, "用户不是当前租户启用成员");
        if (command.getId() != null) {
            int updated = userAttendanceMapper.update(null, new LambdaUpdateWrapper<UserAttendanceEntity>()
                    .eq(UserAttendanceEntity::getId, command.getId())
                    .eq(UserAttendanceEntity::getTenantId, tenantId)
                    .set(UserAttendanceEntity::getUserId, command.getUserId())
                    .set(UserAttendanceEntity::getAttendanceStatus, status.name())
                    .set(UserAttendanceEntity::getEffectiveFrom, command.getEffectiveFrom())
                    .set(UserAttendanceEntity::getEffectiveTo, command.getEffectiveTo())
                    .set(UserAttendanceEntity::getRemark, command.getRemark()));
            Require.isTrue(updated > 0, IdentityCode.NOT_FOUND, "出勤记录不存在");
            return command.getId();
        }
        UserAttendanceEntity entity = new UserAttendanceEntity();
        entity.setTenantId(tenantId);
        entity.setUserId(command.getUserId());
        entity.setAttendanceStatus(status.name());
        entity.setEffectiveFrom(command.getEffectiveFrom());
        entity.setEffectiveTo(command.getEffectiveTo());
        entity.setRemark(command.getRemark());
        userAttendanceMapper.insert(entity);
        return entity.getId();
    }

    public UserAttendanceVO current(Long userId) {
        Require.notNull(userId, IdentityCode.VALIDATION_ERROR, "用户ID不能为空");
        LocalDateTime now = LocalDateTime.now();
        UserAttendanceEntity entity = userAttendanceMapper.selectOne(new LambdaQueryWrapper<UserAttendanceEntity>()
                .eq(UserAttendanceEntity::getTenantId, MangoContextHolder.tenantId())
                .eq(UserAttendanceEntity::getUserId, userId)
                .le(UserAttendanceEntity::getEffectiveFrom, now)
                .and(wrapper -> wrapper.isNull(UserAttendanceEntity::getEffectiveTo)
                        .or().gt(UserAttendanceEntity::getEffectiveTo, now))
                .orderByDesc(UserAttendanceEntity::getEffectiveFrom)
                .orderByDesc(UserAttendanceEntity::getId)
                .last("limit 1"));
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
        LocalDateTime now = LocalDateTime.now();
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
