package io.mango.calendar.starter;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import io.mango.calendar.starter.remote.CalendarRemoteSyncProperties;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(prefix = "mango.calendar", name = "enabled", havingValue = "true", matchIfMissing = true)
@MapperScan("io.mango.calendar.core.mapper")
@EnableConfigurationProperties(CalendarRemoteSyncProperties.class)
@ComponentScan({
        "io.mango.calendar.core.service",
        "io.mango.calendar.starter.controller",
        "io.mango.calendar.starter.resource",
        "io.mango.calendar.starter.remote"
})
public class CalendarAutoConfiguration {
}
