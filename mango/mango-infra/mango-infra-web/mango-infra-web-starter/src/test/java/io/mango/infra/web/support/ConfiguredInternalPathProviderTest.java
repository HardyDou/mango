package io.mango.infra.web.support;

import io.mango.infra.web.starter.MangoWebProperties;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfiguredInternalPathProviderTest {

    @Test
    void shouldExposeConfiguredAdditionalPaths() {
        MangoWebProperties properties = new MangoWebProperties();
        properties.getInner().setAdditionalPaths(List.of("/resource/declarations/register"));

        assertEquals(List.of("/resource/declarations/register"),
                new ConfiguredInternalPathProvider(properties).getInternalPaths());
    }

    @Test
    void shouldReturnEmptyWhenNothingConfigured() {
        assertTrue(new ConfiguredInternalPathProvider(new MangoWebProperties()).getInternalPaths().isEmpty());
    }
}
