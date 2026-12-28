package io.mango.app.microservice.file;

import io.mango.infra.bootstrap.starter.MangoApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Mango 文件服务独立部署入口（上传/下载/存储；预览由 mango-file-preview-app 提供）。
 */
@SpringBootApplication
public class MangoFileAppApplication {

    public static void main(String[] args) {
        MangoApplication.run(MangoFileAppApplication.class, args);
    }
}
