package io.mango.infra.bootstrap.starter;

import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.util.StringUtils;

import javax.sql.DataSource;
import java.util.Objects;

/**
 * 解析收执库（{@code mango.bootstrap.control.url}）。
 * <p>
 * 未配置时返回 {@code null}，收执继续写在应用自己的库；配置后控制行统一写入该库，
 * 供平台侧 {@code BOOTSTRAP_RECEIPT_MISSING} 权威校验读取。
 */
public final class BootstrapControlStore {

    private BootstrapControlStore() {
    }

    public static DataSource resolve(BootstrapProperties properties) {
        BootstrapProperties.Control control = Objects.requireNonNull(properties, "properties").getControl();
        if (control == null || !StringUtils.hasText(control.getUrl())) {
            return null;
        }
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setUrl(control.getUrl().trim());
        dataSource.setDriverClassName(control.getDriverClassName());
        if (StringUtils.hasText(control.getUsername())) {
            dataSource.setUsername(control.getUsername());
        }
        if (control.getPassword() != null) {
            dataSource.setPassword(control.getPassword());
        }
        return dataSource;
    }
}
