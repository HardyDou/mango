package io.mango.calendar.starter.remote;

import io.mango.calendar.api.command.ImportCalendarDayCommand;
import io.mango.calendar.api.command.ImportCalendarDaysCommand;
import io.mango.calendar.api.command.InitCalendarYearCommand;
import io.mango.calendar.core.entity.CalendarEntity;
import io.mango.calendar.core.mapper.CalendarDayMapper;
import io.mango.calendar.core.mapper.CalendarMapper;
import io.mango.calendar.core.service.ICalendarAdminService;
import io.mango.infra.context.api.MangoContextHolder;
import io.mango.infra.context.api.MangoContextSnapshot;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CalendarRemoteYearService {

    private final ICalendarAdminService calendarAdminService;
    private final CalendarMapper calendarMapper;
    private final CalendarDayMapper calendarDayMapper;

    public boolean hasYear(String tenantId, String calendarCode, int year) {
        return withTenant(tenantId, () -> {
            CalendarEntity calendar = calendarMapper.selectByCode(tenantId, calendarCode);
            return calendar != null && calendarDayMapper.countByYear(tenantId, calendar.getId(), year) > 0;
        });
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean initYear(String tenantId, String calendarCode, int year, boolean overwrite,
                            List<ImportCalendarDayCommand> items) {
        return withTenant(tenantId, () -> {
            InitCalendarYearCommand init = new InitCalendarYearCommand();
            init.setCalendarCode(calendarCode);
            init.setYear(year);
            init.setOverwrite(overwrite);
            calendarAdminService.initCalendarYear(init);
            if (StringUtils.hasText(calendarCode) && items != null && !items.isEmpty()) {
                ImportCalendarDaysCommand importCommand = new ImportCalendarDaysCommand();
                importCommand.setCalendarCode(calendarCode);
                importCommand.setYear(year);
                importCommand.setItems(List.copyOf(items));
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
