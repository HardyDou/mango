package io.mango.org.starter.remote;

import io.mango.org.api.SysOrgApi;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.openfeign.FeignClient;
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
class SysOrgFeignClientContractTest {

    private static final List<Class<?>> MAPPING_ANNOTATIONS = List.of(
            GetMapping.class, PostMapping.class, PutMapping.class, DeleteMapping.class, RequestMapping.class);

    @Test
    void everySysOrgApiMethodDeclaresMappingOnSysOrgFeignClient() {
        assertThat(SysOrgApi.class.isAssignableFrom(SysOrgFeignClient.class)).isTrue();
        List<String> missing = new ArrayList<>();
        for (Method apiMethod : SysOrgApi.class.getDeclaredMethods()) {
            Method feignMethod = resolveFeignMethod(apiMethod);
            if (feignMethod == null || !hasMappingAnnotation(feignMethod)) {
                missing.add(apiMethod.getName());
            }
        }
        assertThat(missing)
                .as("SysOrgFeignClient 缺少映射的 SysOrgApi 方法")
                .isEmpty();
    }

    @Test
    void feignClient_usesOrgModuleNameAndRootPath() {
        FeignClient feignClient = SysOrgFeignClient.class.getAnnotation(FeignClient.class);

        assertThat(feignClient.name()).isEqualTo("mango-org");
        assertThat(feignClient.path()).isEqualTo("/org");
    }

    private Method resolveFeignMethod(Method apiMethod) {
        try {
            Method candidate = SysOrgFeignClient.class.getMethod(apiMethod.getName(), apiMethod.getParameterTypes());
            return candidate.getDeclaringClass() == SysOrgFeignClient.class ? candidate : null;
        } catch (NoSuchMethodException notDeclared) {
            return null;
        }
    }

    private boolean hasMappingAnnotation(Method method) {
        return Arrays.stream(method.getAnnotations())
                .anyMatch(annotation -> MAPPING_ANNOTATIONS.contains(annotation.annotationType()));
    }
}
