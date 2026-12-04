package io.mango.infra.persistence.starter.datasource.job;

import io.mango.infra.persistence.starter.datasource.PersistenceDataSource;
import io.mango.infra.persistence.starter.datasource.MarkerEntity;
import org.springframework.transaction.annotation.Transactional;

/**
 * 注解优先：包名映射到 job 库，但方法显式声明用默认库。
 */
public class JobOverrideService {

    private final JobMarkerMapper mapper;

    public JobOverrideService(JobMarkerMapper mapper) {
        this.mapper = mapper;
    }

    @PersistenceDataSource("primary")
    @Transactional
    public void save(Long id, String name) {
        mapper.insert(new MarkerEntity(id, name));
    }
}
