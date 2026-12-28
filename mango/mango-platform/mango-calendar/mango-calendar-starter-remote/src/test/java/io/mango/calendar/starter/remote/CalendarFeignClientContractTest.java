package io.mango.calendar.starter.remote;

import io.mango.calendar.api.CalendarApi;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 远端适配契约：{@link CalendarFeignClient} 必须为 {@link CalendarApi} 的每个方法声明 HTTP 映射。
 *
 * <p>平台 API 接口不带 HTTP 注解，映射只在 Controller 与 Feign 客户端上声明；漏写映射不会编译失败，
 * 只会在运行期调用时暴露，这里用普通单测前移该约束。
 */
class CalendarFeignClientContractTest {

    private static final List<Class<?>> MAPPING_ANNOTATIONS = List.of(
            GetMapping.class, PostMapping.class, PutMapping.class, DeleteMapping.class, RequestMapping.class);

    @Test
    void feignClientImplementsThePublicApi() {
        assertThat(CalendarApi.class.isAssignableFrom(CalendarFeignClient.class)).isTrue();
    }

    @Test
    void everyCalendarApiMethodDeclaresMappingOnCalendarFeignClient() {
        List<String> missing = new ArrayList<>();
        for (Method apiMethod : CalendarApi.class.getDeclaredMethods()) {
            Method feignMethod = resolveFeignMethod(apiMethod);
            if (feignMethod == null || !hasMappingAnnotation(feignMethod)) {
                missing.add(apiMethod.getName());
            }
        }
        assertThat(missing)
                .as("CalendarFeignClient 缺少映射的 CalendarApi 方法")
                .isEmpty();
    }

    private Method resolveFeignMethod(Method apiMethod) {
        try {
            Method candidate = CalendarFeignClient.class.getMethod(
                    apiMethod.getName(), apiMethod.getParameterTypes());
            return candidate.getDeclaringClass() == CalendarFeignClient.class ? candidate : null;
        } catch (NoSuchMethodException notDeclared) {
            return null;
        }
    }

    private boolean hasMappingAnnotation(Method method) {
        return Arrays.stream(method.getAnnotations())
                .anyMatch(annotation -> MAPPING_ANNOTATIONS.contains(annotation.annotationType()));
    }
}
