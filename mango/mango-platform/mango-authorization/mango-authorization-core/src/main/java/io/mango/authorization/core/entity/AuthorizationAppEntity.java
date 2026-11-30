package io.mango.authorization.core.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;


/**
 * 授权应用实体。
 * <p>
 * 仅承载授权域中的应用编码、登录上下文和管理元数据。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("authorization_app")
public class AuthorizationAppEntity extends AuthorizationBaseEntity {
    /** 应用 ID 兼容访问器，底层统一使用 Mango 主键。 */
    public Long getAppId() {
        return getId();
    }

    public void setAppId(Long appId) {
        setId(appId);
    }

    /** 应用编码。 */
    private String appCode;

    /** 应用名称。 */
    private String appName;

    /** 应用图标。 */
    private String icon;

    /** 排序号。 */
    private Integer sort;

    /** 状态：0-禁用，1-启用。 */
    private Integer status;

    /** 备注。 */
    private String remark;

    /** 允许的登录方式，逗号分隔；为空表示不限制。 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String loginMethods;

    /** 允许的来源域白名单，逗号分隔；为空表示不限制。 */
    /** access token 有效期（分钟）；为空使用全局默认。 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer accessTokenTtl;

    /** refresh token 有效期（分钟）；为空使用全局默认。 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer refreshTokenTtl;

    /** 创建时间。 */

    /** 更新时间。 */
}
