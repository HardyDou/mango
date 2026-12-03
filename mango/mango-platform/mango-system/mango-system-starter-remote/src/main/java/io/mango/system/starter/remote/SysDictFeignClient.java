package io.mango.system.starter.remote;

import io.mango.common.result.R;
import io.mango.system.api.query.DictOptionsBatchQuery;
import io.mango.system.api.vo.DictOptionGroupVO;
import io.mango.system.api.vo.DictOptionVO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.cloud.openfeign.SpringQueryMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * 字典读取远程客户端。
 *
 * <p>只声明跨模块读取需要的两个方法。故意不继承 {@code DictApi}：Feign 要求接口上每个方法都有
 * HTTP 注解，继承未映射的方法会在创建客户端时直接失败。
 */
@FeignClient(name = "mango-system", contextId = "sysDictFeignClient", path = "/system/dict")
public interface SysDictFeignClient {

    @GetMapping("/data/options")
    R<List<DictOptionVO>> getOptions(@RequestParam("typeCode") String typeCode);

    @GetMapping("/data/options/batch")
    R<List<DictOptionGroupVO>> getOptionsBatch(@SpringQueryMap DictOptionsBatchQuery query);
}
