package io.mango.authorization.api.command;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 授权应用入口创建或修改命令。
 */
@Data
@Schema(description = "授权应用创建或修改命令，包含前端运行配置字段")
public class AppCommand implements Serializable {

    private static final long serialVersionUID = 1L;
    @Schema(description = "应用ID，创建时为空，修改时必填")
    @Positive(message = "应用ID必须为正数")
    private Long appId;

    @Schema(description = "应用编码")
    @NotBlank(message = "应用编码不能为空")
    @Size(max = 64, message = "应用编码最多64个字符")
    private String appCode;

    @Schema(description = "应用名称")
    @NotBlank(message = "应用名称不能为空")
    @Size(max = 100, message = "应用名称最多100个字符")
    private String appName;


    @Schema(description = "应用允许的登录上下文列表")
    @Valid
    @NotEmpty(message = "应用至少需要一个登录上下文")
    private List<AppLoginContextCommand> loginContexts = new ArrayList<>();

    @Schema(description = "应用图标")
    @Size(max = 64, message = "图标最多64个字符")
    private String icon;

    @Schema(description = "排序号")
    @Min(value = 0, message = "排序号最小值为0")
    private Integer sort;

    @Schema(description = "状态：0-禁用，1-启用")
    @NotNull(message = "状态不能为空")
    @Min(value = 0, message = "状态最小值为0")
    @Max(value = 1, message = "状态最大值为1")
    private Integer status;

    @Schema(description = "备注")
    @Size(max = 500, message = "备注最多500个字符")
    private String remark;

    @Schema(description = "允许的登录方式：PASSWORD、WECHAT；为空表示不限制")
    @Size(max = 10, message = "登录方式最多10个")
    private List<@Size(max = 32, message = "单个登录方式最多32个字符") String> loginMethods;

    @Schema(description = "access token 有效期（分钟），为空使用全局默认")
    @Min(value = 1, message = "access token 有效期最小为1分钟")
    @Max(value = 43200, message = "access token 有效期最大为43200分钟")
    private Integer accessTokenTtl;

    @Schema(description = "refresh token 有效期（分钟），为空使用全局默认")
    @Min(value = 1, message = "refresh token 有效期最小为1分钟")
    @Max(value = 43200, message = "refresh token 有效期最大为43200分钟")
    private Integer refreshTokenTtl;
}
