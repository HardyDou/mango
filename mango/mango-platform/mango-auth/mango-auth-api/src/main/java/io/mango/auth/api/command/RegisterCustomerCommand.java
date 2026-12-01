package io.mango.auth.api.command;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 客户自助注册命令（终端应用演示用）。
 *
 * @author Mango
 */
@Data
@Schema(description = "客户自助注册命令")
public class RegisterCustomerCommand {

    @Schema(description = "用户名", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "用户名不能为空")
    @Size(max = 100, message = "用户名最多100个字符")
    private String username;

    @Schema(description = "登录密码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 64, message = "密码长度需在6到64个字符之间")
    private String password;

    @Schema(description = "昵称")
    @Size(max = 100, message = "昵称最多100个字符")
    private String nickname;

    @Schema(description = "验证码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "验证码不能为空")
    @Size(max = 16, message = "验证码最多16个字符")
    private String captcha;

    @Schema(description = "终端应用编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "应用编码不能为空")
    @Size(max = 64, message = "应用编码最多64个字符")
    private String appCode;
}
