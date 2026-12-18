package io.mango.infra.feign.starter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.Response;
import feign.Util;
import feign.codec.ErrorDecoder;
import io.mango.common.exception.BizException;
import io.mango.common.exception.ServiceUnavailableException;
import io.mango.common.result.CommonCode;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 将 Feign 下游异常统一转换为 Mango 业务异常或服务不可用异常。
 *
 * @author Mango
 */
public class MangoFeignErrorDecoder implements ErrorDecoder {

    private final ErrorDecoder delegate = new ErrorDecoder.Default();
    private final ObjectMapper objectMapper;

    public MangoFeignErrorDecoder(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Exception decode(String methodKey, Response response) {
        try (Response original = response;
             Response buffered = response.toBuilder()
                     .body(readBody(response))
                     .build()) {
            byte[] body = buffered.body() == null ? new byte[0] : Util.toByteArray(buffered.body().asInputStream());
            Exception fallback = delegate.decode(methodKey, buffered);
            RemoteError remote = parseError(body);
            int status = original.status();
            if (status == 502 || status == 503 || status == 504) {
                String message = hasText(remote.message()) ? remote.message()
                        : CommonCode.SERVICE_UNAVAILABLE.getMessage();
                return new ServiceUnavailableException(message, fallback);
            }
            if (remote.code() != null) {
                String message = hasText(remote.message()) ? remote.message() : "远程服务调用失败";
                return new BizException(remote.code(), message, fallback);
            }
            int code = status >= 400 ? status : CommonCode.SERVER_ERROR.getCode();
            return new BizException(code, "远程服务调用失败", fallback);
        } catch (IOException e) {
            return new ServiceUnavailableException(CommonCode.SERVICE_UNAVAILABLE.getMessage(), e);
        }
    }

    private static byte[] readBody(Response response) {
        if (response.body() == null) {
            return new byte[0];
        }
        try {
            return Util.toByteArray(response.body().asInputStream());
        } catch (IOException ignored) {
            return new byte[0];
        }
    }

    private RemoteError parseError(byte[] body) {
        if (body.length == 0) {
            return new RemoteError(null, null);
        }
        try {
            JsonNode node = objectMapper.readTree(new String(body, StandardCharsets.UTF_8));
            if (node != null && node.isObject()) {
                Integer code = node.has("code") && node.get("code").canConvertToInt()
                        ? node.get("code").asInt() : null;
                String message = text(node, "msg");
                if (!hasText(message)) {
                    message = text(node, "message");
                }
                return new RemoteError(code, message);
            }
        } catch (Exception ignored) {
            // 非 JSON 响应体走兜底文案
        }
        return new RemoteError(null, null);
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isTextual() ? value.asText() : null;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private record RemoteError(Integer code, String message) {
    }
}
