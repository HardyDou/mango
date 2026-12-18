package io.mango.infra.feign.starter;

import feign.RetryableException;
import feign.Retryer;
import io.mango.common.exception.ServiceUnavailableException;
import io.mango.common.result.CommonCode;

/**
 * 重试耗尽的 Feign 传输异常统一转换为服务不可用异常。
 *
 * @author Mango
 */
public final class MangoFeignRetryer implements Retryer {

    private final long period;
    private final long maxPeriod;
    private final int maxAttempts;
    private final Retryer delegate;

    public MangoFeignRetryer(long period, long maxPeriod, int maxAttempts) {
        this.period = period;
        this.maxPeriod = maxPeriod;
        this.maxAttempts = maxAttempts;
        this.delegate = new Retryer.Default(period, maxPeriod, maxAttempts);
    }

    @Override
    public void continueOrPropagate(RetryableException e) {
        try {
            delegate.continueOrPropagate(e);
        } catch (RetryableException exhausted) {
            throw new ServiceUnavailableException(CommonCode.SERVICE_UNAVAILABLE.getMessage(), exhausted);
        }
    }

    @Override
    public Retryer clone() {
        return new MangoFeignRetryer(period, maxPeriod, maxAttempts);
    }
}
