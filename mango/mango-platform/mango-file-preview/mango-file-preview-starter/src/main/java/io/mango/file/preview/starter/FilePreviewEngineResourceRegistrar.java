package io.mango.file.preview.starter;

import io.mango.authorization.api.ApiResourceApi;
import io.mango.authorization.api.command.ApiResourceRegisterCommand;
import io.mango.authorization.api.command.ApiResourceRegisterRequest;
import io.mango.authorization.api.enums.ApiResourceAccessMode;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;

import java.util.List;

/**
 * 注册预览引擎渲染页所需的公开资源。
 */
@RequiredArgsConstructor
public class FilePreviewEngineResourceRegistrar implements ApplicationRunner, Ordered {

    private static final String MODULE_NAME = "mango-file-preview";
    private static final String HANDLER_CLASS = "cn.keking.web.controller.OnlinePreviewController";
    private static final String RESOURCE_HANDLER_CLASS = "cn.keking.config.WebConfig";
    private static final int RESOURCE_REGISTRATION_ORDER_OFFSET = 100;

    private final ApiResourceApi apiResourceApi;

    @Override
    public void run(ApplicationArguments args) {
        apiResourceApi.registerApiResources(new ApiResourceRegisterRequest(List.of(
                publicGet("/onlinePreview", "在线预览页面"),
                publicGet("/picturesPreview", "图片预览页面"),
                publicGet("/getCorsFile", "读取跨域预览文件"),
                publicGet("/directory", "压缩包目录读取接口"),
                publicGet("/compressed-file", "读取压缩包内文件"),
                publicGet("/file-preview/files/preview-entry", "文件预览临时入口"),
                publicGet("/file-preview/files/preview-progress", "文件预览转换状态"),
                publicGet("/file-preview/files/preview-content", "文件预览原始内容"),
                publicGet("/file-preview/files/preview-artifact", "文件预览已生成产物"),
                publicGet("/file-preview/files/preview-source", "文件预览源文件下载"),
                publicGet("/file-preview/sources", "读取文件预览源文件"),
                publicGet("/file-preview/generated", "读取转换后的预览文件"),
                publicGet(FilePreviewPermitPathBeanPostProcessor.PUBLIC_FILE_PATH_PREFIX + "/**",
                        "读取预览引擎落盘文件", RESOURCE_HANDLER_CLASS),
                publicGet("/pdfjs/**", "PDF 预览静态资源"),
                publicGet("/js/**", "预览脚本资源"),
                publicGet("/css/**", "预览样式资源"),
                publicGet("/images/**", "预览图片资源"),
                publicGet("/bootstrap/**", "预览 Bootstrap 资源"),
                publicGet("/highlight/**", "预览代码高亮资源"),
                publicGet("/xlsx/**", "Excel 预览静态资源"),
                publicGet("/static/**", "预览扩展静态资源"),
                publicGet("/favicon.ico", "预览站点图标")
        )));
    }

    @Override
    public int getOrder() {
        // Finish direct startup registration before eventual resource workers can write.
        return Ordered.LOWEST_PRECEDENCE - RESOURCE_REGISTRATION_ORDER_OFFSET;
    }

    private static ApiResourceRegisterCommand publicGet(String pathPattern, String description) {
        return publicGet(pathPattern, description, HANDLER_CLASS);
    }

    private static ApiResourceRegisterCommand publicGet(String pathPattern, String description, String handlerClass) {
        ApiResourceRegisterCommand command = new ApiResourceRegisterCommand();
        command.setModuleName(MODULE_NAME);
        command.setHttpMethod("GET");
        command.setPathPattern(pathPattern);
        command.setResourceCode("GET:" + pathPattern);
        command.setAccessMode(ApiResourceAccessMode.PUBLIC);
        command.setHandlerClass(handlerClass);
        command.setHandlerMethod("mango.file-preview.engine");
        command.setDescription(description);
        return command;
    }
}
