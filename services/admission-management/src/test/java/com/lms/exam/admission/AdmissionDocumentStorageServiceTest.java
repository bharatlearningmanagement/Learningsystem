package com.lms.exam.admission;

import com.lms.exam.admission.document.AdmissionDocumentStorageService;
import com.lms.exam.admission.exception.AdmissionApiException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AdmissionDocumentStorageServiceTest {

    private final AdmissionDocumentStorageService storage = new AdmissionDocumentStorageService(
            "http://localhost:9000", "emums-admission-documents", 10_485_760L, "pdf,jpg,jpeg,png");

    @Test
    void buildsTenantIsolatedObjectKeyAndSanitizesFilename() {
        UUID uni = UUID.randomUUID();
        UUID app = UUID.randomUUID();
        String key = storage.buildTenantObjectKey(uni, app, "MARKSHEET", "12th marksheet (final).pdf", 2048);
        assertTrue(key.startsWith("tenants/" + uni + "/admissions/" + app + "/marksheet/"));
        assertTrue(key.endsWith(".pdf"));
        assertFalse(key.contains(" "));
    }

    @Test
    void rejectsUnsupportedExtensionAndOversizedFiles() {
        UUID uni = UUID.randomUUID();
        UUID app = UUID.randomUUID();
        assertThrows(AdmissionApiException.class, () ->
                storage.buildTenantObjectKey(uni, app, "PHOTO", "malware.exe", 2048));
        assertThrows(AdmissionApiException.class, () ->
                storage.buildTenantObjectKey(uni, app, "MARKSHEET", "huge.pdf", 20_000_000L));
    }

    @Test
    void downloadReferenceIsShortLived() {
        var ref = storage.createDownloadReference("tenants/u/admissions/a/doc.pdf", 300);
        assertTrue(ref.url().contains("expires="));
        assertTrue(ref.url().contains("ref="));
        assertTrue(ref.expiresAt().isAfter(Instant.now()));
        assertTrue(ref.expiresAt().isBefore(Instant.now().plusSeconds(310)));
    }

    @Test
    void storeReadRollbackAndPathTraversalGuard() throws Exception {
        java.nio.file.Path tempDir = java.nio.file.Files.createTempDirectory("adm-doc-test");
        AdmissionDocumentStorageService local = new AdmissionDocumentStorageService(
                "http://localhost:9000", "emums-admission-documents", 10_485_760L, "pdf,jpg,jpeg,png", tempDir.toString());
        UUID uni = UUID.randomUUID();
        UUID app = UUID.randomUUID();
        String key = local.buildTenantObjectKey(uni, app, "MARKSHEET", "sheet.pdf", 5);
        byte[] payload = "%PDF-1.4\n%test".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        local.storeBytes(key, payload);
        assertArrayEquals(payload, local.readBytes(key));
        local.deleteQuietly(key);
        assertThrows(AdmissionApiException.class, () -> local.readBytes(key));
        assertThrows(AdmissionApiException.class, () -> local.readBytes("../etc/passwd"));
        assertThrows(AdmissionApiException.class, () ->
                local.storeBytes(key, "FAKE".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
}
