package io.mango.calendar.core.remote;

import io.mango.calendar.api.command.ImportCalendarDaysCommand;
import io.mango.calendar.api.command.InitCalendarYearCommand;
import io.mango.calendar.core.model.CalendarRemoteYearInit;
import io.mango.calendar.core.model.CalendarRemoteYearRef;
import io.mango.calendar.core.entity.CalendarEntity;
import io.mango.calendar.core.mapper.CalendarDayMapper;
import io.mango.calendar.core.mapper.CalendarMapper;
import io.mango.calendar.core.service.ICalendarAdminService;
import io.mango.calendar.core.service.ICalendarRemoteYearService;
import io.mango.infra.context.api.MangoContextHolder;
import io.mango.infra.context.api.MangoContextSnapshot;
import io.mango.common.result.Require;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

import static io.mango.calendar.api.enums.CalendarCode.CALENDAR_BUSINESS_ERROR;

@Service
@RequiredArgsConstructor
public class CalendarRemoteYearService implements ICalendarRemoteYearService {

    private final ICalendarAdminService calendarAdminService;
    private final CalendarMapper calendarMapper;
    private final CalendarDayMapper calendarDayMapper;

    @Override
    public boolean hasYear(CalendarRemoteYearRef ref) {
        Require.notNull(ref, CALENDAR_BUSINESS_ERROR, "远程日历年度查询条件不能为空");
        return withTenant(ref.tenantId(), () -> {
            CalendarEntity calendar = calendarMapper.selectByCode(ref.tenantId(), ref.calendarCode());
            return calendar != null && calendarDayMapper.countByYear(
                    ref.tenantId(), calendar.getId(), ref.year()) > 0;
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean initYear(CalendarRemoteYearInit init) {
        Require.notNull(init, CALENDAR_BUSINESS_ERROR, "远程日历年度初始化条件不能为空");
        return withTenant(init.tenantId(), () -> {
            InitCalendarYearCommand command = new InitCalendarYearCommand();
            command.setCalendarCode(init.calendarCode());
            command.setYear(init.year());
            command.setOverwrite(init.overwrite());
            calendarAdminService.initCalendarYear(command);
            if (StringUtils.hasText(init.calendarCode()) && init.items() != null && !init.items().isEmpty()) {
                ImportCalendarDaysCommand importCommand = new ImportCalendarDaysCommand();
                importCommand.setCalendarCode(init.calendarCode());
                importCommand.setYear(init.year());
                importCommand.setItems(List.copyOf(init.items()));
                calendarAdminService.importCalendarDays(importCommand);
            }
            return true;
        });
    }

    private <T> T withTenant(String tenantId, java.util.function.Supplier<T> action) {
        MangoContextSnapshot previous = MangoContextHolder.get();
        try {
            MangoContextHolder.set(previous.withTenantId(tenantId));
            return action.get();
        } finally {
            MangoContextHolder.set(previous);
        }
    }
}
