package io.mango.app.microservice.platform;

import io.mango.infra.module.starter.ModuleMetadataLoader;
import org.junit.jupiter.api.Test;
import org.springframework.util.ClassUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 平台应用不得重复声明已由独立能力应用拥有的文件/文件预览模块。
 */
class MangoPlatformAppModuleMetadataTest {

    @Test
    void doesNotDeclareFileOrFilePreviewModules() {
        var moduleNames = new ModuleMetadataLoader().load().stream()
                .map(ModuleMetadataLoader.ModuleMetadata::moduleName)
                .toList();

        assertThat(moduleNames).doesNotContain("mango-file", "mango-file-preview");
    }

    @Test
    void usesFileRemoteClientWithoutServerStarters() {
        ClassLoader classLoader = getClass().getClassLoader();

        assertThat(ClassUtils.isPresent(
                "io.mango.file.starter.remote.FileRemoteAutoConfiguration", classLoader)).isTrue();
        assertThat(ClassUtils.isPresent(
                "io.mango.file.starter.FileAutoConfiguration", classLoader)).isFalse();
        assertThat(ClassUtils.isPresent(
                "io.mango.file.preview.starter.FilePreviewAutoConfiguration", classLoader)).isFalse();
    }
}
