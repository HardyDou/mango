package io.mango.authorization.starter.remote;

import io.mango.authorization.api.RoleApi;
import io.mango.authorization.api.command.AssignRoleMenusCommand;
import io.mango.authorization.api.command.AssignSubjectRolesCommand;
import io.mango.authorization.api.command.RoleCommand;
import io.mango.authorization.api.request.SubjectRoleBatchRequest;
import io.mango.authorization.api.vo.MenuVO;
import io.mango.authorization.api.vo.RoleVO;
import io.mango.authorization.api.vo.SubjectRoleSummaryVO;
import io.mango.common.result.R;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/** 角色远程客户端。 */
@FeignClient(name = "mango-authorization", contextId = "roleFeignClient", path = "/authorization/roles")
public interface RoleFeignClient extends RoleApi {

    @Override
    @GetMapping
    R<List<RoleVO>> list();

    @Override
    @GetMapping("/detail")
    R<RoleVO> get(@RequestParam(name = "id") Long id);

    @Override
    @PostMapping
    R<Long> create(@RequestBody RoleCommand command);

    @Override
    @PutMapping
    R<Boolean> update(@RequestBody RoleCommand command);

    @Override
    @DeleteMapping
    R<Boolean> delete(@RequestParam(name = "id") Long id);

    @Override
    @GetMapping("/subjects")
    R<List<RoleVO>> getSubjectRoles(@RequestParam(name = "subjectId") Long subjectId);

    @Override
    @PostMapping("/subjects/batch")
    R<List<SubjectRoleSummaryVO>> getSubjectRolesBatch(@RequestBody SubjectRoleBatchRequest request);

    @Override
    @PostMapping("/subjects")
    R<Boolean> assignRoles(@RequestBody AssignSubjectRolesCommand command);

    @Override
    @GetMapping("/menus")
    R<List<Long>> getRoleMenuIds(@RequestParam(name = "roleId") Long roleId);

    @Override
    @GetMapping("/assignable-menus")
    R<List<MenuVO>> listAssignableMenus(@RequestParam(name = "appCode", required = false) String appCode);

    @Override
    @PostMapping("/menus")
    R<Boolean> assignMenus(@RequestBody AssignRoleMenusCommand command);
}
