package io.mango.authorization.starter.remote;

import io.mango.authorization.api.AuthorizationApi;
import io.mango.authorization.api.DataScopeApi;
import io.mango.authorization.api.RoleBindingApi;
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

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 反射契约测试：api 契约里的每个方法都必须在对应 Feign 客户端上有 HTTP 映射注解。
 */
class AuthorizationFeignClientContractTest {

    private static final List<Class<? extends Annotation>> MAPPINGS = List.of(
            GetMapping.class, PostMapping.class, PutMapping.class, DeleteMapping.class, PatchMapping.class);

    private static final Map<Class<?>, Class<?>> CLIENTS = new LinkedHashMap<>();

    static {
        // 只覆盖本次交付的契约。
        CLIENTS.put(AuthorizationApi.class, AuthorizationFeignClient.class);
        CLIENTS.put(DataScopeApi.class, DataScopeFeignClient.class);
        CLIENTS.put(RoleBindingApi.class, RoleBindingFeignClient.class);
    }

    @Test
    void everyApiMethodIsMappedOnItsFeignClient() {
        CLIENTS.forEach((api, client) -> {
            assertTrue(api.isAssignableFrom(client), client + " 应实现 " + api);
            for (Method apiMethod : api.getMethods()) {
                Method clientMethod = declaredMethod(client, apiMethod);
                assertNotNull(clientMethod,
                        client + " 缺少 " + apiMethod.getName() + " 的同签名方法");
                assertNotNull(mapping(clientMethod),
                        client.getSimpleName() + "." + apiMethod.getName() + " 缺少 HTTP 映射注解");
            }
        });
    }

    @Test
    void everyFeignClientTargetsAuthorizationService() {
        CLIENTS.values().forEach(client -> {
            FeignClient feignClient = client.getAnnotation(FeignClient.class);
            assertNotNull(feignClient, client + " 缺少 @FeignClient");
            assertTrue("mango-authorization".equals(feignClient.name()),
                    client + " 的 Feign 服务名应为 mango-authorization");
            assertTrue(!feignClient.contextId().isBlank(), client + " 缺少 contextId");
            assertTrue(!feignClient.path().isBlank(), client + " 缺少 path");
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
