package com.lms.exam.service.proctoring.evidence;

import com.lms.exam.application.ApiException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FilesystemEvidenceStorageServiceTest {
    @TempDir
    Path tempDir;

    @Test
    void refusesToStartWithoutAConfiguredStoragePath() {
        assertThatThrownBy(() -> new FilesystemEvidenceStorageService(null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new FilesystemEvidenceStorageService("  ")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void writesReadsAndDeletesContentByKey() {
        var storage = new FilesystemEvidenceStorageService(tempDir.toString());
        byte[] content = "evidence content".getBytes(StandardCharsets.UTF_8);
        storage.write("admit_card/2025/01/sample.pdf", content);

        try (var input = storage.open("admit_card/2025/01/sample.pdf")) {
            assertThat(input.readAllBytes()).isEqualTo(content);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }

        storage.delete("admit_card/2025/01/sample.pdf");
        assertThatThrownBy(() -> storage.open("admit_card/2025/01/sample.pdf")).isInstanceOf(UncheckedIOException.class);
    }

    @Test
    void refusesToOverwriteAnExistingKey() {
        var storage = new FilesystemEvidenceStorageService(tempDir.toString());
        storage.write("dup.pdf", new byte[] {1});
        assertThatThrownBy(() -> storage.write("dup.pdf", new byte[] {2})).isInstanceOf(RuntimeException.class);
    }

    @Test
    void rejectsStorageKeysThatEscapeTheStorageRoot() {
        var storage = new FilesystemEvidenceStorageService(tempDir.toString());
        assertThatThrownBy(() -> storage.write("../escape.pdf", new byte[] {1}))
                .isInstanceOf(ApiException.class);
    }
}
