package io.mango.file.preview.starter;

import io.mango.file.preview.core.service.model.FilePreviewMode;
import io.mango.infra.fileproc.convert.ConvertApi;
import io.mango.infra.fileproc.convert.enums.ConvertFormat;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class FilePreviewOfficeConversionSelfCheckTest {

    @Test
    void 引擎插件启用时_不再探测平台转换能力() {
        ConvertApi convertApi = mock(ConvertApi.class);
        MockEnvironment environment = new MockEnvironment().withProperty("office.plugin.enabled", "true");

        List<String> unconvertible = selfCheck(environment, convertApi).check();

        assertThat(unconvertible).isEmpty();
        verifyNoInteractions(convertApi);
    }

    @Test
    void 未配置插件开关时_按引擎默认视为启用() {
        ConvertApi convertApi = mock(ConvertApi.class);

        List<String> unconvertible = selfCheck(new MockEnvironment(), convertApi).check();

        assertThat(unconvertible).isEmpty();
        verifyNoInteractions(convertApi);
    }

    @Test
    void 插件关闭且没有转换能力时_列出全部PDF转换扩展名() {
        MockEnvironment environment = new MockEnvironment().withProperty("office.plugin.enabled", "false");

        List<String> unconvertible = selfCheck(environment, null).check();

        assertThat(unconvertible).isSorted()
                .containsExactlyInAnyOrderElementsOf(FilePreviewMode.pdfConversionExtensions());
    }

    @Test
    void 插件关闭时_只列出平台转换器不支持的扩展名() {
        MockEnvironment environment = new MockEnvironment().withProperty("office.plugin.enabled", "false");
        ConvertApi convertApi = mock(ConvertApi.class);
        when(convertApi.canConvert(ConvertFormat.DOCX, ConvertFormat.PDF)).thenReturn(true);

        List<String> unconvertible = selfCheck(environment, convertApi).check();

        assertThat(unconvertible).isSorted().containsExactly("doc", "odp", "ods", "odt", "ppt", "pptx");
        assertThat(unconvertible).doesNotContain("docx");
    }

    @Test
    void 插件关闭但平台转换覆盖全部Office类型时_不报不可预览() {
        MockEnvironment environment = new MockEnvironment().withProperty("office.plugin.enabled", "false");
        ConvertApi convertApi = mock(ConvertApi.class);
        when(convertApi.canConvert(any(ConvertFormat.class), eq(ConvertFormat.PDF))).thenReturn(true);

        List<String> unconvertible = selfCheck(environment, convertApi).check();

        assertThat(unconvertible).isEmpty();
    }

    private FilePreviewOfficeConversionSelfCheck selfCheck(MockEnvironment environment, ConvertApi convertApi) {
        DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
        if (convertApi != null) {
            beanFactory.registerSingleton("convertApi", convertApi);
        }
        ObjectProvider<ConvertApi> convertApiProvider = beanFactory.getBeanProvider(ConvertApi.class);
        return new FilePreviewOfficeConversionSelfCheck(environment, convertApiProvider);
    }
}
