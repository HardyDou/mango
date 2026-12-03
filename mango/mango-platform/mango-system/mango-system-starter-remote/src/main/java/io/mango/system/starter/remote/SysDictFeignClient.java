package io.mango.system.starter.remote;

import io.mango.common.result.R;
import io.mango.system.api.DictApi;
import io.mango.system.api.query.DictOptionsBatchQuery;
import io.mango.system.api.vo.DictOptionGroupVO;
import io.mango.system.api.vo.DictOptionVO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.cloud.openfeign.SpringQueryMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * 字典远程客户端。
 *
 * <p>只覆盖跨模块读取所需的两个方法（{@link DictApi#getOptions(String)} 与
 * {@link DictApi#getOptionsBatch(DictOptionsBatchQuery)}）。其余管理方法未映射，
 * 调用会直接失败，需要时再按同样的方式逐个补上，不在本模块提供写能力。
 */
@FeignClient(name = "mango-system", contextId = "sysDictFeignClient", path = "/system/dict")
public interface SysDictFeignClient extends DictApi {

    @Override
    @GetMapping("/data/options")
    R<List<DictOptionVO>> getOptions(@RequestParam("typeCode") String typeCode);

    @Override
    @GetMapping("/data/options/batch")
    R<List<DictOptionGroupVO>> getOptionsBatch(@SpringQueryMap DictOptionsBatchQuery query);
}
