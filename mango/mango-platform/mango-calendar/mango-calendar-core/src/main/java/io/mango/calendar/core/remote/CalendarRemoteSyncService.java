package io.mango.calendar.core.remote;

import io.mango.calendar.api.command.InitCalendarYearFromRemoteCommand;
import io.mango.calendar.core.model.CalendarRemoteYearInit;
import io.mango.calendar.core.service.ICalendarRemoteSyncService;
import io.mango.calendar.core.service.ICalendarRemoteYearService;
import io.mango.calendar.core.model.CalendarRemoteYearRef;
import io.mango.calendar.core.support.CalendarSupport;
import io.mango.common.result.Require;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

import static io.mango.calendar.api.enums.CalendarCode.CALENDAR_BUSINESS_ERROR;

@Slf4j
@Service
@RequiredArgsConstructor
public class CalendarRemoteSyncService implements ICalendarRemoteSyncService {

    private final CalendarRemoteSyncProperties properties;
    private final CalendarRemoteSyncClient client;
    private final ICalendarRemoteYearService yearService;

    public boolean initCalendarYearFromRemote(InitCalendarYearFromRemoteCommand command) {
        Require.notNull(command, CALENDAR_BUSINESS_ERROR, "远程初始化日历年度命令不能为空");
        Require.notNull(command.getYear(), CALENDAR_BUSINESS_ERROR, "年度不能为空");
        String calendarCode = CalendarSupport.trimRequired(command.getCalendarCode(), "日历编码不能为空");
        int year = validateYear(command.getYear());
        var payload = client.fetch(calendarCode, year, command.getSourceUrl());
        Require.isTrue(payload.isPresent(), CALENDAR_BUSINESS_ERROR,
                "远程日历数据不存在：" + calendarCode + " " + year);
        return yearService.initYear(new CalendarRemoteYearInit(
                CalendarSupport.currentTenantId(), calendarCode, year,
                Boolean.TRUE.equals(command.getOverwrite()), payload.get().items()));
    }

    public String resolveRemoteUrl(String calendarCode, Integer year) {
        String code = CalendarSupport.trimRequired(calendarCode, "日历编码不能为空");
        int targetYear = validateYear(year);
        return client.resolveUrl(code, targetYear);
    }

    private static int validateYear(Integer year) {
        Require.notNull(year, CALENDAR_BUSINESS_ERROR, "年度不能为空");
        Require.isTrue(year >= 1900 && year <= 2100, CALENDAR_BUSINESS_ERROR, "年度必须在 1900-2100 之间");
        return year;
    }

    @Scheduled(initialDelayString = "${mango.calendar.remote-sync.startup-delay-ms:60000}",
            fixedDelayString = "${mango.calendar.remote-sync.check-interval-ms:1800000}")
    public void syncScheduledYears() {
        if (!properties.isEnabled()) {
            return;
        }
        int currentYear = LocalDate.now().getYear();
        int endYear = currentYear + Math.max(0, properties.getYearsAhead());
        List<String> tenantIds = properties.getTenantIds() == null ? List.of() : properties.getTenantIds();
        List<String> calendarCodes = properties.getCalendarCodes() == null ? List.of() : properties.getCalendarCodes();
        for (String tenantId : tenantIds) {
            for (String calendarCode : calendarCodes) {
                for (int year = currentYear; year <= endYear; year++) {
                    syncIfMissing(tenantId, calendarCode, year);
                }
            }
        }
    }

    private void syncIfMissing(String tenantId, String calendarCode, int year) {
        try {
            if (yearService.hasYear(new CalendarRemoteYearRef(tenantId, calendarCode, year))) {
                return;
            }
            var payload = client.fetch(calendarCode, year);
            if (payload.isEmpty()) {
                log.debug("Remote calendar data not found: tenant={} calendar={} year={}", tenantId, calendarCode, year);
                return;
            }
            yearService.initYear(new CalendarRemoteYearInit(
                    tenantId, calendarCode, year, false, payload.get().items()));
            log.info("Remote calendar year initialized: tenant={} calendar={} year={}", tenantId, calendarCode, year);
        } catch (RuntimeException exception) {
            log.warn("Remote calendar sync failed: tenant={} calendar={} year={}: {}",
                    tenantId, calendarCode, year, exception.getMessage());
        }
    }
}
