package io.mango.infra.persistence.starter.datasource;

import io.mango.infra.persistence.api.datasource.PersistenceDataSourceContext;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;

import java.util.Optional;

/**
 * 按服务所在包把 {@code @Transactional} 绑到模块自己的事务管理器上。
 *
 * <p>只影响事务管理器的选择：mapper 归属优先于模块包，因此模块事务里调用别的模块的 mapper
 * 仍然走各自库，不会串库（跨库写入独立提交，外层回滚撤销不了，框架只打 WARN）。
 */
@Aspect
public class ModuleDataSourceAspect implements Ordered {

    private final PersistenceModuleDataSourceDefaults moduleDefaults;

    public ModuleDataSourceAspect(PersistenceModuleDataSourceDefaults moduleDefaults) {
        this.moduleDefaults = moduleDefaults;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    @Around("@annotation(org.springframework.transaction.annotation.Transactional)")
    public Object bindModuleDataSource(ProceedingJoinPoint joinPoint) throws Throwable {
        Optional<String> dataSourceName = moduleDefaults.resolvePackage(
                joinPoint.getSignature().getDeclaringType().getPackageName());
        if (dataSourceName.isEmpty()) {
            return joinPoint.proceed();
        }
        try (PersistenceDataSourceContext.Scope ignored = PersistenceDataSourceContext.useModule(dataSourceName.get())) {
            return joinPoint.proceed();
        }
    }
}
