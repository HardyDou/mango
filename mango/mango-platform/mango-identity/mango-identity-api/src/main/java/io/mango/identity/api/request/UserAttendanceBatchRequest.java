package io.mango.identity.api.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 批量查询用户当前出勤状态请求。
 */
@Data
@Schema(description = "批量查询用户当前出勤状态请求")
public class UserAttendanceBatchRequest implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final int MAX_USER_IDS = 200;

    @NotEmpty(message = "用户ID列表不能为空")
    @Size(max = MAX_USER_IDS, message = "用户ID数量不能超过200")
    @Schema(description = "用户ID列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<@NotNull Long> userIds;

    public List<Long> getUserIds() {
        return userIds == null ? null : new ArrayList<>(userIds);
    }

    public void setUserIds(List<Long> userIds) {
        this.userIds = userIds == null ? null : new ArrayList<>(userIds);
    }
}
