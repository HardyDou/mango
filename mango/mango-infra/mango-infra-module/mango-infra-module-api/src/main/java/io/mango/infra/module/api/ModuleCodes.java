package io.mango.infra.module.api;

import io.mango.common.contract.LocalCapabilityContract;

/**
 * 模块编号的规范形式：网关路由、注册中心 metadata、资源收执三处都用短码比较（{@code file}），
 * 而模块清单与配置里可以带 {@code mango-} 前缀（{@code mango-file}），统一在这里归一化。
 */
@LocalCapabilityContract
public final class ModuleCodes {

    private static final String PREFIX = "mango-";

    private ModuleCodes() {
    }

    /**
     * 去掉 {@code mango-} 前缀，空白视为空串。
     */
    public static String normalize(String moduleCode) {
        String trimmed = moduleCode == null ? "" : moduleCode.trim();
        return trimmed.startsWith(PREFIX) ? trimmed.substring(PREFIX.length()) : trimmed;
    }

    /**
     * 两个写法是否指向同一个模块（短码与全名互通）。
     */
    public static boolean same(String left, String right) {
        return normalize(left).equals(normalize(right));
    }
}
