package io.mango.infra.persistence.starter.datasource.job;

import io.mango.infra.persistence.starter.datasource.MarkerEntity;
import io.mango.infra.persistence.starter.datasource.PersistenceDataSource;

import org.springframework.transaction.annotation.Transactional;

/** 类级注解把整个服务指到主库；方法级注解可以再覆盖回来；未知库名回退到包映射。 */
@PersistenceDataSource("primary")
public class ClassAnnotatedJobService {

    private final JobMarkerMapper mapper;

    public ClassAnnotatedJobService(JobMarkerMapper mapper) {
        this.mapper = mapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public void saveToPrimary(long id, String name) {
        mapper.insert(new MarkerEntity(id, name));
    }

    @PersistenceDataSource("job")
    @Transactional(rollbackFor = Exception.class)
    public void saveBackToJob(long id, String name) {
        mapper.insert(new MarkerEntity(id, name));
    }

    @PersistenceDataSource("not-exists")
    @Transactional(rollbackFor = Exception.class)
    public void saveWithUnknownDatasource(long id, String name) {
        mapper.insert(new MarkerEntity(id, name));
    }
}
