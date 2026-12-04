package io.mango.infra.persistence.starter.datasource;

import io.mango.infra.persistence.api.datasource.PersistenceDataSourceContext;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.Order;
import org.springframework.util.StringUtils;

import java.lang.reflect.Method;

/**
 * {@link PersistenceDataSource} 注解路由。
 *
 * <p>给没有模块映射的代码用（例如运维脚本、定时任务）。模块映射内的 mapper 由
 * {@link ModuleMapperDataSourceInterceptor} 在语句级决定数据源，两者指向不同库时会被
 * {@link PersistenceDataSourceContext} 的守卫拒绝，而不是静默串库。
 */
@Aspect
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class PersistenceDataSourceAspect {

    @Around("@within(io.mango.infra.persistence.starter.datasource.PersistenceDataSource) "
            + "|| @annotation(io.mango.infra.persistence.starter.datasource.PersistenceDataSource)")
    public Object route(ProceedingJoinPoint point) throws Throwable {
        String dataSourceName = resolveDataSourceName(point);
        if (!StringUtils.hasText(dataSourceName)) {
            return point.proceed();
        }
        try (PersistenceDataSourceContext.Scope ignored = PersistenceDataSourceContext.use(dataSourceName)) {
            return point.proceed();
        }
    }

    private String resolveDataSourceName(ProceedingJoinPoint point) {
        Method method = ((MethodSignature) point.getSignature()).getMethod();
        PersistenceDataSource methodAnnotation = AnnotatedElementUtils.findMergedAnnotation(method,
                PersistenceDataSource.class);
        if (methodAnnotation != null) {
            return methodAnnotation.value();
        }
        Class<?> targetClass = point.getTarget() == null ? method.getDeclaringClass() : point.getTarget().getClass();
        PersistenceDataSource classAnnotation = AnnotatedElementUtils.findMergedAnnotation(targetClass,
                PersistenceDataSource.class);
        return classAnnotation == null ? "" : classAnnotation.value();
    }
}
