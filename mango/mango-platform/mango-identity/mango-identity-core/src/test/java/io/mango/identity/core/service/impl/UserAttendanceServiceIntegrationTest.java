package io.mango.identity.core.service.impl;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import io.mango.identity.api.command.SaveUserAttendanceCommand;
import io.mango.identity.api.vo.UserAttendanceDailyVO;
import io.mango.identity.api.vo.UserAttendanceVO;
import io.mango.identity.core.mapper.UserAttendanceMapper;
import io.mango.identity.core.service.IUserAttendanceService;
import io.mango.infra.context.api.MangoContextHolder;
import io.mango.infra.context.api.MangoContextSnapshot;
import io.mango.infra.persistence.starter.PersistenceAuditAutoConfiguration;
import io.mango.infra.persistence.starter.PersistenceMybatisPlusAutoConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = {
        DataSourceAutoConfiguration.class,
        JdbcTemplateAutoConfiguration.class,
        DataSourceTransactionManagerAutoConfiguration.class,
        TransactionAutoConfiguration.class,
        MybatisPlusAutoConfiguration.class,
        PersistenceMybatisPlusAutoConfiguration.class,
        PersistenceAuditAutoConfiguration.class,
        UserAttendanceServiceIntegrationTest.TestConfig.class
})
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:user_attendance_service;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.flyway.enabled=false",
        "mango.persistence.mybatis-plus.tenant.enabled=false"
})
class UserAttendanceServiceIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private IUserAttendanceService service;

    @BeforeEach
    void setUp() {
        MangoContextHolder.set(MangoContextSnapshot.empty()
                .withSecurity(1001L, 1L, "1", "it-user", "USER", "ORG", 1L, "internal-admin"));
        recreateSchema();
        jdbcTemplate.update("""
                insert into tenant_member
                    (id, tenant_id, user_id, member_no, display_name, member_type, status)
                values (1, 1, 1001, 'M1001', '同秒测试', 'EMPLOYEE', 1)
                """);
    }

    @AfterEach
    void tearDown() {
        MangoContextHolder.clear();
    }

    @Test
    void sameSecondClockInIsVisibleToMyCurrentAndSecondClockInIsIdempotent() {
        UserAttendanceVO first = service.clockIn();
        assertThat(first.getEffectiveFrom().getNano()).isZero();

        UserAttendanceVO current = service.myCurrent();
        assertThat(current).isNotNull();
        assertThat(current.getId()).isEqualTo(first.getId());
        assertThat(current.getAttendanceStatus()).isEqualTo("ON_DUTY");
        assertThat(service.current(1001L).getId()).isEqualTo(first.getId());
        assertThat(service.currentBatch(List.of(1001L))).singleElement()
                .returns(first.getId(), UserAttendanceVO::getId);
        UserAttendanceDailyVO daily = service.myDaily(LocalDate.now());
        assertThat(daily.getItems()).singleElement()
                .returns(first.getId(), item -> item.getId());
        assertThat(daily.getItems().get(0).getEffectiveFrom().getNano()).isZero();
        assertThat(daily.getItems().get(0).getEffectiveTo().getNano()).isZero();

        UserAttendanceVO second = service.clockIn();
        assertThat(second.getId()).isEqualTo(first.getId());
        assertThat(openRecordCount()).isEqualTo(1);
        assertThat(rowCount()).isEqualTo(1);
        assertStoredTimesHaveWholeSeconds();
    }

    @Test
    void saveTruncatesSubSecondBoundsBeforeWriting() {
        LocalDateTime from = LocalDateTime.now().plusHours(2).withNano(987_654_000);
        LocalDateTime to = from.plusHours(1).withNano(123_456_000);
        SaveUserAttendanceCommand command = new SaveUserAttendanceCommand();
        command.setUserId(1001L);
        command.setAttendanceStatus("LEAVE");
        command.setEffectiveFrom(from);
        command.setEffectiveTo(to);

        Long id = service.save(command);

        assertThat(id).isNotNull();
        List<LocalDateTime> times = jdbcTemplate.query(
                "select effective_from, effective_to from identity_user_attendance where id = ?",
                (rs, rowNum) -> List.of(
                        rs.getTimestamp("effective_from").toLocalDateTime(),
                        rs.getTimestamp("effective_to").toLocalDateTime()),
                id).get(0);
        assertThat(times).containsExactly(from.truncatedTo(java.time.temporal.ChronoUnit.SECONDS),
                to.truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
        assertThat(times).allSatisfy(time -> assertThat(time.getNano()).isZero());
    }

    @Test
    void sameSecondClockOutThenClockInKeepsSingleOpenRecordAndTruncatedBoundaries() {
        UserAttendanceVO onDuty = service.clockIn();
        UserAttendanceVO offDuty = service.clockOut();
        UserAttendanceVO backOnDuty = service.clockIn();

        assertThat(offDuty.getAttendanceStatus()).isEqualTo("OFF_DUTY");
        assertThat(backOnDuty.getAttendanceStatus()).isEqualTo("ON_DUTY");
        assertThat(backOnDuty.getId()).isNotEqualTo(onDuty.getId());
        assertThat(service.myCurrent().getId()).isEqualTo(backOnDuty.getId());
        assertThat(rowCount()).isEqualTo(3);
        assertThat(openRecordCount()).isEqualTo(1);
        assertStoredTimesHaveWholeSeconds();
    }

    @Test
    void concurrentClockInsForSameUserKeepSingleOpenRecord() throws Exception {
        int threadCount = 4;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<UserAttendanceVO>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threadCount; i++) {
                futures.add(executor.submit(() -> {
                    MangoContextHolder.set(MangoContextSnapshot.empty()
                            .withSecurity(1001L, 1L, "1", "it-user", "USER", "ORG", 1L, "internal-admin"));
                    ready.countDown();
                    assertThat(start.await(5, TimeUnit.SECONDS)).isTrue();
                    return service.clockIn();
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            Set<Long> ids = new HashSet<>();
            for (Future<UserAttendanceVO> future : futures) {
                ids.add(future.get(10, TimeUnit.SECONDS).getId());
            }
            assertThat(ids).hasSize(1);
            assertThat(rowCount()).isEqualTo(1);
            assertThat(openRecordCount()).isEqualTo(1);
            assertStoredTimesHaveWholeSeconds();
        } finally {
            executor.shutdownNow();
        }
    }

    private void assertStoredTimesHaveWholeSeconds() {
        List<LocalDateTime> times = new ArrayList<>();
        jdbcTemplate.query("select effective_from, effective_to from identity_user_attendance", rs -> {
            times.add(rs.getTimestamp("effective_from").toLocalDateTime());
            Timestamp to = rs.getTimestamp("effective_to");
            if (to != null) {
                times.add(to.toLocalDateTime());
            }
        });
        assertThat(times).isNotEmpty().allSatisfy(time -> assertThat(time.getNano()).isZero());
    }

    private int rowCount() {
        return jdbcTemplate.queryForObject("select count(*) from identity_user_attendance", Integer.class);
    }

    private int openRecordCount() {
        return jdbcTemplate.queryForObject(
                "select count(*) from identity_user_attendance where effective_to is null", Integer.class);
    }

    private void recreateSchema() {
        jdbcTemplate.execute("drop table if exists identity_user_attendance");
        jdbcTemplate.execute("drop table if exists tenant_member");
        jdbcTemplate.execute("""
                create table tenant_member (
                    id bigint primary key,
                    tenant_id bigint not null,
                    org_id bigint,
                    user_id bigint not null,
                    member_no varchar(64),
                    display_name varchar(100) not null,
                    member_type varchar(32) not null default 'EMPLOYEE',
                    status tinyint not null default 1,
                    primary_org_id bigint,
                    primary_post_id bigint,
                    joined_at datetime not null default current_timestamp,
                    left_at datetime,
                    remark varchar(500),
                    created_by bigint,
                    created_at datetime not null default current_timestamp,
                    updated_by bigint,
                    updated_at datetime not null default current_timestamp
                )
                """);
        jdbcTemplate.execute("""
                create table identity_user_attendance (
                    id bigint primary key,
                    tenant_id bigint not null,
                    org_id bigint,
                    user_id bigint not null,
                    attendance_status varchar(32) not null,
                    effective_from datetime not null,
                    effective_to datetime,
                    remark varchar(255),
                    open_record_flag tinyint generated always as (
                        case when effective_to is null then 1 else null end
                    ),
                    created_by bigint,
                    created_at datetime not null default current_timestamp,
                    updated_by bigint,
                    updated_at datetime not null default current_timestamp,
                    unique key uk_identity_user_attendance_open (tenant_id, user_id, open_record_flag)
                )
                """);
    }

    @Configuration
    @MapperScan(basePackageClasses = UserAttendanceMapper.class)
    @Import(UserAttendanceService.class)
    static class TestConfig {
    }
}
