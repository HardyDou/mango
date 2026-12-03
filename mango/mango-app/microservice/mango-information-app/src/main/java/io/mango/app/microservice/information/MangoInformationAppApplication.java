package io.mango.app.microservice.information;

import io.mango.infra.bootstrap.starter.MangoApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Mango 信息采集独立部署入口。
 */
@SpringBootApplication
public class MangoInformationAppApplication {

    public static void main(String[] args) {
        MangoApplication.run(MangoInformationAppApplication.class, args);
    }
}
