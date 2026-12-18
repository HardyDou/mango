package io.mango.common.exception;

import io.mango.common.result.CommonCode;

/**
 * 下游服务暂不可用异常。
 *
 * @author Mango
 */
public class ServiceUnavailableException extends BizException {

    private static final long serialVersionUID = 1L;

    public ServiceUnavailableException() {
        super(CommonCode.SERVICE_UNAVAILABLE.getCode(), CommonCode.SERVICE_UNAVAILABLE.getMessage());
    }

    public ServiceUnavailableException(String message) {
        super(CommonCode.SERVICE_UNAVAILABLE.getCode(), message);
    }

    public ServiceUnavailableException(String message, Throwable cause) {
        super(CommonCode.SERVICE_UNAVAILABLE.getCode(), message, cause);
    }
}
