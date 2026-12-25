package io.mango.platform.event.api.enums;

import io.mango.common.result.BizCode;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** Platform event module business codes. */
@Getter
@AllArgsConstructor
public enum PlatformEventCode implements BizCode {

    PLATFORM_EVENT_BUSINESS_ERROR(400, "事件业务校验失败");

    private final int code;
    private final String message;
}
