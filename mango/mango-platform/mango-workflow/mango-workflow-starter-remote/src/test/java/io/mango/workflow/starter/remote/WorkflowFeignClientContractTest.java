package io.mango.workflow.starter.remote;

import io.mango.workflow.api.WorkflowBusinessApplyApi;
import io.mango.workflow.api.WorkflowBusinessProcessApi;
import io.mango.workflow.api.WorkflowDefinitionApi;
import io.mango.workflow.api.WorkflowParticipationApi;
import io.mango.workflow.api.WorkflowProcessApi;
import io.mango.workflow.api.WorkflowTaskRuntimeApi;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 反射契约测试：api 契约里的每个方法都必须在对应 Feign 客户端上有 HTTP 映射注解。
 */
class WorkflowFeignClientContractTest {

    private static final List<Class<? extends Annotation>> MAPPINGS = List.of(
            GetMapping.class, PostMapping.class, PutMapping.class, DeleteMapping.class, PatchMapping.class);

    private static final Map<Class<?>, Class<?>> CLIENTS = new LinkedHashMap<>();

    static {
        CLIENTS.put(WorkflowTaskRuntimeApi.class, WorkflowTaskRuntimeFeignClient.class);
        CLIENTS.put(WorkflowBusinessApplyApi.class, WorkflowBusinessApplyFeignClient.class);
        CLIENTS.put(WorkflowProcessApi.class, WorkflowProcessFeignClient.class);
        CLIENTS.put(WorkflowDefinitionApi.class, WorkflowDefinitionFeignClient.class);
        CLIENTS.put(WorkflowParticipationApi.class, WorkflowParticipationFeignClient.class);
        CLIENTS.put(WorkflowBusinessProcessApi.class, WorkflowBusinessProcessFeignClient.class);
    }

    @Test
    void everyApiMethodIsMappedOnItsFeignClient() {
        CLIENTS.forEach((api, client) -> {
            assertThat(api.isAssignableFrom(client)).as("%s 应实现 %s", client, api).isTrue();
            for (Method apiMethod : api.getMethods()) {
                Method clientMethod = declaredMethod(client, apiMethod);
                assertThat(clientMethod)
                        .as("%s 缺少 %s 的同签名方法", client, apiMethod.getName())
                        .isNotNull();
                assertThat(mapping(clientMethod))
                        .as("%s.%s 缺少 HTTP 映射注解", client.getSimpleName(), apiMethod.getName())
                        .isNotNull();
            }
        });
    }

    @Test
    void everyFeignClientTargetsWorkflowService() {
        CLIENTS.values().forEach(client -> {
            FeignClient feignClient = client.getAnnotation(FeignClient.class);
            assertThat(feignClient).as("%s 缺少 @FeignClient", client).isNotNull();
            assertThat(feignClient.name()).isEqualTo("mango-workflow");
            assertThat(feignClient.contextId()).isNotBlank();
            assertThat(feignClient.path()).isNotBlank();
        });
    }

    private static Method declaredMethod(Class<?> client, Method apiMethod) {
        try {
            return client.getDeclaredMethod(apiMethod.getName(), apiMethod.getParameterTypes());
        } catch (NoSuchMethodException ex) {
            return null;
        }
    }

    private static Annotation mapping(Method method) {
        return MAPPINGS.stream()
                .map(method::getAnnotation)
                .filter(annotation -> annotation != null)
                .findFirst()
                .orElse(null);
    }
}
