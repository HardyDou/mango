package io.mango.plugin.baseline;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.maven.plugin.MojoExecutionException;

/**
 * 资源声明只写进 resource 表，因此资源基线只需要 resource 模块所在的那一个数据源组；
 * 其它组各自生成表结构基线即可。
 */
final class ResourceBaselineGroup {

    static final String MODULE = "resource";

    private ResourceBaselineGroup() {
    }

    /**
     * @return resource 模块所在的数据源组；关闭资源基线时调用方传 {@code enabled=false}
     */
    static String resolve(boolean enabled, Map<String, List<String>> groups)
            throws MojoExecutionException {
        if (!enabled) {
            return null;
        }
        List<String> owners = new ArrayList<>();
        for (Map.Entry<String, List<String>> group : groups.entrySet()) {
            if (group.getValue().contains(MODULE)) {
                owners.add(group.getKey());
            }
        }
        if (owners.size() == 1) {
            return owners.get(0);
        }
        if (owners.isEmpty() && groups.size() == 1) {
            return groups.keySet().iterator().next();
        }
        throw new MojoExecutionException(
                "MANGO-BASELINE-048 Resource baseline generation requires module " + MODULE
                        + " in exactly one datasource group; found in " + owners
                        + "; groups=" + groups.keySet());
    }
}
