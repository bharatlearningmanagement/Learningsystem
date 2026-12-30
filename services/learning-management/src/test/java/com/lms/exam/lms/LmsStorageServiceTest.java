package com.lms.exam.lms;

import com.lms.exam.lms.exception.LmsApiException;
import com.lms.exam.lms.storage.LmsStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class LmsStorageServiceTest {

    @TempDir
    Path tempDir;

    private LmsStorageService storage() {
        return new LmsStorageService("http://localhost:9000", "emums-lms-content",
                5 * 1024 * 1024, "pdf,jpg,jpeg,png,docx,pptx", tempDir.toString());
    }

    @Test
    void buildsTenantIsolatedObjectKeyAndRoundTripsValidPdf() {
        LmsStorageService svc = storage();
        UUID uni = UUID.randomUUID();
        UUID slm = UUID.randomUUID();
        byte[] pdf = "%PDF-1.7 sample study material".getBytes();
        String key = svc.buildTenantObjectKey(uni, "slm", slm, "unit 1.pdf", pdf.length);
        assertTrue(key.startsWith("tenants/" + uni + "/lms/slm/" + slm + "/"));
        svc.storeBytes(key, pdf);
        assertArrayEquals(pdf, svc.readBytes(key));
        svc.deleteQuietly(key);
        assertThrows(LmsApiException.class, () -> svc.readBytes(key));
    }

    @Test
    void rejectsSpoofedMagicBytesAndUnsupportedExtensions() {
        LmsStorageService svc = storage();
        UUID uni = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        assertThrows(LmsApiException.class, () -> svc.buildTenantObjectKey(uni, "content", id, "script.exe", 100));
        assertThrows(LmsApiException.class, () -> svc.buildTenantObjectKey(uni, "content", id, "huge.pdf", 99 * 1024 * 1024));
        String key = svc.buildTenantObjectKey(uni, "slm", id, "fake.pdf", 16);
        assertThrows(LmsApiException.class, () -> svc.storeBytes(key, "NOT_A_REAL_PDF!!".getBytes()));
    }

    @Test
    void rejectsPathTraversalAndNonHttpsUrls() {
        LmsStorageService svc = storage();
        assertThrows(LmsApiException.class, () -> svc.readBytes("../etc/passwd"));
        assertThrows(LmsApiException.class, () -> svc.validateHttpsUrl("http://insecure.example.com/vid"));
        assertDoesNotThrow(() -> svc.validateHttpsUrl("https://cdn.example.com/lecture.mp4"));
    }
}
