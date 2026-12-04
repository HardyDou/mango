package io.mango.plugin.baseline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.maven.plugin.MojoExecutionException;
import org.junit.jupiter.api.Test;

class ResourceBaselineGroupTest {

    @Test
    void picksTheGroupOwningResourceModule() throws Exception {
        Map<String, List<String>> groups = new LinkedHashMap<>();
        groups.put("default", List.of("alpha", "resource"));
        groups.put("information", List.of("mango-information"));
        assertEquals("default", ResourceBaselineGroup.resolve(true, groups));
    }

    @Test
    void fallsBackToSingleGroupWithoutResourceModule() throws Exception {
        assertEquals("default", ResourceBaselineGroup.resolve(true, Map.of("default", List.of("alpha"))));
    }

    @Test
    void rejectsResourceModuleSpreadAcrossGroups() {
        Map<String, List<String>> groups = new LinkedHashMap<>();
        groups.put("default", List.of("resource"));
        groups.put("information", List.of("resource"));
        MojoExecutionException exception = assertThrows(
                MojoExecutionException.class, () -> ResourceBaselineGroup.resolve(true, groups));
        assertTrue(exception.getMessage().contains("MANGO-BASELINE-048"));
    }

    @Test
    void rejectsMultipleGroupsWithoutResourceModule() {
        Map<String, List<String>> groups = new LinkedHashMap<>();
        groups.put("default", List.of("alpha"));
        groups.put("information", List.of("mango-information"));
        assertThrows(MojoExecutionException.class, () -> ResourceBaselineGroup.resolve(true, groups));
    }

    @Test
    void returnsNullWhenResourceBaselineDisabled() throws Exception {
        assertNull(ResourceBaselineGroup.resolve(false, Map.of("default", List.of("alpha"))));
    }
}
