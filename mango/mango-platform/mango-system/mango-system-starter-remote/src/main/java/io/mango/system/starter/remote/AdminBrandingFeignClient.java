package io.mango.system.starter.remote;

import io.mango.common.result.R;
import io.mango.system.api.AdminBrandingApi;
import io.mango.system.api.command.SaveAdminBrandingCommand;
import io.mango.system.api.vo.AdminBrandingVO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 网站配置远程客户端。
 */
@FeignClient(name = "mango-system", contextId = "adminBrandingFeignClient", path = "/system/admin-branding")
public interface AdminBrandingFeignClient extends AdminBrandingApi {

    @Override
    @GetMapping
    R<AdminBrandingVO> get();

    @Override
    @GetMapping("/public")
    R<AdminBrandingVO> publicConfig();

    @Override
    @PutMapping
    R<Boolean> save(@RequestBody SaveAdminBrandingCommand command);
}
