package cn.keking.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CompressFileEntryServiceTest {

    @Test
    void contentType_whenPdfEntry_returnsPdfMimeType() {
        assertThat(CompressFileEntryService.contentType("sample.pdf", "archive_/sample.pdf"))
                .isEqualTo("application/pdf");
    }

    @Test
    void resolveEntryPath_whenEntryDoesNotBelongToArchive_rejectsPath() {
        assertThatThrownBy(() -> CompressFileEntryService.resolveEntryPath("archive_", "other_/sample.pdf"))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void resolveEntryPath_whenEntryContainsTraversal_rejectsPath() {
        assertThatThrownBy(() -> CompressFileEntryService.resolveEntryPath("archive_", "archive_/../sample.pdf"))
                .isInstanceOf(SecurityException.class);
    }
}
