package io.mango.infra.persistence.starter.datasource.job;

import io.mango.infra.persistence.starter.datasource.MarkerEntity;

import org.springframework.transaction.annotation.Transactional;

/**
 * 模块服务：包名映射到 job 库，不写事务管理器名，验证默认事务管理器按模块选库。
 */
public class JobMarkerService {

    private final JobMarkerMapper mapper;

    public JobMarkerService(JobMarkerMapper mapper) {
        this.mapper = mapper;
    }

    @Transactional
    public void save(Long id, String name) {
        mapper.insert(new MarkerEntity(id, name));
    }

    /**
     * 先写一条再失败：库内回滚必须只作用于 job 库。
     */
    @Transactional
    public void saveThenFail(Long id, String name) {
        mapper.insert(new MarkerEntity(id, name));
        throw new IllegalStateException("boom");
    }

    public String nameOf(Long id) {
        MarkerEntity entity = mapper.selectById(id);
        return entity == null ? null : entity.getName();
    }

    @Transactional
    public void clear() {
        mapper.deleteById(1L);
    }
}
