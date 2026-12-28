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
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;

/**
 * 把「服务名」解析成注册中心里的实例地址后再发起请求。
 *
 * <p>网关是 WebFlux 应用，Spring Cloud 不会为它创建阻塞式 {@code LoadBalancerClient}，
 * Feign 于是退化成对服务名做 DNS 解析——容器里必然失败。因此在客户端层补一个适配器：
 * 有 {@link LoadBalancerClient} 时交给标准负载均衡器选实例（阻塞式应用走这条），
 * 没有时按注册中心实例轮询（WebFlux 应用走这条）。两种情况下实例来源都是注册中心。</p>
 */
public class DiscoveryInstanceFeignClient implements Client {

    private static final Logger LOG = LoggerFactory.getLogger(DiscoveryInstanceFeignClient.class);

    private final Client delegate = new Client.Default(null, null);

    private final DiscoveryClient discoveryClient;

    private final AtomicInteger counter = new AtomicInteger();

    private final LoadBalancerClient loadBalancerClient;

    public DiscoveryInstanceFeignClient(DiscoveryClient discoveryClient) {
        this(discoveryClient, null);
    }

    public DiscoveryInstanceFeignClient(DiscoveryClient discoveryClient, LoadBalancerClient loadBalancerClient) {
        this.discoveryClient = discoveryClient;
        this.loadBalancerClient = loadBalancerClient;
    }

    @Override
    public Response execute(Request request, Request.Options options) throws IOException {
        URI uri = URI.create(request.url());
        String serviceId = uri.getHost();
        if (serviceId == null || isAddress(serviceId)) {
            return delegate.execute(request, options);
        }
        ServiceInstance chosen = choose(serviceId);
        if (chosen != null) {
            return executeAgainst(request, chosen, options);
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
        return executeAgainst(request, instance, options);
    }

    /** 标准负载均衡器优先；WebFlux 应用里没有它，返回 null 交给注册中心轮询。 */
    private ServiceInstance choose(String serviceId) {
        if (loadBalancerClient == null) {
            return null;
        }
        try {
            return loadBalancerClient.choose(serviceId);
        } catch (RuntimeException e) {
            LOG.debug("Mango load balancer choose failed: service={}, reason={}", serviceId, e.toString());
            return null;
        }
    }

    private Response executeAgainst(Request request, ServiceInstance instance, Request.Options options)
            throws IOException {
        URI uri = URI.create(request.url());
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
