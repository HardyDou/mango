package io.mango.authorization.starter.remote;

import io.mango.authorization.api.DataScopeApi;
import io.mango.authorization.api.command.SaveRoleDataScopeCommand;
import io.mango.authorization.api.query.EffectiveDataScopeQuery;
import io.mango.authorization.api.vo.EffectiveDataScopeVO;
import io.mango.authorization.api.vo.RoleDataScopeVO;
import io.mango.common.result.R;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.cloud.openfeign.SpringQueryMap;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * 数据权限远程客户端。
 *
 * <p>对应 {@code DataScopeController}（{@code /authorization/data-scopes}），
 * 供只装配远程 starter 的业务服务向平台查询生效数据权限。</p>
 */
@FeignClient(name = "mango-authorization", contextId = "dataScopeFeignClient", path = "/authorization/data-scopes")
public interface DataScopeFeignClient extends DataScopeApi {

    @Override
    @GetMapping("/roles")
    R<List<RoleDataScopeVO>> listRoleScopes(@RequestParam(name = "roleId") Long roleId);

    @Override
    @PostMapping("/roles")
    R<Boolean> saveRoleScope(@RequestBody SaveRoleDataScopeCommand command);

    @Override
    @DeleteMapping("/roles")
    R<Boolean> deleteRoleScope(@RequestParam(name = "roleId") Long roleId,
            @RequestParam(name = "resourceCode") String resourceCode);

    @Override
    @GetMapping("/effective")
    R<EffectiveDataScopeVO> effective(@SpringQueryMap EffectiveDataScopeQuery query);
}
