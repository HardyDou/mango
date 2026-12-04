package io.mango.system.starter.remote;

import io.mango.common.result.R;
import io.mango.system.api.DictApi;
import io.mango.system.api.command.SaveDictDataCommand;
import io.mango.system.api.command.SaveDictTypeCommand;
import io.mango.system.api.query.DictOptionsBatchQuery;
import io.mango.system.api.vo.DictDataVO;
import io.mango.system.api.vo.DictOptionGroupVO;
import io.mango.system.api.vo.DictOptionVO;
import io.mango.system.api.vo.DictTreeNodeVO;
import io.mango.system.api.vo.DictTypeVO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.cloud.openfeign.SpringQueryMap;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * 字典远程客户端。
 *
 * <p>按模块分层约定继承 {@link DictApi} 并逐方法补充 HTTP 映射；实际对外暴露的仍然是
 * {@link RemoteDictApi}，写方法在那边直接拒绝，远程写不会跨模块改别的模块数据。
 */
@FeignClient(name = "mango-system", contextId = "sysDictFeignClient", path = "/system/dict")
public interface SysDictFeignClient extends DictApi {

    @Override
    @GetMapping("/type/list")
    R<List<DictTypeVO>> listTypes(@RequestParam(value = "domainCode", required = false) String domainCode);

    @Override
    @GetMapping("/type/detail")
    R<DictTypeVO> getType(@RequestParam("id") Long id);

    @Override
    @PostMapping("/type")
    R<Long> createType(@RequestBody SaveDictTypeCommand command);

    @Override
    @PutMapping("/type")
    R<Boolean> updateType(@RequestBody SaveDictTypeCommand command);

    @Override
    @DeleteMapping("/type")
    R<Boolean> deleteType(@RequestParam("id") Long id);

    @Override
    @GetMapping("/data/list")
    R<List<DictDataVO>> listData(@RequestParam(value = "typeId", required = false) Long typeId);

    @Override
    @GetMapping("/data/detail")
    R<DictDataVO> getData(@RequestParam("id") Long id);

    @Override
    @PostMapping("/data")
    R<Long> createData(@RequestBody SaveDictDataCommand command);

    @Override
    @PutMapping("/data")
    R<Boolean> updateData(@RequestBody SaveDictDataCommand command);

    @Override
    @DeleteMapping("/data")
    R<Boolean> deleteData(@RequestParam("id") Long id);

    @Override
    @GetMapping("/data/options")
    R<List<DictOptionVO>> getOptions(@RequestParam("typeCode") String typeCode);

    @Override
    @GetMapping("/data/options/batch")
    R<List<DictOptionGroupVO>> getOptionsBatch(@SpringQueryMap DictOptionsBatchQuery query);

    @Override
    @GetMapping("/data/tree")
    R<List<DictTreeNodeVO>> getTreeOptions(@RequestParam("typeCode") String typeCode);
}
