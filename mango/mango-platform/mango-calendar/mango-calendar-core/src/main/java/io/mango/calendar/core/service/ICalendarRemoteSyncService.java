package io.mango.calendar.core.service;

import io.mango.calendar.api.command.InitCalendarYearFromRemoteCommand;

public interface ICalendarRemoteSyncService {

    boolean initCalendarYearFromRemote(InitCalendarYearFromRemoteCommand command);

    String resolveRemoteUrl(String calendarCode, Integer year);
}
