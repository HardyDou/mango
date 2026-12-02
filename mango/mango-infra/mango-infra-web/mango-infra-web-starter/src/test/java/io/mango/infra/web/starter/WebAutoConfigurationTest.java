package io.mango.infra.web.starter;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.mango.infra.kv.api.IKvStore;
import io.mango.infra.web.filter.InternalCallFilter;
import io.mango.infra.web.support.InnerMappingScanner;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.format.support.DefaultFormattingConversionService;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.assertj.core.api.Assertions.assertThat;

class WebAutoConfigurationTest {

    @Test
    void nonWebBootstrapContext_doesNotCreateServletWebConfiguration() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(WebAutoConfiguration.class))
                .withPropertyValues("spring.main.web-application-type=none")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(WebAutoConfiguration.class);
                    assertThat(context).doesNotHaveBean(InnerMappingScanner.class);
                });
    }

    @Test
    void longValuesShouldSerializeAsStringAndDeserializeFromString() throws Exception {
        Jackson2ObjectMapperBuilderCustomizer customizer = new WebAutoConfiguration(new MangoWebProperties())
                .mangoLongToStringJacksonCustomizer();
        Jackson2ObjectMapperBuilder builder = new Jackson2ObjectMapperBuilder();
        customizer.customize(builder);
        ObjectMapper objectMapper = builder.build();

        String json = objectMapper.writeValueAsString(new LongPayload(
                2055465090113392600L,
                1L,
                LocalDateTime.of(2026, 5, 17, 17, 29, 31)));

        assertEquals("{\"id\":\"2055465090113392600\",\"primitiveId\":\"1\",\"createdTime\":\"2026-05-17 17:29:31\"}", json);
        LongPayload payload = objectMapper.readValue(
                "{\"id\":\"2055465090113392600\",\"createdTime\":\"2026-05-17 17:29:31\"}",
                LongPayload.class);
        assertEquals(2055465090113392600L, payload.id);
        assertEquals(LocalDateTime.of(2026, 5, 17, 17, 29, 31), payload.createdTime);
    }

    @Test
    void existingObjectMapperBeanShouldSerializeLongValuesAsString() throws Exception {
        BeanPostProcessor processor = new WebAutoConfiguration(new MangoWebProperties())
                .mangoLongToStringObjectMapperPostProcessor();
        ObjectMapper objectMapper = (ObjectMapper) processor.postProcessAfterInitialization(new ObjectMapper(), "objectMapper");

        String json = objectMapper.writeValueAsString(new LongPayload(
                2055465090113392600L,
                1L,
                LocalDateTime.of(2026, 5, 17, 17, 29, 31)));

        assertEquals("{\"id\":\"2055465090113392600\",\"primitiveId\":\"1\",\"createdTime\":\"2026-05-17 17:29:31\"}", json);
    }

    @Test
    void localDateTimeRequestParametersAcceptDateAndDateTimeValues() {
        DefaultFormattingConversionService conversionService = new DefaultFormattingConversionService();
        new WebAutoConfiguration(new MangoWebProperties()).addFormatters(conversionService);

        assertEquals(LocalDateTime.of(2026, 8, 27, 0, 0),
                conversionService.convert("2026-08-27", LocalDateTime.class));
        assertEquals(LocalDateTime.of(2026, 8, 27, 14, 30, 45),
                conversionService.convert("2026-08-27 14:30:45", LocalDateTime.class));
        assertEquals(LocalDateTime.of(2026, 8, 27, 14, 30, 45),
                conversionService.convert("2026-08-27T14:30:45", LocalDateTime.class));
    }

    @Test
    void webAutoConfigurationMustBeSortedAfterKvStoreSoInternalCallFilterIsCreated() {
        AutoConfiguration annotation = WebAutoConfiguration.class.getAnnotation(AutoConfiguration.class);

        assertThat(annotation).isNotNull();
        assertThat(annotation.afterName())
                .as("internalCallFilter 依赖 @ConditionalOnBean(IKvStore.class)，KV 自动配置必须先于本配置执行")
                .contains("io.mango.infra.kv.starter.KvStoreAutoConfiguration");
    }

    @Test
    void internalCallFilterIsCreatedWhenKvStoreBeanExists() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(WebAutoConfiguration.class))
                .withBean(IKvStore.class, () -> new NoopKvStore())
                .withBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class,
                        RequestMappingHandlerMapping::new)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(InternalCallFilter.class);
                });
    }

    static class NoopKvStore implements IKvStore {

        @Override
        public String get(String key) {
            return null;
        }

        @Override
        public void delete(String key) {
        }

        @Override
        public boolean exists(String key) {
            return false;
        }
    }

    static class LongPayload {
        public Long id;
        public long primitiveId;
        public LocalDateTime createdTime;

        LongPayload() {
        }

        LongPayload(Long id, long primitiveId, LocalDateTime createdTime) {
            this.id = id;
            this.primitiveId = primitiveId;
            this.createdTime = createdTime;
        }
    }
}
