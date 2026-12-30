package io.mango.plugin.architecture;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.apache.maven.plugin.MojoExecutionException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Loads exact, approved exceptions for composite primary keys outside partitioned tables. */
public final class PrimaryKeyExceptionManifestLoader {

    private static final String CONTRACT_ID = "primary-key-exceptions";
    private static final int SCHEMA_REVISION = 1;
    private static final int CONTRACT_VERSION = 1;
    private static final int MIN_REASON_LENGTH = 10;

    private PrimaryKeyExceptionManifestLoader() {}

    public static Map<String, ExceptionEntry> load(Path mavenRoot, Path configuredManifest)
            throws MojoExecutionException {
        Path manifest = resolve(mavenRoot, configuredManifest);
        if (manifest == null) {
            return Map.of();
        }
        try {
            Manifest parsed = new ObjectMapper().readValue(manifest.toFile(), Manifest.class);
            if (!CONTRACT_ID.equals(parsed.contractId())
                    || parsed.schemaRevision() != SCHEMA_REVISION
                    || parsed.version() != CONTRACT_VERSION
                    || parsed.exceptions() == null) {
                throw invalid(
                        "requires contractId=primary-key-exceptions, schemaRevision=1, version=1"
                                + " and exceptions[]: "
                                + manifest);
            }
            Map<String, ExceptionEntry> tables = new LinkedHashMap<>();
            for (ExceptionEntry entry : parsed.exceptions()) {
                validate(entry, manifest);
                ExceptionEntry normalized = normalize(entry);
                if (tables.putIfAbsent(normalized.table(), normalized) != null) {
                    throw invalid("duplicate table: " + normalized.table());
                }
            }
            return Map.copyOf(tables);
        } catch (MojoExecutionException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new MojoExecutionException(
                    "MANGO-ARCH-ENGINE-014 invalid primary key exception manifest: " + manifest,
                    exception);
        }
    }

    private static Path resolve(Path mavenRoot, Path configuredManifest)
            throws MojoExecutionException {
        if (configuredManifest != null) {
            Path configured = configuredManifest.toAbsolutePath().normalize();
            if (!Files.isRegularFile(configured)) {
                throw invalid("configured manifest does not exist: " + configured);
            }
            return configured;
        }
        for (Path candidate :
                List.of(
                        mavenRoot.resolve("business-pmo/primary-key-exceptions.json"),
                        mavenRoot.resolve("../business-pmo/primary-key-exceptions.json"),
                        mavenRoot.resolve(
                                "../mango-pmo/contracts/primary-key-exceptions.json"))) {
            Path normalized = candidate.toAbsolutePath().normalize();
            if (Files.isRegularFile(normalized)) {
                return normalized;
            }
        }
        return null;
    }

    private static void validate(ExceptionEntry entry, Path manifest)
            throws MojoExecutionException {
        if (entry == null) {
            throw invalid("entry is required: " + manifest);
        }
        String[] requiredFields = {
            entry.table(),
            entry.owner(),
            entry.reason(),
            entry.approvalRef(),
            entry.approvedBy(),
            entry.expiresOn()
        };
        for (String requiredField : requiredFields) {
            if (isBlank(requiredField)) {
                throw invalid(
                        "entry requires table, primaryKey, owner, reason, approvalRef, approvedBy"
                                + " and expiresOn: "
                                + manifest);
            }
        }
        if (entry.primaryKey() == null || entry.primaryKey().isEmpty()) {
            throw invalid("primaryKey is required: " + manifest);
        }
        String first = normalizeName(entry.primaryKey().get(0));
        if (!"id".equals(first)) {
            throw invalid("primaryKey must start with id: " + entry.table());
        }
        Set<String> columns = new HashSet<>();
        for (String column : entry.primaryKey()) {
            String normalized = normalizeName(column);
            if (normalized.isEmpty() || !columns.add(normalized)) {
                throw invalid("primaryKey contains invalid or duplicate column: " + entry.table());
            }
        }
        if (entry.reason().trim().length() < MIN_REASON_LENGTH) {
            throw invalid("reason is too short: " + entry.table());
        }
        LocalDate expiry;
        try {
            expiry = LocalDate.parse(entry.expiresOn());
        } catch (RuntimeException invalidDate) {
            throw invalid("invalid expiresOn for " + entry.table(), invalidDate);
        }
        if (expiry.isBefore(LocalDate.now())) {
            throw invalid("expired exception: " + entry.table());
        }
    }

    private static ExceptionEntry normalize(ExceptionEntry entry) {
        return new ExceptionEntry(
                normalizeName(entry.table()),
                entry.primaryKey().stream()
                        .map(PrimaryKeyExceptionManifestLoader::normalizeName)
                        .toList(),
                entry.owner(),
                entry.reason(),
                entry.approvalRef(),
                entry.approvedBy(),
                entry.expiresOn());
    }

    private static String normalizeName(String value) {
        return value == null ? "" : value.replace("`", "").trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static MojoExecutionException invalid(String message) {
        return new MojoExecutionException("MANGO-ARCH-ENGINE-014 primary key exception " + message);
    }

    private static MojoExecutionException invalid(String message, Throwable cause) {
        return new MojoExecutionException(
                "MANGO-ARCH-ENGINE-014 primary key exception " + message, cause);
    }

    public record ExceptionEntry(
            String table,
            List<String> primaryKey,
            String owner,
            String reason,
            String approvalRef,
            String approvedBy,
            String expiresOn) {}

    private record Manifest(
            String contractId, int schemaRevision, int version, List<ExceptionEntry> exceptions) {}
}
