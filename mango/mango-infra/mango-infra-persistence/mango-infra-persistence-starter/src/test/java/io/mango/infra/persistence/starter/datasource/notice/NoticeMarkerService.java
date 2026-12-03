package io.mango.infra.persistence.starter.datasource.notice;

import io.mango.infra.persistence.starter.datasource.MarkerEntity;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 独立的第二个模块：既做普通事务，也能以 REQUIRES_NEW 加入别人的流程。 */
public class NoticeMarkerService {

    private final NoticeMarkerMapper mapper;

    public NoticeMarkerService(NoticeMarkerMapper mapper) {
        this.mapper = mapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(long id, String name) {
        mapper.insert(new MarkerEntity(id, name));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void saveInNewTransaction(long id, String name) {
        mapper.insert(new MarkerEntity(id, name));
    }

    public long count() {
        return mapper.selectCount(null);
    }
}
