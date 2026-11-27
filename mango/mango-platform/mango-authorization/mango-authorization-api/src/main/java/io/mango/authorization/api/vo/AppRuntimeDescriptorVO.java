package io.mango.authorization.api.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 当前主体可访问的前端运行描述。
 */
@Data
@Schema(description = "当前主体可访问的前端运行描述")
public class AppRuntimeDescriptorVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 当前主体可访问的前端运行单元。 */
    @Schema(description = "当前主体可访问的前端运行单元")
    private List<AppVO> apps = new ArrayList<>();
}
