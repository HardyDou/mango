package io.mango.identity.core.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import io.mango.common.exception.BizException;
import io.mango.identity.api.command.SaveUserAttendanceCommand;
import io.mango.identity.api.vo.UserAttendanceVO;
import io.mango.identity.core.entity.TenantMemberEntity;
import io.mango.identity.core.entity.UserAttendanceEntity;
import io.mango.identity.core.mapper.TenantMemberMapper;
import io.mango.identity.core.mapper.UserAttendanceMapper;
import io.mango.infra.context.api.MangoContextHolder;
import io.mango.infra.context.api.MangoContextSnapshot;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserAttendanceServiceTest {

    private UserAttendanceMapper attendanceMapper;
    private TenantMemberMapper tenantMemberMapper;
    private UserAttendanceService service;

    @BeforeEach
    void setUp() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, ""), UserAttendanceEntity.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, ""), TenantMemberEntity.class);
        attendanceMapper = mock(UserAttendanceMapper.class);
        tenantMemberMapper = mock(TenantMemberMapper.class);
        service = new UserAttendanceService(attendanceMapper, tenantMemberMapper);
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1L, 1L, "1", "admin", "USER", "ORG", 1L, "admin"));
        when(tenantMemberMapper.selectCount(any())).thenReturn(1L);
    }

    @AfterEach
    void tearDown() {
        MangoContextHolder.clear();
    }

    @Test
    void saveTrimsAndNormalizesStatusAndReturnsInsertedId() {
        LocalDateTime from = LocalDateTime.now().minusHours(1);
        when(attendanceMapper.insert(any(UserAttendanceEntity.class))).thenAnswer(invocation -> {
            UserAttendanceEntity entity = invocation.getArgument(0);
            entity.setId(11L);
            return 1;
        });
        SaveUserAttendanceCommand command = command(1001L, " leave ", from, null);

        assertThat(service.save(command)).isEqualTo(11L);

        UserAttendanceEntity saved = captureInsert();
        assertThat(saved.getTenantId()).isEqualTo("1");
        assertThat(saved.getAttendanceStatus()).isEqualTo("LEAVE");
    }

    @Test
    void saveRejectsUnknownStatusAndInvalidRange() {
        SaveUserAttendanceCommand unknown = command(1001L, "SLEEPING", LocalDateTime.now(), null);
        BizException statusError = catchThrowableOfType(() -> service.save(unknown), BizException.class);
        assertThat(statusError.getMessage()).contains("不支持的出勤状态");

        LocalDateTime now = LocalDateTime.now();
        SaveUserAttendanceCommand reversed = command(1001L, "LEAVE", now, now.minusMinutes(1));
        BizException rangeError = catchThrowableOfType(() -> service.save(reversed), BizException.class);
        assertThat(rangeError.getMessage()).contains("结束时间必须晚于开始时间");

        when(tenantMemberMapper.selectCount(any())).thenReturn(0L);
        SaveUserAttendanceCommand nonMember = command(1001L, "LEAVE", now, null);
        BizException memberError = catchThrowableOfType(() -> service.save(nonMember), BizException.class);
        assertThat(memberError.getMessage()).contains("不是当前租户启用成员");
    }

    @Test
    void saveUpdateReportsMissingRecord() {
        when(attendanceMapper.update(any(), any())).thenReturn(0);
        SaveUserAttendanceCommand command = command(1001L, "VACATION", LocalDateTime.now(), null);
        command.setId(99L);

        BizException error = catchThrowableOfType(() -> service.save(command), BizException.class);
        assertThat(error.getMessage()).contains("出勤记录不存在");
    }

    @Test
    void currentMapsLabelAndReturnsNullWhenAbsent() {
        UserAttendanceEntity entity = new UserAttendanceEntity();
        entity.setId(7L);
        entity.setUserId(1001L);
        entity.setAttendanceStatus("BUSINESS_TRIP");
        entity.setEffectiveFrom(LocalDateTime.now().minusHours(2));
        when(attendanceMapper.selectOne(any())).thenReturn(entity);

        UserAttendanceVO current = service.current(1001L);

        assertThat(current.getAttendanceStatus()).isEqualTo("BUSINESS_TRIP");
        assertThat(current.getAttendanceStatusLabel()).isEqualTo("出差");

        when(attendanceMapper.selectOne(any())).thenReturn(null);
        assertThat(service.current(1001L)).isNull();
    }

    @Test
    void currentBatchKeepsLatestEffectiveRecordPerUser() {
        UserAttendanceEntity older = new UserAttendanceEntity();
        older.setId(1L);
        older.setUserId(1001L);
        older.setAttendanceStatus("ON_DUTY");
        older.setEffectiveFrom(LocalDateTime.now().minusDays(2));
        UserAttendanceEntity latest = new UserAttendanceEntity();
        latest.setId(2L);
        latest.setUserId(1001L);
        latest.setAttendanceStatus("LEAVE");
        latest.setEffectiveFrom(LocalDateTime.now().minusHours(1));
        UserAttendanceEntity other = new UserAttendanceEntity();
        other.setId(3L);
        other.setUserId(1002L);
        other.setAttendanceStatus("BUSINESS_TRIP");
        other.setEffectiveFrom(LocalDateTime.now().minusHours(1));
        when(attendanceMapper.selectList(any())).thenReturn(List.of(latest, older, other));

        List<UserAttendanceVO> result = service.currentBatch(List.of(1001L, 1002L));

        assertThat(result).extracting(UserAttendanceVO::getUserId).containsExactly(1001L, 1002L);
        assertThat(result.get(0).getAttendanceStatus()).isEqualTo("LEAVE");
        assertThat(result.get(1).getAttendanceStatusLabel()).isEqualTo("出差");
        assertThat(service.currentBatch(List.of())).isEmpty();
    }

    @Test
    void listAndDeleteDelegateWithTenantScope() {
        UserAttendanceEntity entity = new UserAttendanceEntity();
        entity.setId(7L);
        entity.setUserId(1001L);
        entity.setAttendanceStatus("ON_DUTY");
        when(attendanceMapper.selectList(any())).thenReturn(List.of(entity));
        when(attendanceMapper.delete(any())).thenReturn(1);

        assertThat(service.list(1001L)).singleElement()
                .returns("正常上班", UserAttendanceVO::getAttendanceStatusLabel);
        assertThat(service.delete(7L)).isTrue();
    }

    private SaveUserAttendanceCommand command(Long userId, String status, LocalDateTime from, LocalDateTime to) {
        SaveUserAttendanceCommand command = new SaveUserAttendanceCommand();
        command.setUserId(userId);
        command.setAttendanceStatus(status);
        command.setEffectiveFrom(from);
        command.setEffectiveTo(to);
        return command;
    }

    private UserAttendanceEntity captureInsert() {
        org.mockito.ArgumentCaptor<UserAttendanceEntity> captor =
                org.mockito.ArgumentCaptor.forClass(UserAttendanceEntity.class);
        org.mockito.Mockito.verify(attendanceMapper).insert(captor.capture());
        return captor.getValue();
    }
}
