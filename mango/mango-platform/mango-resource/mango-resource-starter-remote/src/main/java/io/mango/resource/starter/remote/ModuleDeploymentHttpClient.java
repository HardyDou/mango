package io.mango.resource.starter.remote;

import io.mango.common.result.R;
import io.mango.infra.feign.starter.ModuleTargetResolver;
import io.mango.resource.api.vo.ModuleDeploymentVO;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.Collection;
import java.util.List;

/**
 * 资源注册中心的模块部署位置 HTTP 客户端。
 */
public class ModuleDeploymentHttpClient implements ModuleDeploymentClient {

    private static final String DEPLOYMENT_PATH = "/resource/module-deployments";
    private static final String RESOURCE_MODULE = "mango-resource";
    private static final String INTERNAL_CALL_HEADER = "X-Internal-Call";
    private static final ParameterizedTypeReference<R<List<ModuleDeploymentVO>>> RESULT_TYPE =
            new ParameterizedTypeReference<>() { };

    private final RestClient restClient;
    private final ModuleTargetResolver moduleTargetResolver;
    private final LoadBalancerClient loadBalancerClient;
    private final String serviceName;
    private final String sharedSecret;

    public ModuleDeploymentHttpClient(RestClient restClient, ModuleTargetResolver moduleTargetResolver,
                                      LoadBalancerClient loadBalancerClient, String serviceName,
                                      String sharedSecret) {
        this.restClient = restClient;
        this.moduleTargetResolver = moduleTargetResolver;
        this.loadBalancerClient = loadBalancerClient;
        this.serviceName = serviceName;
        this.sharedSecret = sharedSecret;
    }

    @Override
    public List<ModuleDeploymentVO> findDeployments(Collection<String> moduleCodes) {
        if (moduleCodes == null || moduleCodes.isEmpty()) {
            return List.of();
        }
        URI requestUri = URI.create(authority(resolveInstanceUri(centerUri()))
                + normalize(resolveInstanceUri(centerUri()).getRawPath()) + DEPLOYMENT_PATH
                + "?moduleCodes=" + String.join(",", moduleCodes));
        R<List<ModuleDeploymentVO>> result = restClient.get()
                .uri(requestUri)
                .headers(headers -> {
                    if (sharedSecret != null && !sharedSecret.isBlank()) {
                        headers.set(INTERNAL_CALL_HEADER, sharedSecret);
                    }
                })
                .retrieve()
                .body(RESULT_TYPE);
        return result == null || result.getData() == null ? List.of() : result.getData();
    }

    private URI centerUri() {
        return moduleTargetResolver.resolveServiceUri(RESOURCE_MODULE)
                .orElseGet(() -> URI.create("http://" + serviceName));
    }

    private URI resolveInstanceUri(URI targetUri) {
        if (loadBalancerClient == null || targetUri.getHost() == null || targetUri.getPort() >= 0) {
            return targetUri;
        }
        ServiceInstance instance = loadBalancerClient.choose(targetUri.getHost());
        return instance == null ? targetUri : instance.getUri();
    }

    private String authority(URI uri) {
        return uri.getPort() >= 0 ? uri.getScheme() + "://" + uri.getHost() + ":" + uri.getPort()
                : uri.getScheme() + "://" + uri.getHost();
    }

    private String normalize(String path) {
        if (path == null || path.isBlank() || "/".equals(path)) {
            return "";
        }
        return path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
    }
}
