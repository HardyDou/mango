package io.mango.authorization.api;

import io.mango.authorization.api.command.AppCommand;
import io.mango.authorization.api.vo.AppRuntimeDescriptorVO;
import io.mango.authorization.api.vo.AppVO;
import io.mango.common.result.R;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

import java.util.List;

/**
 * 授权应用 API。
 * <p>
 * 授权应用表达用户入口和授权边界；前端加载方式由运行配置补充。
 */
public interface AppApi {

    R<List<AppVO>> list();

    R<AppVO> get(@Positive Long appId);

    R<List<AppVO>> runtime();

    R<AppRuntimeDescriptorVO> runtimeDescriptor(@NotBlank String appCode);

    R<AppVO> runtimeDetail(@NotBlank String appCode);

    /**
     * 按应用编码读取应用配置（含全部登录上下文），不按当前主体过滤。
     * <p>登录准入发生在主体身份确定之前，必须使用该入口。</p>
     */
    R<AppVO> getByCode(@NotBlank String appCode);

    /**
     * 列出指定账户类型可用的应用编码。
     * <p>用于签发跨应用令牌：只有启用的应用、且配置了该账户类型的登录上下文，才进入该账号的可用应用集合。</p>
     */
    R<List<String>> listAccessibleAppCodes(@NotBlank String actorType);

    R<Long> create(@Valid AppCommand command);

    R<Boolean> update(@Valid AppCommand command);

    R<Boolean> delete(@Positive Long appId);
}
