package io.mango.calendar.core.service;

import io.mango.calendar.core.model.CalendarRemoteYearInit;
import io.mango.calendar.core.model.CalendarRemoteYearRef;

public interface ICalendarRemoteYearService {

    boolean hasYear(CalendarRemoteYearRef ref);

    boolean initYear(CalendarRemoteYearInit init);
}
