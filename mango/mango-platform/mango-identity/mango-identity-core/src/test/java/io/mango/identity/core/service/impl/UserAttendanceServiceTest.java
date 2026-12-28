package io.mango.identity.core.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import io.mango.common.exception.BizException;
import io.mango.identity.api.command.SaveUserAttendanceCommand;
import io.mango.identity.api.vo.UserAttendanceDailyVO;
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

import java.time.LocalDate;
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
        TenantMemberEntity member = new TenantMemberEntity();
        member.setUserId(1L);
        member.setDisplayName("admin");
        when(tenantMemberMapper.selectOne(any())).thenReturn(member);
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

        when(tenantMemberMapper.selectOne(any())).thenReturn(null);
        SaveUserAttendanceCommand nonMember = command(1001L, "LEAVE", now, null);
        BizException memberError = catchThrowableOfType(() -> service.save(nonMember), BizException.class);
        assertThat(memberError.getMessage()).contains("不是当前租户启用成员");
    }

    @Test
    void saveRejectsOverlappingRecordWithSameUser() {
        when(attendanceMapper.selectCount(any())).thenReturn(1L);
        SaveUserAttendanceCommand command = command(1001L, "LEAVE", LocalDateTime.now().minusHours(1), null);

        BizException error = catchThrowableOfType(() -> service.save(command), BizException.class);

        assertThat(error.getMessage()).contains("已有出勤记录");
        org.mockito.Mockito.verify(attendanceMapper).selectCount(any());
        org.mockito.Mockito.verify(attendanceMapper, org.mockito.Mockito.never()).insert(any(UserAttendanceEntity.class));
    }

    @Test
    void saveUpdateExcludesCurrentRecordFromOverlapCheck() {
        when(attendanceMapper.selectCount(any())).thenReturn(0L);
        when(attendanceMapper.update(any(), any())).thenReturn(1);
        SaveUserAttendanceCommand command = command(1001L, "LEAVE", LocalDateTime.now().minusHours(1), null);
        command.setId(99L);

        assertThat(service.save(command)).isEqualTo(99L);
        org.mockito.Mockito.verify(attendanceMapper).selectCount(any());
    }

    @Test
    void clockOperationsLockActiveMemberBeforeReadingCurrentRecord() {
        UserAttendanceEntity onDuty = new UserAttendanceEntity();
        onDuty.setId(20L);
        onDuty.setUserId(1L);
        onDuty.setAttendanceStatus("ON_DUTY");
        when(attendanceMapper.selectOne(any())).thenReturn(onDuty);

        service.clockIn();

        org.mockito.Mockito.verify(tenantMemberMapper).selectOne(any());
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

    @Test
    void clockInClosesOffDutyAndCreatesOnDutyForCurrentUser() {
        UserAttendanceEntity offDuty = new UserAttendanceEntity();
        offDuty.setId(9L);
        offDuty.setUserId(1L);
        offDuty.setAttendanceStatus("OFF_DUTY");
        offDuty.setEffectiveFrom(LocalDateTime.now().minusHours(2));
        when(attendanceMapper.selectOne(any())).thenReturn(offDuty);
        when(attendanceMapper.update(any(), any())).thenReturn(1);
        when(attendanceMapper.insert(any(UserAttendanceEntity.class))).thenAnswer(invocation -> {
            UserAttendanceEntity entity = invocation.getArgument(0);
            entity.setId(10L);
            return 1;
        });

        UserAttendanceVO result = service.clockIn();

        assertThat(result.getAttendanceStatus()).isEqualTo("ON_DUTY");
        assertThat(result.getAttendanceStatusLabel()).isEqualTo("正常上班");
        assertThat(result.getId()).isEqualTo(10L);
        UserAttendanceEntity inserted = captureInsert();
        assertThat(inserted.getTenantId()).isEqualTo("1");
        assertThat(inserted.getUserId()).isEqualTo(1L);
        assertThat(inserted.getAttendanceStatus()).isEqualTo("ON_DUTY");
        assertThat(inserted.getEffectiveFrom()).isNotNull();
    }

    @Test
    void clockOutClosesOnDutyAndCreatesOffDuty() {
        UserAttendanceEntity onDuty = new UserAttendanceEntity();
        onDuty.setId(11L);
        onDuty.setUserId(1L);
        onDuty.setAttendanceStatus("ON_DUTY");
        onDuty.setEffectiveFrom(LocalDateTime.now().minusHours(1));
        when(attendanceMapper.selectOne(any())).thenReturn(onDuty);
        when(attendanceMapper.update(any(), any())).thenReturn(1);
        when(attendanceMapper.insert(any(UserAttendanceEntity.class))).thenAnswer(invocation -> {
            UserAttendanceEntity entity = invocation.getArgument(0);
            entity.setId(12L);
            return 1;
        });

        UserAttendanceVO result = service.clockOut();

        assertThat(result.getAttendanceStatus()).isEqualTo("OFF_DUTY");
        assertThat(result.getAttendanceStatusLabel()).isEqualTo("不在岗");
        UserAttendanceEntity inserted = captureInsert();
        assertThat(inserted.getTenantId()).isEqualTo("1");
        assertThat(inserted.getUserId()).isEqualTo(1L);
        assertThat(inserted.getAttendanceStatus()).isEqualTo("OFF_DUTY");
        org.mockito.Mockito.verify(attendanceMapper).update(any(), any());
    }

    @Test
    void clockInIsIdempotentAndDoesNotOverrideLeave() {
        UserAttendanceEntity onDuty = new UserAttendanceEntity();
        onDuty.setId(13L);
        onDuty.setUserId(1L);
        onDuty.setAttendanceStatus("ON_DUTY");
        when(attendanceMapper.selectOne(any())).thenReturn(onDuty);
        assertThat(service.clockIn().getId()).isEqualTo(13L);
        org.mockito.Mockito.verify(attendanceMapper, org.mockito.Mockito.never()).insert(any(UserAttendanceEntity.class));
        org.mockito.Mockito.verify(attendanceMapper, org.mockito.Mockito.never()).update(any(), any());

        UserAttendanceEntity leave = new UserAttendanceEntity();
        leave.setId(14L);
        leave.setUserId(1L);
        leave.setAttendanceStatus("LEAVE");
        when(attendanceMapper.selectOne(any())).thenReturn(leave);
        BizException error = catchThrowableOfType(() -> service.clockIn(), BizException.class);
        assertThat(error.getMessage()).contains("请假");
        org.mockito.Mockito.verify(attendanceMapper, org.mockito.Mockito.never()).insert(any(UserAttendanceEntity.class));
    }

    @Test
    void clockOutIsIdempotentForOffDuty() {
        UserAttendanceEntity offDuty = new UserAttendanceEntity();
        offDuty.setId(15L);
        offDuty.setUserId(1L);
        offDuty.setAttendanceStatus("OFF_DUTY");
        when(attendanceMapper.selectOne(any())).thenReturn(offDuty);

        assertThat(service.clockOut().getId()).isEqualTo(15L);
        org.mockito.Mockito.verify(attendanceMapper, org.mockito.Mockito.never()).insert(any(UserAttendanceEntity.class));
        org.mockito.Mockito.verify(attendanceMapper, org.mockito.Mockito.never()).update(any(), any());
    }

    @Test
    void dailyLogClipsIntervalsToRequestedDayAndEnrichesDisplayName() {
        LocalDate date = LocalDate.of(2025, 1, 2);
        UserAttendanceEntity duty = new UserAttendanceEntity();
        duty.setId(1L);
        duty.setUserId(1001L);
        duty.setAttendanceStatus("ON_DUTY");
        duty.setEffectiveFrom(LocalDateTime.of(2025, 1, 1, 22, 0));
        duty.setEffectiveTo(LocalDateTime.of(2025, 1, 2, 10, 30));
        UserAttendanceEntity leave = new UserAttendanceEntity();
        leave.setId(2L);
        leave.setUserId(1002L);
        leave.setAttendanceStatus("LEAVE");
        leave.setEffectiveFrom(LocalDateTime.of(2025, 1, 2, 12, 0));
        when(attendanceMapper.selectList(any())).thenReturn(List.of(duty, leave));
        TenantMemberEntity dutyMember = new TenantMemberEntity();
        dutyMember.setUserId(1001L);
        dutyMember.setDisplayName("张三");
        TenantMemberEntity leaveMember = new TenantMemberEntity();
        leaveMember.setUserId(1002L);
        leaveMember.setDisplayName("李四");
        when(tenantMemberMapper.selectList(any())).thenReturn(List.of(dutyMember, leaveMember));

        UserAttendanceDailyVO result = service.daily(date);

        assertThat(result.getDate()).isEqualTo(date);
        assertThat(result.getItems()).hasSize(2);
        assertThat(result.getItems().get(0).getDisplayName()).isEqualTo("张三");
        assertThat(result.getItems().get(0).getEffectiveFrom()).isEqualTo(LocalDateTime.of(2025, 1, 2, 0, 0));
        assertThat(result.getItems().get(0).getEffectiveTo()).isEqualTo(LocalDateTime.of(2025, 1, 2, 10, 30));
        assertThat(result.getItems().get(0).getDurationMinutes()).isEqualTo(630);
        assertThat(result.getItems().get(0).getOnDuty()).isTrue();
        assertThat(result.getItems().get(1).getDisplayName()).isEqualTo("李四");
        assertThat(result.getItems().get(1).getDurationMinutes()).isEqualTo(720);
        assertThat(result.getItems().get(1).getOnDuty()).isFalse();
        assertThat(result.getItems().get(1).getOngoing()).isFalse();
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
