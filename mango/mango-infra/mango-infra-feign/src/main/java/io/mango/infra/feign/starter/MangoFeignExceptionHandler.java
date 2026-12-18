package io.mango.infra.feign.starter;

import feign.FeignException;
import feign.RetryableException;
import io.mango.common.result.CommonCode;
import io.mango.common.result.R;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 兜底处理 Feign 传输层/编解码异常，返回统一服务不可用报文。
 *
 * @author Mango
 */
@RestControllerAdvice
public class MangoFeignExceptionHandler {

    @ExceptionHandler(RetryableException.class)
    public ResponseEntity<R<Void>> handleRetryableException(RetryableException e) {
        return serviceUnavailable();
    }

    @ExceptionHandler(FeignException.class)
    public ResponseEntity<R<Void>> handleFeignException(FeignException e) {
        return serviceUnavailable();
    }

    private static ResponseEntity<R<Void>> serviceUnavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(R.fail(CommonCode.SERVICE_UNAVAILABLE.getCode(), CommonCode.SERVICE_UNAVAILABLE.getMessage()));
    }
}
