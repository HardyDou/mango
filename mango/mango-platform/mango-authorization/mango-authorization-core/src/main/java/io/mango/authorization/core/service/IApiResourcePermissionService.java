package io.mango.authorization.core.service;

/**
 * 权限标识管理端点的权限校验。
 *
 * <p>这些端点的 {@code @ApiAccess} 注解运行时没有读取方，是否允许访问只由注册表里那一行决定；
 * 一旦该行缺失或被同步删除，端点会退化成「任意登录用户可改任意接口的访问模式」。所以控制器调用
 * 本服务再做一次显式校验，不依赖注解被读取、也不依赖注册表恰好完整。</p>
 *
 * @author Mango
 */
public interface IApiResourcePermissionService {

    /**
     * 校验查询权限标识所需的权限码。
     */
    void requireListPermission();

    /**
     * 校验人工接管与释放接管所需的权限码。
     */
    void requireManualPermission();
}
