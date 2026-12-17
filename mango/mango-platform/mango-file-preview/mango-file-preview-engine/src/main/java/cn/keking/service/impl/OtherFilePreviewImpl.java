package cn.keking.service.impl;

import cn.keking.model.FileAttribute;
import cn.keking.service.FilePreview;
import cn.keking.spi.FileDownloaders;
import cn.keking.utils.KkFileUtils;
import cn.keking.web.filter.BaseUrlFilter;
import org.springframework.stereotype.Service;
import org.springframework.ui.Model;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Created by kl on 2018/1/17.
 * Content :其他文件
 */
@Service
public class OtherFilePreviewImpl implements FilePreview {


    /**
     * 类型不支持时的默认文案：明确告知「可下载查看」，不与取文件失败、转换未启用混用同一句话。
     */
    public static final String TYPE_NOT_SUPPORTED_MSG = "该类型暂不支持在线预览，可下载查看";

    @Override
    public String filePreviewHandle(String url, Model model, FileAttribute fileAttribute) {
        return this.notSupportedFile(model, fileAttribute, TYPE_NOT_SUPPORTED_MSG);
    }

    /**
     * 通用的预览失败，导向到不支持的文件响应页面
     *
     * @return 页面
     */
    public String notSupportedFile(Model model, FileAttribute fileAttribute, String errMsg) {
        String downloadUrl = downloadUrl(fileAttribute);
        if (downloadUrl != null) {
            model.addAttribute("downloadUrl", KkFileUtils.htmlEscape(downloadUrl));
        }
        return this.notSupportedFile(model, fileAttribute.getSuffix(), errMsg);
    }

    private String downloadUrl(FileAttribute fileAttribute) {
        if (fileAttribute == null) {
            return null;
        }
        String baseUrl = BaseUrlFilter.getBaseUrl();
        if (baseUrl == null) {
            baseUrl = "";
        }
        if (fileAttribute.isCompressFile()) {
            String fileName = encode(fileAttribute.getName());
            return baseUrl + "compressed-file?kkCompressfileKey=" + encode(fileAttribute.getCompressFileKey())
                    + "&kkCompressfilepath=" + fileName + "&fullfilename=" + fileName + "&download=true";
        }
        String path = FileDownloaders.downloadUrl(fileAttribute);
        return path == null ? null : baseUrl + path;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /**
     * 通用的预览失败，导向到不支持的文件响应页面
     *
     * @return 页面
     */
    public String notSupportedFile(Model model, String errMsg) {
        return this.notSupportedFile(model, "未知", errMsg);
    }

    /**
     * 通用的预览失败，导向到不支持的文件响应页面
     *
     * @return 页面
     */
    public String notSupportedFile(Model model, String fileType, String errMsg) {
        model.addAttribute("fileType",  KkFileUtils.htmlEscape(fileType));
        model.addAttribute("msg", KkFileUtils.htmlEscape(errMsg));
        return NOT_SUPPORTED_FILE_PAGE;
    }


}
