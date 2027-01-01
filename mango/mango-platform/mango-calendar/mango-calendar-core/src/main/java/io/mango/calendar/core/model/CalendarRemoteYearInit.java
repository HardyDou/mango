package io.mango.calendar.core.model;

import io.mango.calendar.api.command.ImportCalendarDayCommand;

import java.util.List;

public record CalendarRemoteYearInit(
        String tenantId,
        String calendarCode,
        int year,
        boolean overwrite,
        List<ImportCalendarDayCommand> items) {
}
