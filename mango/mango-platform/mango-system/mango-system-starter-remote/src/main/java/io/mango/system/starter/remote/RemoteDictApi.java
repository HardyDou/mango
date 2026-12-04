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

import java.util.List;

/**
 * 基于远程调用的 {@link DictApi} 实现，只提供读取能力。
 *
 * <p>字典管理写方法没有跨模块调用场景，未实现时直接失败，避免用远程写改动别的模块数据。
 */
public class RemoteDictApi implements DictApi {

    private static final String UNSUPPORTED = "字典管理能力未在本服务开放，请通过系统模块的接口维护字典";

    private final SysDictFeignClient client;

    public RemoteDictApi(SysDictFeignClient client) {
        this.client = client;
    }

    @Override
    public R<List<DictOptionVO>> getOptions(String typeCode) {
        return client.getOptions(typeCode);
    }

    @Override
    public R<List<DictOptionGroupVO>> getOptionsBatch(DictOptionsBatchQuery query) {
        return client.getOptionsBatch(query);
    }

    @Override
    public R<List<DictTypeVO>> listTypes(String domainCode) {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }

    @Override
    public R<DictTypeVO> getType(Long id) {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }

    @Override
    public R<Long> createType(SaveDictTypeCommand command) {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }

    @Override
    public R<Boolean> updateType(SaveDictTypeCommand command) {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }

    @Override
    public R<Boolean> deleteType(Long id) {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }

    @Override
    public R<List<DictDataVO>> listData(Long typeId) {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }

    @Override
    public R<DictDataVO> getData(Long id) {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }

    @Override
    public R<Long> createData(SaveDictDataCommand command) {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }

    @Override
    public R<Boolean> updateData(SaveDictDataCommand command) {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }

    @Override
    public R<Boolean> deleteData(Long id) {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }

    @Override
    public R<List<DictTreeNodeVO>> getTreeOptions(String typeCode) {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }
}
