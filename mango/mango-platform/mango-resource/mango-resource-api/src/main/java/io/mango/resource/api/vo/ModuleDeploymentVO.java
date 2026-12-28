package io.mango.resource.api.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 模块当前部署所在的服务。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "模块部署位置")
public class ModuleDeploymentVO {

    @Schema(description = "模块编码")
    private String moduleCode;

    @Schema(description = "承载该模块的服务编码（spring.application.name）")
    private String serviceCode;
}
