package io.mango.plugin.architecture;

import org.apache.maven.plugin.MojoExecutionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrimaryKeyExceptionManifestLoaderTest {

    @TempDir Path tempDir;

    @Test
    void load_withValidManifest_returnsNormalizedException() throws Exception {
        Path manifest = writeManifest(
                "2099-12-31",
                """
                {
                  "table": "`DEMO_USER`",
                  "primaryKey": ["`ID`", "`COLLECTED_AT`"],
                  "owner": "demo-team",
                  "reason": "历史采集记录按采集时间归档",
                  "approvalRef": "ADR-100",
                  "approvedBy": "chief-architect",
                  "expiresOn": "2099-12-31"
                }
                """);

        Map<String, PrimaryKeyExceptionManifestLoader.ExceptionEntry> entries =
                PrimaryKeyExceptionManifestLoader.load(tempDir, manifest);

        assertEquals(1, entries.size());
        assertTrue(entries.containsKey("demo_user"));
        assertEquals(
                java.util.List.of("id", "collected_at"),
                entries.get("demo_user").primaryKey());
    }

    @Test
    void load_withoutConfiguredOrDefaultManifest_returnsEmpty() throws Exception {
        assertTrue(PrimaryKeyExceptionManifestLoader.load(tempDir, null).isEmpty());
    }

    @Test
    void load_withExpiredOrNonIdFirstManifest_rejectsEntry() throws Exception {
        String expiredDate = LocalDate.now().minusDays(1).toString();
        Path expired = writeManifest(expiredDate, entry(expiredDate));
        MojoExecutionException expiredException =
                assertThrows(
                        MojoExecutionException.class,
                        () -> PrimaryKeyExceptionManifestLoader.load(tempDir, expired));
        assertTrue(expiredException.getMessage().contains("MANGO-ARCH-ENGINE-014"));
        assertTrue(expiredException.getMessage().contains("expired exception"));

        Path nonIdFirst =
                writeManifest(
                        "2099-12-31",
                        entry("2099-12-31")
                                .replace(
                                        "[\"id\", \"collected_at\"]",
                                        "[\"collected_at\", \"id\"]"));
        MojoExecutionException nonIdFirstException =
                assertThrows(
                        MojoExecutionException.class,
                        () -> PrimaryKeyExceptionManifestLoader.load(tempDir, nonIdFirst));
        assertTrue(nonIdFirstException.getMessage().contains("primaryKey must start with id"));
    }

    @Test
    void load_withDuplicateTable_rejectsManifest() throws Exception {
        Path manifest =
                writeManifest(
                        "2099-12-31",
                        entry("2099-12-31") + "," + entry("2099-12-31"));

        MojoExecutionException duplicateException =
                assertThrows(
                        MojoExecutionException.class,
                        () -> PrimaryKeyExceptionManifestLoader.load(tempDir, manifest));
        assertTrue(duplicateException.getMessage().contains("duplicate table"));
    }

    private String entry(String expiresOn) {
        return """
                {
                  "table": "demo_user",
                  "primaryKey": ["id", "collected_at"],
                  "owner": "demo-team",
                  "reason": "历史采集记录按采集时间归档",
                  "approvalRef": "ADR-100",
                  "approvedBy": "chief-architect",
                  "expiresOn": "%s"
                }
                """
                .formatted(expiresOn);
    }

    private Path writeManifest(String label, String exceptionEntry) throws Exception {
        Path manifest = tempDir.resolve(label + "-manifest.json");
        String content =
                """
                {
                  "contractId": "primary-key-exceptions",
                  "schemaRevision": 1,
                  "version": 1,
                  "exceptions": [%s]
                }
                """
                .formatted(exceptionEntry);
        Files.writeString(manifest, content);
        return manifest;
    }
}
