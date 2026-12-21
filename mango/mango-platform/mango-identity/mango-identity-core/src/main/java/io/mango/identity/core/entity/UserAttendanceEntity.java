package io.mango.identity.core.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.mango.infra.persistence.api.entity.TenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 用户出勤状态实体。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("identity_user_attendance")
public class UserAttendanceEntity extends TenantEntity {

    private static final long serialVersionUID = 1L;

    private Long userId;
    private String attendanceStatus;
    private LocalDateTime effectiveFrom;
    private LocalDateTime effectiveTo;
    private String remark;
}
