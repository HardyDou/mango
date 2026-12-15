package io.mango.authorization.api;

import io.mango.authorization.api.annotation.InternalAccess;
import io.mango.common.result.R;
import io.mango.authorization.api.query.LoadUserAuthorizationQuery;
import io.mango.authorization.api.vo.AuthorizationSnapshotVO;
import jakarta.validation.Valid;

/**
 * 授权查询远程契约。
 */
public interface AuthorizationApi {

    @InternalAccess(desc = "查询成员授权快照")
    R<AuthorizationSnapshotVO> loadUserAuthorization(@Valid LoadUserAuthorizationQuery query);
}
