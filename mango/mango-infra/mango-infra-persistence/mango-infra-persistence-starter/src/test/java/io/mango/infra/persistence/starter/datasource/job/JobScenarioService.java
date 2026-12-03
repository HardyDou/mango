package io.mango.infra.persistence.starter.datasource.job;

import io.mango.infra.persistence.starter.datasource.MarkerEntity;
import io.mango.infra.persistence.starter.datasource.MarkerMapper;
import io.mango.infra.persistence.starter.datasource.notice.NoticeMarkerService;

import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 模块事务里再访问别的库的典型写法：只读主库、写另一个模块库、REQUIRES_NEW 跨库。 */
public class JobScenarioService {

    private final JobMarkerMapper jobMapper;

    private final MarkerMapper primaryMapper;

    private final NoticeMarkerService noticeService;

    public JobScenarioService(JobMarkerMapper jobMapper, MarkerMapper primaryMapper,
            NoticeMarkerService noticeService) {
        this.jobMapper = jobMapper;
        this.primaryMapper = primaryMapper;
        this.noticeService = noticeService;
    }

    /** 模块事务里写本库与主库：主库那条不随模块事务回滚。 */
    @Transactional(rollbackFor = Exception.class)
    public void saveJobAndPrimaryThenFail(long id, String jobName, String primaryName) {
        jobMapper.insert(new MarkerEntity(id, jobName));
        primaryMapper.insert(new MarkerEntity(id + 100, primaryName));
        throw new IllegalStateException("boom-after-primary");
    }

    /** 模块事务里读主库：各走各的连接，谁也不串到对方库。 */
    @Transactional(rollbackFor = Exception.class)
    public int saveJobThenReadPrimary(long id, String name) {
        jobMapper.insert(new MarkerEntity(id, name));
        List<MarkerEntity> primaryRows = primaryMapper.selectList(null);
        return primaryRows.size();
    }

    /** 模块事务里写另一个模块的库：内层独立提交，外层回滚不会撤销。 */
    @Transactional(rollbackFor = Exception.class)
    public void saveJobAndNoticeThenFail(long id, String jobName) {
        jobMapper.insert(new MarkerEntity(id, jobName));
        noticeService.save(id, "notice-committed");
        throw new IllegalStateException("boom-after-notice");
    }

    /** REQUIRES_NEW 跨库：内层先提交，外层回滚只撤自己的库。 */
    @Transactional(rollbackFor = Exception.class)
    public void saveJobThenNoticeInNewTransactionThenFail(long id, String jobName) {
        jobMapper.insert(new MarkerEntity(id, jobName));
        noticeService.saveInNewTransaction(id, "notice-requires-new");
        throw new IllegalStateException("boom-after-requires-new");
    }
}
