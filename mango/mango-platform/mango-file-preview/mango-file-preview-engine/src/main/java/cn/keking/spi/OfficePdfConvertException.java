package cn.keking.spi;

import java.io.IOException;

/**
 * 引擎 Office 预览经平台转换能力生成 PDF 失败。
 *
 * <p>继承 {@link IOException} 以便与引擎转换链路衔接；预览实现需在通用 IO 写入失败前单独识别，
 * 保留 {@link #getMessage()} 作为用户可读失败原因。</p>
 */
public class OfficePdfConvertException extends IOException {

    public OfficePdfConvertException(String message, Throwable cause) {
        super(message, cause);
    }
}
