package io.mango.system.starter.remote;

import io.mango.common.result.R;
import io.mango.system.api.SysConfigApi;
import io.mango.system.api.command.SaveSysConfigCommand;
import io.mango.system.api.enums.ConfigTypeEnum;
import io.mango.system.api.vo.SysConfigVO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * 系统配置远程客户端。
 */
@FeignClient(name = "mango-system", contextId = "sysConfigFeignClient", path = "/system/config")
public interface SysConfigFeignClient extends SysConfigApi {

    @Override
    @GetMapping("/list")
    R<List<SysConfigVO>> list(@RequestParam(value = "type", required = false) String type,
                              @RequestParam(value = "domainCode", required = false) String domainCode);

    @Override
    @GetMapping("/detail")
    R<SysConfigVO> get(@RequestParam("id") Long id);

    @Override
    @PostMapping
    R<Long> create(@RequestBody SaveSysConfigCommand command);

    @Override
    @PutMapping
    R<Boolean> update(@RequestBody SaveSysConfigCommand command);

    @Override
    @DeleteMapping
    R<Boolean> delete(@RequestParam("id") Long id);

    @Override
    @PutMapping("/value")
    R<Boolean> updateValue(@RequestParam("id") Long id, @RequestParam("value") String value);

    @Override
    @GetMapping("/type")
    R<List<SysConfigVO>> listByType(@RequestParam("type") ConfigTypeEnum type,
                                    @RequestParam(value = "domainCode", required = false) String domainCode);

    @Override
    @GetMapping("/groups")
    R<List<String>> groups();

    @Override
    @GetMapping("/value-types")
    R<List<String>> valueTypes();
}
