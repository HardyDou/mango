package io.mango.system.starter.remote;

import io.mango.system.api.AdminBrandingApi;
import io.mango.system.api.SysConfigApi;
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
 * 远端适配契约：每个 api 方法在 Feign 客户端上都必须声明 HTTP 映射。
 */
class SysConfigFeignClientContractTest {

    private static final List<Class<?>> MAPPING_ANNOTATIONS = List.of(
            GetMapping.class, PostMapping.class, PutMapping.class, DeleteMapping.class, RequestMapping.class);

    @Test
    void everySysConfigApiMethodDeclaresMappingOnSysConfigFeignClient() {
        assertEveryApiMethodMapped(SysConfigApi.class, SysConfigFeignClient.class);
    }

    @Test
    void everyAdminBrandingApiMethodDeclaresMappingOnAdminBrandingFeignClient() {
        assertEveryApiMethodMapped(AdminBrandingApi.class, AdminBrandingFeignClient.class);
    }

    private void assertEveryApiMethodMapped(Class<?> api, Class<?> feignClient) {
        assertThat(api.isAssignableFrom(feignClient)).isTrue();
        List<String> missing = new ArrayList<>();
        for (Method apiMethod : api.getDeclaredMethods()) {
            Method feignMethod = resolveFeignMethod(feignClient, apiMethod);
            if (feignMethod == null || !hasMappingAnnotation(feignMethod)) {
                missing.add(apiMethod.getName());
            }
        }
        assertThat(missing)
                .as(feignClient.getSimpleName() + " 缺少映射的 " + api.getSimpleName() + " 方法")
                .isEmpty();
    }

    private Method resolveFeignMethod(Class<?> feignClient, Method apiMethod) {
        try {
            Method candidate = feignClient.getMethod(apiMethod.getName(), apiMethod.getParameterTypes());
            return candidate.getDeclaringClass() == feignClient ? candidate : null;
        } catch (NoSuchMethodException notDeclared) {
            return null;
        }
    }

    private boolean hasMappingAnnotation(Method method) {
        return Arrays.stream(method.getAnnotations())
                .anyMatch(annotation -> MAPPING_ANNOTATIONS.contains(annotation.annotationType()));
    }
}
