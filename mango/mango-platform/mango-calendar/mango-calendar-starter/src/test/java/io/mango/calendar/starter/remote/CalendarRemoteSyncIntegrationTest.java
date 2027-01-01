package io.mango.calendar.starter.remote;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.mango.calendar.api.command.InitCalendarYearFromRemoteCommand;
import io.mango.calendar.core.mapper.CalendarDayMapper;
import io.mango.calendar.core.mapper.CalendarMapper;
import io.mango.calendar.core.remote.CalendarRemoteSyncClient;
import io.mango.calendar.core.remote.CalendarRemoteSyncProperties;
import io.mango.calendar.core.service.CalendarAdminService;
import io.mango.calendar.core.remote.CalendarRemoteSyncService;
import io.mango.calendar.core.remote.CalendarRemoteYearService;
import io.mango.infra.context.api.MangoContextHolder;
import io.mango.infra.context.api.MangoContextSnapshot;
import io.mango.system.api.spi.SystemConfigProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(classes = CalendarRemoteSyncIntegrationTest.TestApplication.class)
@Import(CalendarRemoteSyncIntegrationTest.TestConfig.class)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:calendar_remote_sync;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.autoconfigure.exclude=io.mango.calendar.starter.CalendarAutoConfiguration",
        "spring.flyway.enabled=false",
        "mango.persistence.flyway.enabled=false",
        "mango.persistence.schema-validation.enabled=false",
        "mango.persistence.mybatis-plus.tenant.enabled=true",
        "mango.persistence.mybatis-plus.tenant.default-tenant-id=1",
        "mango.calendar.kv.day-cache-ttl-seconds=60"
})
class CalendarRemoteSyncIntegrationTest {

    private static final Pattern YEAR_PATH = Pattern.compile("^/CN_STANDARD/(\\d{4})\\.json$");
    private static final HttpServer SERVER = startServer();

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CalendarRemoteSyncService remoteSyncService;

    @Autowired
    private CalendarRemoteSyncClient remoteSyncClient;

    @Autowired
    private CalendarRemoteSyncProperties properties;

    @Autowired
    private TestSystemConfigProvider configProvider;

    @DynamicPropertySource
    static void remoteProperties(DynamicPropertyRegistry registry) {
        registry.add("mango.calendar.remote-sync.url-template",
                () -> "http://127.0.0.1:" + SERVER.getAddress().getPort() + "/{calendarCode}/{year}.json");
        registry.add("mango.calendar.remote-sync.startup-delay-ms", () -> "3600000");
    }

    @BeforeEach
    void setUp() {
        configProvider.values.clear();
        MangoContextHolder.set(MangoContextSnapshot.empty().withTenantId("1"));
        recreateSchema();
        jdbcTemplate.update("""
                insert into calendar (id, tenant_id, calendar_code, calendar_name, status)
                values (1, '1', 'CN_STANDARD', '中国标准工作日历', 1)
                """);
    }

    @AfterEach
    void tearDown() {
        MangoContextHolder.clear();
    }

    @Test
    void manualInit_loadsRemoteItemsAndCreatesFullYear() {
        int year = 2030;

        boolean created = remoteSyncService.initCalendarYearFromRemote(command(year, false));

        assertThat(created).isTrue();
        assertThat(dayCount(year)).isEqualTo(365);
        assertThat(dayType(year, "01-01")).isEqualTo("LEGAL_HOLIDAY");
        assertThat(dayName(year, "01-01")).isEqualTo("元旦");
        assertThat(daySource(year, "01-01")).isEqualTo("国务院办公厅");
        assertThat(MangoContextHolder.tenantId()).isEqualTo("1");
    }

    @Test
    void manualInit_rejectsExistingYearUnlessOverwriteEnabled() {
        int year = 2031;
        remoteSyncService.initCalendarYearFromRemote(command(year, false));

        assertThatThrownBy(() -> remoteSyncService.initCalendarYearFromRemote(command(year, false)))
                .hasMessageContaining("年度日历已存在");
        assertThat(remoteSyncService.initCalendarYearFromRemote(command(year, true))).isTrue();
        assertThat(dayCount(year)).isEqualTo(365);
        assertThat(dayType(year, "01-01")).isEqualTo("LEGAL_HOLIDAY");
    }

    @Test
    void scheduledSync_initializesCurrentAndNextYearsAndSkipsExisting() {
        remoteSyncService.syncScheduledYears();

        int currentYear = LocalDate.now().getYear();
        assertThat(dayCount(currentYear)).isEqualTo(LocalDate.of(currentYear, 1, 1).lengthOfYear());
        assertThat(dayType(currentYear, "01-01")).isEqualTo("LEGAL_HOLIDAY");
        assertThat(dayCount(currentYear + 1)).isEqualTo(LocalDate.of(currentYear + 1, 1, 1).lengthOfYear());

        remoteSyncService.syncScheduledYears();
        assertThat(dayCount(currentYear)).isEqualTo(LocalDate.of(currentYear, 1, 1).lengthOfYear());
        assertThat(dayCount(currentYear + 1)).isEqualTo(LocalDate.of(currentYear + 1, 1, 1).lengthOfYear());
    }

    @Test
    void manualInit_missingRemoteYearFailsClearly() {
        assertThatThrownBy(() -> remoteSyncService.initCalendarYearFromRemote(command(2099, false)))
                .hasMessageContaining("远程日历数据不存在：CN_STANDARD 2099");
    }

    @Test
    void customCalendarUrl_overridesDefaultTemplate() {
        properties.getUrls().put("CUSTOM", "https://example.test/calendars/{year}.json");

        assertThat(remoteSyncClient.resolveUrl("CUSTOM", 2027))
                .isEqualTo("https://example.test/calendars/2027.json");
        assertThat(remoteSyncClient.resolveUrl("CN_STANDARD", 2027))
                .startsWith("http://127.0.0.1:");
    }

    @Test
    void systemConfigUrl_isPreferredAndResolvable() {
        String configured = "https://example.test/system-config/{calendarCode}/{year}.json";
        configProvider.values.put(CalendarRemoteSyncClient.REMOTE_URL_CONFIG_KEY, configured);

        assertThat(remoteSyncService.resolveRemoteUrl("CN_STANDARD", 2027))
                .isEqualTo("https://example.test/system-config/CN_STANDARD/2027.json");
        assertThat(remoteSyncClient.resolveUrl("CN_STANDARD", 2027, "https://override.test/{year}.json"))
                .isEqualTo("https://override.test/2027.json");
    }

    @Test
    void manualInit_sourceUrlOverridesSystemConfigAddress() {
        configProvider.values.put(CalendarRemoteSyncClient.REMOTE_URL_CONFIG_KEY,
                "http://127.0.0.1:1/not-used/{year}.json");
        InitCalendarYearFromRemoteCommand command = command(2032, false);
        command.setSourceUrl("http://127.0.0.1:" + SERVER.getAddress().getPort() + "/CN_STANDARD/{year}.json");

        assertThat(remoteSyncService.initCalendarYearFromRemote(command)).isTrue();
        assertThat(dayCount(2032)).isEqualTo(LocalDate.of(2032, 1, 1).lengthOfYear());
        assertThat(dayType(2032, "01-01")).isEqualTo("LEGAL_HOLIDAY");
    }

    private InitCalendarYearFromRemoteCommand command(int year, boolean overwrite) {
        InitCalendarYearFromRemoteCommand command = new InitCalendarYearFromRemoteCommand();
        command.setCalendarCode("CN_STANDARD");
        command.setYear(year);
        command.setOverwrite(overwrite);
        return command;
    }

    private int dayCount(int year) {
        return jdbcTemplate.queryForObject(
                "select count(*) from calendar_day where tenant_id = '1' and calendar_year = ?", Integer.class, year);
    }

    private String dayType(int year, String monthDay) {
        return jdbcTemplate.queryForObject(
                "select day_type from calendar_day where tenant_id = '1' and calendar_date = ?",
                String.class, LocalDate.parse(year + "-" + monthDay));
    }

    private String dayName(int year, String monthDay) {
        return jdbcTemplate.queryForObject(
                "select day_name from calendar_day where tenant_id = '1' and calendar_date = ?",
                String.class, LocalDate.parse(year + "-" + monthDay));
    }

    private String daySource(int year, String monthDay) {
        return jdbcTemplate.queryForObject(
                "select source from calendar_day where tenant_id = '1' and calendar_date = ?",
                String.class, LocalDate.parse(year + "-" + monthDay));
    }

    private void recreateSchema() {
        jdbcTemplate.execute("drop table if exists calendar_day");
        jdbcTemplate.execute("drop table if exists calendar");
        jdbcTemplate.execute("""
                create table calendar (
                    id bigint not null primary key,
                    tenant_id varchar(64) not null,
                    org_id bigint,
                    calendar_code varchar(64) not null,
                    calendar_name varchar(128) not null,
                    status tinyint not null default 1,
                    created_by bigint,
                    created_at timestamp not null default current_timestamp,
                    updated_by bigint,
                    updated_at timestamp not null default current_timestamp,
                    constraint uk_calendar_tenant_code unique (tenant_id, calendar_code)
                )
                """);
        jdbcTemplate.execute("""
                create table calendar_day (
                    id bigint not null primary key,
                    tenant_id varchar(64) not null,
                    org_id bigint,
                    calendar_id bigint not null,
                    calendar_year int not null,
                    calendar_date date not null,
                    day_of_week tinyint not null,
                    day_type varchar(32) not null,
                    workday tinyint not null,
                    day_name varchar(128),
                    lunar_year int,
                    lunar_month int,
                    lunar_day int,
                    lunar_leap_month tinyint default 0,
                    lunar_text varchar(32),
                    ganzhi_year varchar(16),
                    zodiac varchar(16),
                    solar_term varchar(16),
                    source varchar(64),
                    remark varchar(256),
                    enabled tinyint not null default 1,
                    created_by bigint,
                    created_at timestamp not null default current_timestamp,
                    updated_by bigint,
                    updated_at timestamp not null default current_timestamp,
                    constraint uk_calendar_day_date unique (tenant_id, calendar_id, calendar_date)
                )
                """);
    }

    private static HttpServer startServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", CalendarRemoteSyncIntegrationTest::handle);
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static void handle(HttpExchange exchange) throws IOException {
        Matcher matcher = YEAR_PATH.matcher(exchange.getRequestURI().getPath());
        if (!matcher.matches()) {
            send(exchange, 404, "{}");
            return;
        }
        int year = Integer.parseInt(matcher.group(1));
        if (year == 2099) {
            send(exchange, 404, "{}");
            return;
        }
        String payload = """
                {
                  "schemaVersion": 1,
                  "calendarCode": "CN_STANDARD",
                  "year": %d,
                  "items": [
                    {
                      "date": "%d-01-01",
                      "dayType": "LEGAL_HOLIDAY",
                      "dayName": "元旦",
                      "source": "国务院办公厅",
                      "remark": "节假日安排"
                    }
                  ]
                }
                """.formatted(year, year);
        send(exchange, 200, payload);
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    @TestConfiguration
    static class TestConfig {
        @Bean
        TestSystemConfigProvider testSystemConfigProvider() {
            return new TestSystemConfigProvider();
        }
    }

    static class TestSystemConfigProvider implements SystemConfigProvider {
        private final java.util.Map<String, String> values = new java.util.concurrent.ConcurrentHashMap<>();

        @Override
        public String getValue(String configKey) {
            return values.get(configKey);
        }

        @Override
        public Boolean getBooleanValue(String configKey, Boolean defaultValue) {
            String value = values.get(configKey);
            return value == null ? defaultValue : Boolean.valueOf(value);
        }

        @Override
        public Integer getIntegerValue(String configKey, Integer defaultValue) {
            String value = values.get(configKey);
            return value == null ? defaultValue : Integer.valueOf(value);
        }
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EnableConfigurationProperties(CalendarRemoteSyncProperties.class)
    @MapperScan(basePackageClasses = {CalendarMapper.class, CalendarDayMapper.class})
    @ComponentScan(basePackageClasses = CalendarAdminService.class)
    @Import({
            CalendarRemoteSyncClient.class,
            CalendarRemoteYearService.class,
            CalendarRemoteSyncService.class
    })
    static class TestApplication {
    }
}
