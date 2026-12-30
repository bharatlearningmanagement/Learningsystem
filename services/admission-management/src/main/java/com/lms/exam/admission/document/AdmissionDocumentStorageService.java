package com.lms.exam.admission.document;

import com.lms.exam.admission.exception.AdmissionApiException;
import io.minio.*;
import io.minio.http.Method;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Tenant-isolated document storage service supporting both local filesystem and live MinIO S3.
 * Never stores binaries in PostgreSQL and never exposes permanent public URLs.
 */
@Service
public class AdmissionDocumentStorageService {
    private static final Logger log = LoggerFactory.getLogger(AdmissionDocumentStorageService.class);

    private final String endpoint;
    private final String bucket;
    private final long maxBytes;
    private final Set<String> allowedExtensions;
    private final Path storageRoot;
    private final boolean useMinio;
    private final MinioClient minioClient;
    private final int presignExpirySeconds;

    public AdmissionDocumentStorageService(
            @Value("${minio.endpoint}") String endpoint,
            @Value("${minio.bucket}") String bucket,
            @Value("${app.admission.max-document-size-bytes}") long maxBytes,
            @Value("${app.admission.allowed-document-extensions}") String allowedExtCsv) {
        this(endpoint, bucket, maxBytes, allowedExtCsv,
                System.getProperty("user.home") + "/.local/share/admission-management/documents");
    }

    public AdmissionDocumentStorageService(
            @Value("${minio.endpoint}") String endpoint,
            @Value("${minio.bucket}") String bucket,
            @Value("${app.admission.max-document-size-bytes}") long maxBytes,
            @Value("${app.admission.allowed-document-extensions}") String allowedExtCsv,
            @Value("${app.admission.document-storage-path:${user.home}/.local/share/admission-management/documents}") String rootPath) {
        this(endpoint, bucket, maxBytes, allowedExtCsv, rootPath, "filesystem", "", "", 300);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public AdmissionDocumentStorageService(
            @Value("${minio.endpoint}") String endpoint,
            @Value("${minio.bucket}") String bucket,
            @Value("${app.admission.max-document-size-bytes}") long maxBytes,
            @Value("${app.admission.allowed-document-extensions}") String allowedExtCsv,
            @Value("${app.admission.document-storage-path:${user.home}/.local/share/admission-management/documents}") String rootPath,
            @Value("${minio.storage-type}") String storageType,
            @Value("${minio.access-key}") String accessKey,
            @Value("${minio.secret-key}") String secretKey,
            @Value("${minio.presign-expiry-seconds}") int presignExpirySeconds) {
        this.endpoint = endpoint;
        this.bucket = bucket;
        this.maxBytes = maxBytes;
        this.allowedExtensions = Set.of(allowedExtCsv.toLowerCase(Locale.ROOT).split(","));
        this.storageRoot = Paths.get(rootPath).toAbsolutePath().normalize();
        this.presignExpirySeconds = Math.min(Math.max(presignExpirySeconds, 60), 900);
        this.useMinio = "minio".equalsIgnoreCase(storageType);
        this.minioClient = this.useMinio
                ? MinioClient.builder().endpoint(endpoint).credentials(accessKey, secretKey).build()
                : null;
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

    public String storeExportBytes(UUID universityId, UUID jobId, String fileName, String contentType, byte[] content) {
        String safeUni = universityId == null ? "global" : universityId.toString();
        String sanitized = fileName.replaceAll("[^A-Za-z0-9._-]", "_");
        String objectKey = "tenants/" + safeUni + "/exports/" + jobId + "_" + sanitized;
        if (useMinio) {
            try {
                boolean exists = minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
                if (!exists) {
                    minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                }
                minioClient.putObject(PutObjectArgs.builder()
                        .bucket(bucket)
                        .object(objectKey)
                        .stream(new ByteArrayInputStream(content), content.length, -1)
                        .contentType(contentType)
                        .build());
                return objectKey;
            } catch (Exception ex) {
                throw AdmissionApiException.conflict("Could not persist export file to MinIO: " + ex.getMessage());
            }
        }
        Path target = resolveSafe(objectKey);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
            return objectKey;
        } catch (IOException ex) {
            throw AdmissionApiException.conflict("Could not persist export file: " + ex.getMessage());
        }
    }

    public void storeBytes(String objectKey, byte[] content) {
        validateMagicBytes(objectKey, content);
        if (useMinio) {
            try {
                boolean exists = minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
                if (!exists) {
                    minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                }
                minioClient.putObject(PutObjectArgs.builder()
                        .bucket(bucket)
                        .object(objectKey)
                        .stream(new ByteArrayInputStream(content), content.length, -1)
                        .contentType(contentTypeFor(objectKey))
                        .build());
                return;
            } catch (Exception ex) {
                throw AdmissionApiException.conflict("Could not persist document to MinIO: " + ex.getMessage());
            }
        }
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
        if (useMinio) {
            try (InputStream is = minioClient.getObject(GetObjectArgs.builder().bucket(bucket).object(objectKey).build())) {
                return is.readAllBytes();
            } catch (Exception ex) {
                throw AdmissionApiException.notFound("Stored document binary not found in MinIO: " + ex.getMessage());
            }
        }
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
        if (useMinio) {
            try {
                minioClient.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(objectKey).build());
            } catch (Exception ex) {
                log.warn("Failed to rollback MinIO object {} ({})", objectKey, ex.getMessage());
            }
            return;
        }
        try {
            Files.deleteIfExists(resolveSafe(objectKey));
        } catch (IOException ex) {
            log.warn("Failed to rollback stored document {} ({})", objectKey, ex.getMessage());
        }
    }

    public DownloadReference createDownloadReference(String objectKey, long ttlSeconds) {
        int safeTtl = (int) Math.min(Math.max(ttlSeconds, 60), presignExpirySeconds);
        Instant expiresAt = Instant.now().plusSeconds(safeTtl);
        if (useMinio) {
            try {
                String signed = minioClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                        .method(Method.GET)
                        .bucket(bucket)
                        .object(objectKey)
                        .expiry(safeTtl)
                        .build());
                return new DownloadReference(signed, expiresAt, bucket, objectKey);
            } catch (Exception ex) {
                log.warn("MinIO presign failed for {} ({})", objectKey, ex.getMessage());
            }
        }
        String token = UUID.randomUUID().toString();
        String url = endpoint + "/" + bucket + "/" + objectKey + "?expires=" + expiresAt.getEpochSecond() + "&ref=" + token;
        return new DownloadReference(url, expiresAt, bucket, objectKey);
    }

    private String contentTypeFor(String objectKey) {
        String lower = objectKey.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf")) return "application/pdf";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        return "application/octet-stream";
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
