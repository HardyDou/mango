package io.mango.infra.bootstrap.starter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BootstrapEnabledPropertyTest {

    @Test
    void enabledByDefaultAndCanBeDisabled() {
        BootstrapProperties properties = new BootstrapProperties();
        assertTrue(properties.isEnabled(), "无配置时启用引导");
        properties.setEnabled(false);
        assertFalse(properties.isEnabled());
    }
}
