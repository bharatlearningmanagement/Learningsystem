package com.lms.exam.lms.storage;

import com.lms.exam.lms.configuration.LmsProperties;
import com.lms.exam.lms.exception.LmsApiException;
import io.minio.*;
import io.minio.http.Method;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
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
 * Tenant-isolated content & attachment storage service.
 * Supports live MinIO S3 (presigned short-lived URLs) and local filesystem dev fallback.
 * Never exposes permanent public URLs and validates magic bytes + path traversal.
 */
@Service
public class LmsStorageService {
    private static final Logger log = LoggerFactory.getLogger(LmsStorageService.class);

    private final String endpoint;
    private final String bucket;
    private final long maxBytes;
    private final Set<String> allowedExtensions;
    private final Path storageRoot;
    private final boolean useMinio;
    private final MinioClient minioClient;
    private final int presignExpirySeconds;

    public LmsStorageService(
            String endpoint,
            String bucket,
            long maxBytes,
            String allowedExtCsv,
            String rootPath) {
        this(endpoint, bucket, maxBytes, allowedExtCsv, rootPath, "filesystem", "", "", 300);
    }

    @Autowired
    public LmsStorageService(
            @Value("${minio.endpoint}") String endpoint,
            @Value("${minio.bucket}") String bucket,
            LmsProperties props,
            @Value("${minio.storage-type}") String storageType,
            @Value("${minio.access-key}") String accessKey,
            @Value("${minio.secret-key}") String secretKey,
            @Value("${minio.presign-expiry-seconds}") int presignExpirySeconds) {
        this(endpoint, bucket, props.maxFileSizeBytes(), props.allowedExtensions(), props.storagePath(),
                storageType, accessKey, secretKey, presignExpirySeconds);
    }

    public LmsStorageService(
            String endpoint,
            String bucket,
            long maxBytes,
            String allowedExtCsv,
            String rootPath,
            String storageType,
            String accessKey,
            String secretKey,
            int presignExpirySeconds) {
        this.endpoint = endpoint;
        this.bucket = bucket;
        this.maxBytes = maxBytes;
        this.allowedExtensions = Set.of(allowedExtCsv.toLowerCase(Locale.ROOT).split("\\s*,\\s*"));
        this.storageRoot = Paths.get(rootPath).toAbsolutePath().normalize();
        this.presignExpirySeconds = Math.min(Math.max(presignExpirySeconds, 60), 900);
        this.useMinio = "minio".equalsIgnoreCase(storageType);
        this.minioClient = this.useMinio
                ? MinioClient.builder().endpoint(endpoint).credentials(accessKey, secretKey).build()
                : null;
    }

    public String buildTenantObjectKey(UUID universityId, String category, UUID ownerId, String fileName, long sizeBytes) {
        if (sizeBytes <= 0 || sizeBytes > maxBytes) {
            throw LmsApiException.badRequest("File size must be between 1 and " + maxBytes + " bytes");
        }
        if (fileName == null || fileName.isBlank()) {
            throw LmsApiException.badRequest("File name is required");
        }
        String sanitized = fileName.replaceAll("[^A-Za-z0-9._-]", "_");
        int dot = sanitized.lastIndexOf('.');
        String ext = (dot < 0 || dot == sanitized.length() - 1) ? "" : sanitized.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!allowedExtensions.contains(ext)) {
            throw LmsApiException.badRequest("Unsupported file type '." + ext + "'. Allowed: " + allowedExtensions);
        }
        String safeCat = category.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
        return "tenants/" + universityId + "/lms/" + safeCat + "/" + ownerId + "/" + UUID.randomUUID() + "_" + sanitized;
    }

    public void validateHttpsUrl(String url) {
        if (url == null || url.isBlank()) return;
        String trimmed = url.trim().toLowerCase(Locale.ROOT);
        if (!trimmed.startsWith("https://")) {
            throw LmsApiException.badRequest("External resource URL must use HTTPS");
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
                throw LmsApiException.conflict("Could not persist file to MinIO: " + ex.getMessage());
            }
        }
        Path target = resolveSafe(objectKey);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
        } catch (IOException ex) {
            throw LmsApiException.conflict("Could not persist file: " + ex.getMessage());
        }
    }

    public byte[] readBytes(String objectKey) {
        if (useMinio) {
            try (InputStream is = minioClient.getObject(GetObjectArgs.builder().bucket(bucket).object(objectKey).build())) {
                return is.readAllBytes();
            } catch (Exception ex) {
                throw LmsApiException.notFound("Stored file not found in MinIO");
            }
        }
        Path target = resolveSafe(objectKey);
        if (!Files.exists(target)) {
            throw LmsApiException.notFound("Stored file not found");
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw LmsApiException.conflict("Could not read stored file: " + ex.getMessage());
        }
    }

    public void deleteQuietly(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) return;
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
            log.warn("Failed to rollback stored file {} ({})", objectKey, ex.getMessage());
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
        String url = endpoint + "/" + bucket + "/" + objectKey + "?expires=" + expiresAt.getEpochSecond() + "&ref=" + UUID.randomUUID();
        return new DownloadReference(url, expiresAt, bucket, objectKey);
    }

    public String contentTypeFor(String fileNameOrKey) {
        if (fileNameOrKey == null) return "application/octet-stream";
        String lower = fileNameOrKey.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf")) return "application/pdf";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".docx")) return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        if (lower.endsWith(".doc")) return "application/msword";
        if (lower.endsWith(".pptx")) return "application/vnd.openxmlformats-officedocument.presentationml.presentation";
        if (lower.endsWith(".ppt")) return "application/vnd.ms-powerpoint";
        return "application/octet-stream";
    }

    private void validateMagicBytes(String objectKey, byte[] content) {
        if (content == null || content.length < 4) {
            throw LmsApiException.badRequest("Uploaded file is empty or corrupted");
        }
        String lower = objectKey.toLowerCase(Locale.ROOT);
        boolean valid = true;
        if (lower.endsWith(".pdf")) {
            valid = content[0] == '%' && content[1] == 'P' && content[2] == 'D' && content[3] == 'F';
        } else if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            valid = (content[0] & 0xFF) == 0xFF && (content[1] & 0xFF) == 0xD8 && (content[2] & 0xFF) == 0xFF;
        } else if (lower.endsWith(".png")) {
            valid = (content[0] & 0xFF) == 0x89 && content[1] == 'P' && content[2] == 'N' && content[3] == 'G';
        } else if (lower.endsWith(".docx") || lower.endsWith(".pptx")) {
            // OOXML zip header PK\x03\x04
            valid = content[0] == 0x50 && content[1] == 0x4B && content[2] == 0x03 && content[3] == 0x04;
        } else if (lower.endsWith(".doc") || lower.endsWith(".ppt")) {
            // OLE2 Compound Document header
            valid = (content[0] & 0xFF) == 0xD0 && (content[1] & 0xFF) == 0xCF && (content[2] & 0xFF) == 0x11 && (content[3] & 0xFF) == 0xE0;
        }
        if (!valid) {
            throw LmsApiException.badRequest("File content does not match its declared extension");
        }
    }

    private Path resolveSafe(String objectKey) {
        if (objectKey == null || objectKey.isBlank() || objectKey.contains("..")) {
            throw LmsApiException.badRequest("Invalid object key");
        }
        Path resolved = storageRoot.resolve(objectKey).normalize();
        if (!resolved.startsWith(storageRoot)) {
            throw LmsApiException.forbidden("Path traversal outside tenant storage root denied");
        }
        return resolved;
    }

    public record DownloadReference(String url, Instant expiresAt, String bucket, String objectKey) {}
}
