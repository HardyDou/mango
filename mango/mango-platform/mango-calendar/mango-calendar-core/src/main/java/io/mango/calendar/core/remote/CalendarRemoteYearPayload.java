package io.mango.calendar.core.remote;

import io.mango.calendar.api.command.ImportCalendarDayCommand;

import java.util.List;

public record CalendarRemoteYearPayload(String calendarCode, int year, List<ImportCalendarDayCommand> items) {
}
