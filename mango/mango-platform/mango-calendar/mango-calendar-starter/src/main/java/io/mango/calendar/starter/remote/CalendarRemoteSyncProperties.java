package io.mango.calendar.starter.remote;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Data
@ConfigurationProperties(prefix = "mango.calendar.remote-sync")
public class CalendarRemoteSyncProperties {

    /** Whether automatic remote year synchronization is enabled. */
    private boolean enabled = true;

    /** URL template containing {calendarCode} and/or {year} placeholders. */
    private String urlTemplate = "https://raw.githubusercontent.com/HardyDou/mango-config/main/calendar/{calendarCode}/{year}.json";

    /** Optional per-calendar URL templates keyed by calendar code. */
    private Map<String, String> urls = new LinkedHashMap<>();

    /** Calendar codes synced automatically. */
    private List<String> calendarCodes = new ArrayList<>(List.of("CN_STANDARD"));

    /** Tenants synced automatically. */
    private List<String> tenantIds = new ArrayList<>(List.of("1"));

    /** Number of future years to fetch in addition to the current year. */
    private int yearsAhead = 1;

    /** Delay before the first scheduled synchronization. */
    private long startupDelayMs = 60000L;

    /** Interval between scheduled synchronization checks. */
    private long checkIntervalMs = 1800000L;

    /** Remote request connect timeout. */
    private int connectTimeoutMs = 5000;

    /** Remote request read timeout. */
    private int readTimeoutMs = 15000;
}
