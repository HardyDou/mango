package io.mango.resource.core.service.impl;

import io.mango.resource.api.vo.ModuleDeploymentVO;
import io.mango.resource.core.service.IModuleDeploymentQueryService;
import io.mango.resource.core.sync.ResourceModuleDeploymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;

/**
 * 模块部署位置查询实现。
 */
@Service
@RequiredArgsConstructor
public class ModuleDeploymentQueryService implements IModuleDeploymentQueryService {

    private final ResourceModuleDeploymentRepository deploymentRepository;

    @Override
    public List<ModuleDeploymentVO> findDeployments(Collection<String> moduleCodes) {
        if (moduleCodes == null || moduleCodes.isEmpty()) {
            return List.of();
        }
        return deploymentRepository.findDeployments(moduleCodes);
    }
}
