package io.mango.calendar.starter.remote;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.mango.calendar.api.command.ImportCalendarDayCommand;
import io.mango.system.api.spi.SystemConfigProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class CalendarRemoteSyncClient {

    public static final String REMOTE_URL_CONFIG_KEY = "mango.calendar.remote-sync.url-template";

    private static final int MAX_YEAR_DAYS = 366;

    private final CalendarRemoteSyncProperties properties;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<SystemConfigProvider> configProvider;

    public Optional<CalendarRemoteYearPayload> fetch(String calendarCode, int year) {
        return fetch(calendarCode, year, null);
    }

    public Optional<CalendarRemoteYearPayload> fetch(String calendarCode, int year, String sourceUrl) {
        String url = resolveUrl(calendarCode, year, sourceUrl);
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.getConnectTimeoutMs());
        requestFactory.setReadTimeout(properties.getReadTimeoutMs());
        RestClient client = RestClient.builder().requestFactory(requestFactory).build();
        String body;
        try {
            body = client.get().uri(URI.create(url)).retrieve().body(String.class);
        } catch (HttpClientErrorException.NotFound exception) {
            return Optional.empty();
        } catch (RuntimeException exception) {
            throw new IllegalStateException("远程日历数据加载失败：" + url, exception);
        }
        if (!StringUtils.hasText(body)) {
            throw new IllegalStateException("远程日历数据为空：" + url);
        }
        return Optional.of(parse(body, calendarCode, year, url));
    }

    public String resolveUrl(String calendarCode, int year) {
        return resolveUrl(calendarCode, year, null);
    }

    public String resolveUrl(String calendarCode, int year, String sourceUrl) {
        String template = StringUtils.hasText(sourceUrl)
                ? sourceUrl.trim()
                : configuredTemplate(calendarCode);
        if (!StringUtils.hasText(template)) {
            throw new IllegalStateException("未配置远程日历数据地址");
        }
        String url = template
                .replace("{calendarCode}", encode(calendarCode))
                .replace("{year}", String.valueOf(year))
                .trim();
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("远程日历数据地址无效：" + url, exception);
        }
        if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) {
            throw new IllegalStateException("远程日历数据地址仅支持 http/https：" + url);
        }
        return url;
    }

    private String configuredTemplate(String calendarCode) {
        SystemConfigProvider provider = configProvider.getIfAvailable();
        if (provider != null) {
            String configured;
            try {
                configured = provider.getValue(REMOTE_URL_CONFIG_KEY);
            } catch (RuntimeException exception) {
                configured = null;
            }
            if (StringUtils.hasText(configured)) {
                return configured.trim();
            }
        }
        Map<String, String> urls = properties.getUrls();
        if (urls != null && urls.containsKey(calendarCode)) {
            return urls.get(calendarCode);
        }
        return properties.getUrlTemplate();
    }

    private CalendarRemoteYearPayload parse(String body, String calendarCode, int year, String url) {
        try {
            JsonNode root = objectMapper.readTree(body);
            JsonNode itemsNode = root.isArray() ? root : root.get("items");
            if (!root.isArray()) {
                JsonNode codeNode = root.get("calendarCode");
                if (codeNode != null && StringUtils.hasText(codeNode.asText())
                        && !calendarCode.equals(codeNode.asText())) {
                    throw new IllegalArgumentException("远程日历编码不匹配：" + codeNode.asText());
                }
                JsonNode yearNode = root.get("year");
                if (yearNode != null && !yearNode.isNull() && yearNode.asInt() != year) {
                    throw new IllegalArgumentException("远程日历年度不匹配：" + yearNode.asInt());
                }
            }
            if (itemsNode == null || !itemsNode.isArray()) {
                throw new IllegalArgumentException("远程日历数据缺少 items");
            }
            if (itemsNode.size() > MAX_YEAR_DAYS) {
                throw new IllegalArgumentException("远程日历 items 不能超过 366 条");
            }
            List<ImportCalendarDayCommand> items = new ArrayList<>(itemsNode.size());
            for (JsonNode node : itemsNode) {
                ImportCalendarDayCommand item = objectMapper.treeToValue(node, ImportCalendarDayCommand.class);
                if (item.getDate() == null || item.getDayType() == null || item.getDate().getYear() != year) {
                    throw new IllegalArgumentException("远程日历日期或类型无效：" + node);
                }
                items.add(item);
            }
            return new CalendarRemoteYearPayload(calendarCode, year, List.copyOf(items));
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalStateException("远程日历数据解析失败：" + url, exception);
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
