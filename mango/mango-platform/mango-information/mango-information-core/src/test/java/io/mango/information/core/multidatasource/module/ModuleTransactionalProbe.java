package io.mango.information.core.multidatasource.module;

import io.mango.infra.persistence.api.datasource.PersistenceDataSourceContext;
import io.mango.infra.persistence.starter.datasource.PersistenceDataSource;
import io.mango.information.core.entity.InformationFormEntity;
import io.mango.information.core.mapper.InformationFormMapper;

import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.concurrent.Future;

/**
 * 模块包内的服务：方法上没有 transactionManager、也没有数据源注解，应自动落到模块库。
 */
public class ModuleTransactionalProbe {

    private final InformationFormMapper formMapper;

    public ModuleTransactionalProbe(InformationFormMapper formMapper) {
        this.formMapper = formMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public void insertThenFail(String code) {
        formMapper.insert(form(code));
        throw new IllegalStateException("boom");
    }

    @Transactional(rollbackFor = Exception.class)
    public void insert(String code) {
        formMapper.insert(form(code));
    }

    @Transactional(rollbackFor = Exception.class)
    public int insertThenCount(String code) {
        formMapper.insert(form(code));
        return Math.toIntExact(formMapper.selectCount(null));
    }

    /** 方法级注解覆盖模块默认值。 */
    @PersistenceDataSource("primary")
    @Transactional(rollbackFor = Exception.class)
    public void insertIntoPrimary(String code) {
        formMapper.insert(form(code));
    }

    /** 没有事务的写入也落模块库：靠 mapper 语句级路由，不依赖 @Transactional。 */
    public void insertWithoutTransaction(String code) {
        formMapper.insert(form(code));
    }

    /** 事务内走 HTTP（这里用空调用模拟远端模块）之后，本模块写入仍应落在模块库。 */
    @Transactional(rollbackFor = Exception.class)
    public void insertAfterRemoteCall(Runnable remoteCall, String code) {
        remoteCall.run();
        formMapper.insert(form(code));
    }

    /** 事务内显式切库必须被守卫拒绝，避免静默串库。 */
    @Transactional(rollbackFor = Exception.class)
    public void switchDatasourceInsideTransaction() {
        PersistenceDataSourceContext.use("primary").close();
    }

    /** 线程池里没有事务、也不经过切面，只能靠 TTL 继承模块库归属。 */
    @Transactional(readOnly = true)
    public Future<?> insertInPool(AsyncTaskExecutor executor, String code) {
        return executor.submit(() -> formMapper.insert(form(code)));
    }

    private InformationFormEntity form(String code) {
        InformationFormEntity entity = new InformationFormEntity();
        entity.setTenantId("1");
        entity.setFormCode(code);
        entity.setFormName(code);
        entity.setDefinitionJson("{\"fields\":[]}");
        entity.setStatus("DRAFT");
        entity.setServerSecret("secret-" + code);
        entity.setServerSecretDigest("digest-" + code);
        LocalDateTime now = LocalDateTime.now();
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        entity.setCreatedBy(0L);
        entity.setUpdatedBy(0L);
        return entity;
    }
}
