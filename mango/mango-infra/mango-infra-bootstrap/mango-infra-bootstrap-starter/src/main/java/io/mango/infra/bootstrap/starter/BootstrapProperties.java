package io.mango.infra.bootstrap.starter;

import io.mango.infra.bootstrap.api.BootstrapAction;
import io.mango.infra.bootstrap.api.BootstrapMode;
import io.mango.infra.bootstrap.api.BootstrapPhase;
import io.mango.infra.bootstrap.api.BootstrapStrategy;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "mango.bootstrap")
public class BootstrapProperties {

    private static final int DEFAULT_LOCK_TIMEOUT_SECONDS = 30;
    private static final Duration DEFAULT_RUNTIME_LEASE_TTL = Duration.ofSeconds(30);
    private static final Duration DEFAULT_RUNTIME_HEARTBEAT_INTERVAL = Duration.ofSeconds(10);

    /**
     * 是否启用引导流程。无持久化需求的服务（如文件预览引擎）关掉它，
     * 避免 classpath 上碰巧存在的 H2 被当成正式库跑一遍引导。
     */
    private boolean enabled = true;

    private BootstrapMode mode;
    private BootstrapAction action = BootstrapAction.APPLY;
    private BootstrapStrategy strategy = BootstrapStrategy.ROLLING;
    private BootstrapPhase phase = BootstrapPhase.EXPAND;
    private String environmentKey = "default";
    private String receiptDirectory = ".mango/bootstrap";
    private int lockTimeoutSeconds = DEFAULT_LOCK_TIMEOUT_SECONDS;
    private String instanceId;
    private Duration runtimeLeaseTtl = DEFAULT_RUNTIME_LEASE_TTL;

    private boolean runtimeLeaseEnabled = true;
    private Duration runtimeHeartbeatInterval = DEFAULT_RUNTIME_HEARTBEAT_INTERVAL;
    private boolean resourceBaselineBuildEnabled;
    private boolean localStartup;
    private Control control = new Control();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public BootstrapMode getMode() {
        return mode;
    }

    public void setMode(BootstrapMode mode) {
        this.mode = mode;
    }

    public BootstrapAction getAction() {
        return action;
    }

    public void setAction(BootstrapAction action) {
        this.action = action;
    }

    public BootstrapStrategy getStrategy() {
        return strategy;
    }

    public void setStrategy(BootstrapStrategy strategy) {
        this.strategy = strategy;
    }

    public BootstrapPhase getPhase() {
        return phase;
    }

    public void setPhase(BootstrapPhase phase) {
        this.phase = phase;
    }

    public String getEnvironmentKey() {
        return environmentKey;
    }

    public void setEnvironmentKey(String environmentKey) {
        this.environmentKey = environmentKey;
    }

    public String getReceiptDirectory() {
        return receiptDirectory;
    }

    public void setReceiptDirectory(String receiptDirectory) {
        this.receiptDirectory = receiptDirectory;
    }

    public int getLockTimeoutSeconds() {
        return lockTimeoutSeconds;
    }

    public void setLockTimeoutSeconds(int lockTimeoutSeconds) {
        this.lockTimeoutSeconds = lockTimeoutSeconds;
    }

    public String getInstanceId() {
        return instanceId;
    }

    public void setInstanceId(String instanceId) {
        this.instanceId = instanceId;
    }

    /**
     * 是否为「权威运行时」：只有执行过 bootstrap 的应用持有稳定收执，其他参与方（网关、独立服务）
     * 的清单指纹必然不同，需要关闭租约与指纹校验，否则启动即 BOOTSTRAP_FINGERPRINT_MISMATCH。
     */
    public boolean isRuntimeLeaseEnabled() {
        return runtimeLeaseEnabled;
    }

    public void setRuntimeLeaseEnabled(boolean runtimeLeaseEnabled) {
        this.runtimeLeaseEnabled = runtimeLeaseEnabled;
    }

    public Duration getRuntimeLeaseTtl() {
        return runtimeLeaseTtl;
    }

    public void setRuntimeLeaseTtl(Duration runtimeLeaseTtl) {
        this.runtimeLeaseTtl = runtimeLeaseTtl;
    }

    public Duration getRuntimeHeartbeatInterval() {
        return runtimeHeartbeatInterval;
    }

    public void setRuntimeHeartbeatInterval(Duration runtimeHeartbeatInterval) {
        this.runtimeHeartbeatInterval = runtimeHeartbeatInterval;
    }

    public boolean isResourceBaselineBuildEnabled() {
        return resourceBaselineBuildEnabled;
    }

    public void setResourceBaselineBuildEnabled(boolean resourceBaselineBuildEnabled) {
        this.resourceBaselineBuildEnabled = resourceBaselineBuildEnabled;
    }

    public boolean isLocalStartup() {
        return localStartup;
    }

    public void setLocalStartup(boolean localStartup) {
        this.localStartup = localStartup;
    }

    public Control getControl() {
        return control;
    }

    public void setControl(Control control) {
        this.control = control;
    }

    /**
     * 收执库：
     * <p>
     * {@code mango_bootstrap_control} 默认写在应用自己的库。每个应用独立库时，平台侧的权威校验读的是平台库，
     * 应用写在自己库里的控制行平台看不到，登记资源声明会以 {@code BOOTSTRAP_RECEIPT_MISSING} 失败；
     * 配置本段后控制行统一写入这里指定的库（通常是平台库）。
     */
    public static class Control {

        private String url;
        private String username;
        private String password;
        private String driverClassName = "com.mysql.cj.jdbc.Driver";

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public String getDriverClassName() {
            return driverClassName;
        }

        public void setDriverClassName(String driverClassName) {
            this.driverClassName = driverClassName;
        }
    }
}
