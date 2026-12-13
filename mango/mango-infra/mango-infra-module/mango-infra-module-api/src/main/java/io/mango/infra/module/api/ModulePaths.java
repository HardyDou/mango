package io.mango.infra.module.api;

import io.mango.common.contract.LocalCapabilityContract;

/**
 * 部署基准与模块前缀的拼接规则，网关路由与 Feign 目标改写共用一套实现。
 */
@LocalCapabilityContract
public final class ModulePaths {

    private ModulePaths() {
    }

    /**
     * 拼接两段路径：折叠重复斜杠、去掉末尾斜杠，结果至少是 {@code /}。
     *
     * <p>例如 {@code ("/plt", "/file")} → {@code /plt/file}，{@code ("", "/")} → {@code /}。</p>
     */
    public static String join(String contextPath, String path) {
        String left = contextPath == null ? "" : contextPath.trim();
        String right = path == null ? "" : path.trim();
        String joined = (left + "/" + right).replaceAll("/{2,}", "/");
        if (joined.length() > 1 && joined.endsWith("/")) {
            joined = joined.substring(0, joined.length() - 1);
        }
        return joined.isEmpty() ? "/" : joined;
    }
}
