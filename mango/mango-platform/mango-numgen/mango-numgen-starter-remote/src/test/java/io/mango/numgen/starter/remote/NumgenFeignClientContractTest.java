package io.mango.numgen.starter.remote;

import io.mango.numgen.api.NumgenApi;
import io.mango.numgen.api.NumgenGeneratorApi;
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
 * 远端适配契约：号段服务的 Feign 客户端必须为对应 API 的每个方法声明 HTTP 映射。
 *
 * <p>平台 API 接口不带 HTTP 注解，映射只在 Controller 与 Feign 客户端上声明；漏写映射不会编译失败，
 * 只会在运行期调用时暴露，这里用普通单测前移该约束。
 */
class NumgenFeignClientContractTest {

    private static final List<Class<?>> MAPPING_ANNOTATIONS = List.of(
            GetMapping.class, PostMapping.class, PutMapping.class, DeleteMapping.class, RequestMapping.class);

    @Test
    void feignClientsImplementTheirPublicApis() {
        assertThat(NumgenApi.class.isAssignableFrom(NumgenFeignClient.class)).isTrue();
        assertThat(NumgenGeneratorApi.class.isAssignableFrom(NumgenGeneratorFeignClient.class)).isTrue();
    }

    @Test
    void everyNumgenApiMethodDeclaresMappingOnNumgenFeignClient() {
        assertEveryMethodMapped(NumgenApi.class, NumgenFeignClient.class);
    }

    @Test
    void everyNumgenGeneratorApiMethodDeclaresMappingOnNumgenGeneratorFeignClient() {
        assertEveryMethodMapped(NumgenGeneratorApi.class, NumgenGeneratorFeignClient.class);
    }

    private void assertEveryMethodMapped(Class<?> api, Class<?> feignClient) {
        List<String> missing = new ArrayList<>();
        for (Method apiMethod : api.getDeclaredMethods()) {
            Method feignMethod = resolveFeignMethod(feignClient, apiMethod);
            if (feignMethod == null || !hasMappingAnnotation(feignMethod)) {
                missing.add(apiMethod.getName());
            }
        }
        assertThat(missing)
                .as("%s 缺少映射的 %s 方法", feignClient.getSimpleName(), api.getSimpleName())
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
