package io.mango.identity.starter.remote;

import io.mango.identity.api.IdentityUserApi;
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
class IdentityUserFeignClientContractTest {

    private static final List<Class<?>> MAPPING_ANNOTATIONS = List.of(
            GetMapping.class, PostMapping.class, PutMapping.class, DeleteMapping.class, RequestMapping.class);

    @Test
    void everyIdentityUserApiMethodDeclaresMappingOnIdentityUserFeignClient() {
        assertThat(IdentityUserApi.class.isAssignableFrom(IdentityUserFeignClient.class)).isTrue();
        List<String> missing = new ArrayList<>();
        for (Method apiMethod : IdentityUserApi.class.getDeclaredMethods()) {
            Method feignMethod = resolveFeignMethod(apiMethod);
            if (feignMethod == null || !hasMappingAnnotation(feignMethod)) {
                missing.add(apiMethod.getName());
            }
        }
        assertThat(missing)
                .as("IdentityUserFeignClient 缺少映射的 IdentityUserApi 方法")
                .isEmpty();
    }

    private Method resolveFeignMethod(Method apiMethod) {
        try {
            Method candidate =
                    IdentityUserFeignClient.class.getMethod(apiMethod.getName(), apiMethod.getParameterTypes());
            return candidate.getDeclaringClass() == IdentityUserFeignClient.class ? candidate : null;
        } catch (NoSuchMethodException notDeclared) {
            return null;
        }
    }

    private boolean hasMappingAnnotation(Method method) {
        return Arrays.stream(method.getAnnotations())
                .anyMatch(annotation -> MAPPING_ANNOTATIONS.contains(annotation.annotationType()));
    }
}
