package io.mango.authorization.api.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 授权应用 VO。
 * <p>
 * 基础字段来自 authorization_app。
 */
@Data
@Schema(description = "授权应用信息")
public class AppVO implements Serializable {

    private static final long serialVersionUID = 1L;
    @Schema(description = "应用ID")
    private Long appId;
    @Schema(description = "应用编码")
    private String appCode;
    @Schema(description = "应用名称")
    private String appName;
    @Schema(description = "允许的登录上下文")
    private List<AppLoginContextVO> loginContexts = new ArrayList<>();
    @Schema(description = "应用图标")
    private String icon;
    @Schema(description = "排序号")
    private Integer sort;
    @Schema(description = "状态：0-禁用，1-启用")
    private Integer status;
    @Schema(description = "备注")
    private String remark;
    @Schema(description = "允许的登录方式")
    private List<String> loginMethods = new ArrayList<>();
    @Schema(description = "access token 有效期（分钟），空表示全局默认")
    private Integer accessTokenTtl;
    @Schema(description = "refresh token 有效期（分钟），空表示全局默认")
    private Integer refreshTokenTtl;
    @Schema(description = "创建时间")
    private LocalDateTime createTime;
    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
