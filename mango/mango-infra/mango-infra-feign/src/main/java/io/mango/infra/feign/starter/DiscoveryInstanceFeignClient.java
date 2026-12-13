package io.mango.infra.feign.starter;

import feign.Client;
import feign.Request;
import feign.Response;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;

/**
 * 把「服务名」解析成注册中心里的实例地址后再发起请求。
 *
 * <p>网关是 WebFlux 应用，Spring Cloud 不会为它创建阻塞式 {@code LoadBalancerClient}，
 * Feign 于是退化成对服务名做 DNS 解析——容器里必然失败。这里在客户端层按注册中心实例做轮询，
 * 阻塞式应用同样适用，行为与负载均衡一致。</p>
 */
public class DiscoveryInstanceFeignClient implements Client {

    private static final Logger LOG = LoggerFactory.getLogger(DiscoveryInstanceFeignClient.class);

    private final Client delegate = new Client.Default(null, null);

    private final DiscoveryClient discoveryClient;

    private final AtomicInteger counter = new AtomicInteger();

    public DiscoveryInstanceFeignClient(DiscoveryClient discoveryClient) {
        this.discoveryClient = discoveryClient;
    }

    @Override
    public Response execute(Request request, Request.Options options) throws IOException {
        URI uri = URI.create(request.url());
        String serviceId = uri.getHost();
        if (serviceId == null || isAddress(serviceId)) {
            return delegate.execute(request, options);
        }
        List<ServiceInstance> instances;
        try {
            instances = discoveryClient.getInstances(serviceId);
        } catch (RuntimeException e) {
            LOG.debug("Mango service discovery lookup failed: service={}, reason={}", serviceId, e.toString());
            return delegate.execute(request, options);
        }
        if (instances == null || instances.isEmpty()) {
            LOG.warn("Mango service has no registered instance: service={}, keep the original target", serviceId);
            return delegate.execute(request, options);
        }
        ServiceInstance instance = instances.get(Math.abs(counter.getAndIncrement() % instances.size()));
        String target = "http://" + instance.getHost() + ":" + instance.getPort();
        String rewritten = target + request.url().substring(request.url().indexOf(uri.getRawPath()));
        Request redirected = Request.create(request.httpMethod(), rewritten, request.headers(),
                request.body(), request.charset(), request.requestTemplate());
        return delegate.execute(redirected, options);
    }

    private static boolean isAddress(String host) {
        return host.contains(".") || host.matches("\\d+");
    }
}
