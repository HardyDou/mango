package io.mango.resource.api.query;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * 模块部署位置查询条件。
 */
@Data
@Schema(description = "模块部署位置查询")
public class ModuleDeploymentQuery {

    @NotEmpty(message = "模块编码不能为空")
    @Schema(description = "模块名或模块编码，多个用逗号分隔")
    private List<String> moduleCodes;
}
