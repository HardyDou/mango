package io.mango.auth.core.service;

import io.mango.authorization.api.vo.AppLoginContextVO;

import java.util.List;

/**
 * 登录准入契约：终端应用只允许其已配置、且处于启用状态的账户类型登录。
 *
 * @author Mango
 */
public interface ILoginAdmissionService {

    /**
     * 解析应用允许登录的上下文集合。
     *
     * @param appCode 应用编码，必填
     * @return 启用状态的登录上下文；授权模块未随当前应用部署时返回空集合
     */
    List<AppLoginContextVO> resolveContexts(String appCode);

    /**
     * 校验账户类型是否在该应用允许范围内。
     *
     * @param contexts  应用登录上下文
     * @param actorType 账号账户类型
     */
    void assertAllowed(List<AppLoginContextVO> contexts, String actorType);

    /**
     * 列出允许登录的账户类型。
     *
     * @param contexts 应用登录上下文
     * @return 账户类型集合，保持配置顺序
     */
    List<String> allowedActorTypes(List<AppLoginContextVO> contexts);

    /**
     * 指定账户类型可访问的应用编码集合，用于签发与刷新跨应用令牌。
     */
    List<String> accessibleAppCodes(String actorType);

    /**
     * 校验应用允许的登录方式。
     *
     * @param appCode 应用编码
     * @param method  登录方式：PASSWORD、WECHAT
     */
    void assertLoginMethod(String appCode, String method);

    /**
     * 应用自定义的 access token 有效期。
     *
     * @param appCode 应用编码
     * @return 秒数；未配置返回 null 表示使用全局默认
     */
    Long accessTokenTtlSeconds(String appCode);

    /**
     * 应用自定义的 refresh token 有效期。
     *
     * @param appCode 应用编码
     * @return 秒数；未配置返回 null 表示使用全局默认
     */
    Long refreshTokenTtlSeconds(String appCode);

    /**
     * 判断账户类型是否被允许。
     *
     * @param contexts  应用登录上下文
     * @param actorType 账户类型
     * @return 允许返回 true
     */
    boolean permitsActorType(List<AppLoginContextVO> contexts, String actorType);
}
