package io.mango.resource.starter.remote;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ModuleDeploymentHttpClientTest {

    private static final String SECRET = "module-deployment-secret";

    @Test
    void findDeployments_usesConfiguredServiceNameAndInternalToken() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ModuleDeploymentHttpClient client = new ModuleDeploymentHttpClient(
                builder.build(), null, "mango-resource", SECRET);

        server.expect(once(), request -> {
                    assertThat(request.getURI()).isEqualTo(
                            java.net.URI.create("http://mango-resource/resource/module-deployments?moduleCodes=system"));
                    assertThat(request.getMethod()).isEqualTo(HttpMethod.GET);
                    assertThat(request.getHeaders().getFirst("X-Internal-Call")).isEqualTo(SECRET);
                })
                .andRespond(withSuccess(
                        "{\"code\":200,\"data\":[{\"moduleCode\":\"system\",\"serviceCode\":\"mango-platform-app\"}]}",
                        MediaType.APPLICATION_JSON));

        var deployments = client.findDeployments(List.of("system"));

        assertThat(deployments).hasSize(1);
        assertThat(deployments.getFirst().getServiceCode()).isEqualTo("mango-platform-app");
        server.verify();
    }

    @Test
    void findDeployments_serviceNameUri_resolvesInstanceThroughLoadBalancer() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ModuleDeploymentHttpClient client = new ModuleDeploymentHttpClient(builder.build(),
                new FixedInstanceLoadBalancer(new DefaultServiceInstance(
                        "resource-1", "mango-resource", "127.0.0.1", 18081, false)),
                "mango-resource", "");

        server.expect(once(), request -> {
                    assertThat(request.getURI()).isEqualTo(java.net.URI.create(
                            "http://127.0.0.1:18081/resource/module-deployments?moduleCodes=system"));
                    assertThat(request.getHeaders().getFirst("X-Internal-Call")).isNull();
                })
                .andRespond(withSuccess("{\"code\":200,\"data\":[]}", MediaType.APPLICATION_JSON));

        assertThat(client.findDeployments(List.of("system"))).isEmpty();
    }

    private record FixedInstanceLoadBalancer(org.springframework.cloud.client.ServiceInstance instance)
            implements org.springframework.cloud.client.loadbalancer.LoadBalancerClient {

        @Override
        public <T> T execute(String serviceId,
                             org.springframework.cloud.client.loadbalancer.LoadBalancerRequest<T> request)
                throws java.io.IOException {
            return null;
        }

        @Override
        public <T> T execute(String serviceId, org.springframework.cloud.client.ServiceInstance serviceInstance,
                             org.springframework.cloud.client.loadbalancer.LoadBalancerRequest<T> request)
                throws java.io.IOException {
            return null;
        }

        @Override
        public org.springframework.cloud.client.ServiceInstance choose(String serviceId) {
            return instance;
        }

        @Override
        public <T> org.springframework.cloud.client.ServiceInstance choose(
                String serviceId, org.springframework.cloud.client.loadbalancer.Request<T> request) {
            return instance;
        }

        @Override
        public java.net.URI reconstructURI(org.springframework.cloud.client.ServiceInstance serviceInstance,
                                           java.net.URI original) {
            return original;
        }
    }
}
