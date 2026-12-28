package io.mango.infra.module.api;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModuleCodesPathsTest {

    @Test
    void normalizesModulePrefix() {
        assertEquals("file", ModuleCodes.normalize("mango-file"));
        assertEquals("file", ModuleCodes.normalize(" file "));
        assertEquals("", ModuleCodes.normalize(null));
        assertTrue(ModuleCodes.same("mango-file", "file"));
        assertFalse(ModuleCodes.same("mango-file", "mango-system"));
    }

    @Test
    void joinsBaseAndPrefixOnce() {
        assertEquals("/plt/file", ModulePaths.join("/plt", "/file"));
        assertEquals("/file", ModulePaths.join("", "/file"));
        assertEquals("/", ModulePaths.join("/", "/"));
        assertEquals("/plt/file", ModulePaths.join("/plt/", "file/"));
        assertEquals("/", ModulePaths.join(null, null));
    }
}
