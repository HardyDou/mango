package io.mango.infra.feign.starter;

import com.fasterxml.jackson.databind.ObjectMapper;
import feign.Request;
import feign.Response;
import feign.RetryableException;
import io.mango.common.exception.BizException;
import io.mango.common.exception.ServiceUnavailableException;
import io.mango.common.result.R;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MangoFeignErrorHandlingTest {

    private final MangoFeignErrorDecoder decoder = new MangoFeignErrorDecoder(new ObjectMapper());

    @Test
    void serviceUnavailableStatusUsesRemoteMessage() {
        Exception exception = decoder.decode("Svc#call()", response(503, "{\"code\":503,\"success\":false,\"msg\":\"系统维护中，请稍后重试\"}"));

        assertThat(exception).isInstanceOf(ServiceUnavailableException.class).hasMessage("系统维护中，请稍后重试");
        assertThat(((BizException) exception).getCode()).isEqualTo(503);
    }

    @Test
    void gatewayTimeoutWithoutBodyUsesDefaultUnavailableMessage() {
        Exception exception = decoder.decode("Svc#call()", response(504, null));

        assertThat(exception).isInstanceOf(ServiceUnavailableException.class)
                .hasMessage("服务暂不可用，请稍后重试");
        assertThat(((BizException) exception).getCode()).isEqualTo(503);
    }

    @Test
    void businessErrorBodyKeepsRemoteCodeAndMessage() {
        Exception exception = decoder.decode("Svc#call()", response(400, "{\"code\":419005,\"msg\":\"缺少工作流任务ID\"}"));

        assertThat(exception).isInstanceOf(BizException.class);
        assertThat(exception).isNotInstanceOf(ServiceUnavailableException.class);
        assertThat(exception).hasMessage("缺少工作流任务ID");
        assertThat(((BizException) exception).getCode()).isEqualTo(419005);
    }

    @Test
    void nonJsonErrorBodyFallsBackToHttpStatusCode() {
        Exception exception = decoder.decode("Svc#call()", response(500, "upstream boom"));

        assertThat(exception).isInstanceOf(BizException.class).hasMessage("远程服务调用失败");
        assertThat(((BizException) exception).getCode()).isEqualTo(500);
    }

    @Test
    void transportFailureReturnsUnifiedServiceUnavailable() {
        Request request = Request.create(Request.HttpMethod.GET, "http://svc/api", Map.of(), null, StandardCharsets.UTF_8);
        RetryableException failure = new RetryableException(-1, "connection refused",
                Request.HttpMethod.GET, (Long) null, request);

        ResponseEntity<R<Void>> response = new MangoFeignExceptionHandler().handleRetryableException(failure);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getCode()).isEqualTo(503);
        assertThat(response.getBody().isSuccess()).isFalse();
        assertThat(response.getBody().getMsg()).isEqualTo("服务暂不可用，请稍后重试");
    }

    private static Response response(int status, String body) {
        Request request = Request.create(Request.HttpMethod.GET, "http://svc/api", Map.of(), null, StandardCharsets.UTF_8);
        return Response.builder()
                .status(status)
                .reason("error")
                .request(request)
                .headers(Map.of())
                .body(body, StandardCharsets.UTF_8)
                .build();
    }
}
