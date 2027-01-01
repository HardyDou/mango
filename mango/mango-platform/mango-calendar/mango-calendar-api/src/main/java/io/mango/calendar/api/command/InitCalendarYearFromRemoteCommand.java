package io.mango.calendar.api.command;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

@Data
@Schema(description = "从远程数据源初始化日历年度命令")
public class InitCalendarYearFromRemoteCommand implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "日历编码不能为空")
    @Schema(description = "日历编码", requiredMode = Schema.RequiredMode.REQUIRED)
    private String calendarCode;

    @NotNull(message = "年度不能为空")
    @Min(value = 1900, message = "年度不能早于1900")
    @Max(value = 2100, message = "年度不能晚于2100")
    @Schema(description = "年度，例如 2027", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer year;

    @Schema(description = "是否覆盖已存在年度数据")
    @NotNull(message = "是否覆盖不能为空")
    private Boolean overwrite = false;

    @Size(max = 2048, message = "远程日历地址长度不能超过2048")
    @Schema(description = "本次初始化使用的远程日历地址，支持 {calendarCode}/{year} 占位符；留空时使用系统配置地址")
    private String sourceUrl;
}
