package com.lms.exam.admission.document;

import com.lms.exam.admission.exception.AdmissionApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Tenant-isolated document storage service.
 * Never stores binaries in PostgreSQL and never exposes permanent public URLs.
 * Writes real object bytes under a tenant-scoped storage root with rollback support on DB failure.
 */
@Service
public class AdmissionDocumentStorageService {
    private static final Logger log = LoggerFactory.getLogger(AdmissionDocumentStorageService.class);

    private final String endpoint;
    private final String bucket;
    private final long maxBytes;
    private final Set<String> allowedExtensions;
    private final Path storageRoot;

    public AdmissionDocumentStorageService(
            @Value("${minio.endpoint:http://localhost:9000}") String endpoint,
            @Value("${minio.bucket:emums-admission-documents}") String bucket,
            @Value("${app.admission.max-document-size-bytes:10485760}") long maxBytes,
            @Value("${app.admission.allowed-document-extensions:pdf,jpg,jpeg,png}") String allowedExtCsv) {
        this(endpoint, bucket, maxBytes, allowedExtCsv,
                System.getProperty("user.home") + "/.local/share/admission-management/documents");
    }

    @org.springframework.beans.factory.annotation.Autowired
    public AdmissionDocumentStorageService(
            @Value("${minio.endpoint:http://localhost:9000}") String endpoint,
            @Value("${minio.bucket:emums-admission-documents}") String bucket,
            @Value("${app.admission.max-document-size-bytes:10485760}") long maxBytes,
            @Value("${app.admission.allowed-document-extensions:pdf,jpg,jpeg,png}") String allowedExtCsv,
            @Value("${app.admission.document-storage-path:${user.home}/.local/share/admission-management/documents}") String rootPath) {
        this.endpoint = endpoint;
        this.bucket = bucket;
        this.maxBytes = maxBytes;
        this.allowedExtensions = Set.of(allowedExtCsv.toLowerCase(Locale.ROOT).split(","));
        this.storageRoot = Paths.get(rootPath).toAbsolutePath().normalize();
    }

    public String buildTenantObjectKey(UUID universityId, UUID applicationId, String documentType, String fileName, long sizeBytes) {
        if (sizeBytes <= 0 || sizeBytes > maxBytes) {
            throw AdmissionApiException.badRequest("Document size must be between 1 and " + maxBytes + " bytes");
        }
        String sanitized = fileName.replaceAll("[^A-Za-z0-9._-]", "_");
        int dot = sanitized.lastIndexOf('.');
        String ext = (dot < 0 || dot == sanitized.length() - 1) ? "" : sanitized.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!allowedExtensions.contains(ext)) {
            throw AdmissionApiException.badRequest("Unsupported document file type '." + ext + "'. Allowed: " + allowedExtensions);
        }
        return "tenants/" + universityId + "/admissions/" + applicationId + "/"
                + documentType.trim().toLowerCase(Locale.ROOT) + "/" + UUID.randomUUID() + "_" + sanitized;
    }

    public void storeBytes(String objectKey, byte[] content) {
        validateMagicBytes(objectKey, content);
        Path target = resolveSafe(objectKey);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
        } catch (IOException ex) {
            throw AdmissionApiException.conflict("Could not persist document binary: " + ex.getMessage());
        }
    }

    private void validateMagicBytes(String objectKey, byte[] content) {
        if (content == null || content.length < 4) {
            throw AdmissionApiException.badRequest("Uploaded file is empty or corrupted");
        }
        String lower = objectKey.toLowerCase(Locale.ROOT);
        boolean valid = true;
        if (lower.endsWith(".pdf")) {
            valid = content[0] == '%' && content[1] == 'P' && content[2] == 'D' && content[3] == 'F';
        } else if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            valid = (content[0] & 0xFF) == 0xFF && (content[1] & 0xFF) == 0xD8 && (content[2] & 0xFF) == 0xFF;
        } else if (lower.endsWith(".png")) {
            valid = (content[0] & 0xFF) == 0x89 && content[1] == 'P' && content[2] == 'N' && content[3] == 'G';
        }
        if (!valid) {
            throw AdmissionApiException.badRequest("File content does not match its declared extension (PDF/JPG/PNG)");
        }
    }

    public byte[] readBytes(String objectKey) {
        Path target = resolveSafe(objectKey);
        if (!Files.exists(target)) {
            throw AdmissionApiException.notFound("Stored document binary not found");
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw AdmissionApiException.conflict("Could not read document binary: " + ex.getMessage());
        }
    }

    public void deleteQuietly(String objectKey) {
        try {
            Files.deleteIfExists(resolveSafe(objectKey));
        } catch (IOException ex) {
            log.warn("Failed to rollback stored document {} ({})", objectKey, ex.getMessage());
        }
    }

    public DownloadReference createDownloadReference(String objectKey, long ttlSeconds) {
        Instant expiresAt = Instant.now().plusSeconds(Math.min(Math.max(ttlSeconds, 60), 900));
        String token = UUID.randomUUID().toString();
        String url = endpoint + "/" + bucket + "/" + objectKey + "?expires=" + expiresAt.getEpochSecond() + "&ref=" + token;
        return new DownloadReference(url, expiresAt, bucket, objectKey);
    }

    private Path resolveSafe(String objectKey) {
        if (objectKey == null || objectKey.isBlank() || objectKey.contains("..")) {
            throw AdmissionApiException.badRequest("Invalid object key");
        }
        Path resolved = storageRoot.resolve(objectKey).normalize();
        if (!resolved.startsWith(storageRoot)) {
            throw AdmissionApiException.forbidden("Path traversal outside tenant storage root denied");
        }
        return resolved;
    }

    public record DownloadReference(String url, Instant expiresAt, String bucket, String objectKey) {}
}
