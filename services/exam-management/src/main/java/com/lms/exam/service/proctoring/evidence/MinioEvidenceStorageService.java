package com.lms.exam.service.proctoring.evidence;

import com.lms.exam.application.ApiException;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.errors.ErrorResponseException;
import io.minio.http.Method;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;

/**
 * MinIO / S3-compatible {@link EvidenceStorageService}.
 * Activate with {@code proctoring.evidence.storage-type=minio}
 * (mapped to the local Docker {@code exam-minio} container on port {@code 9000}).
 */
@Component
@ConditionalOnProperty(name = "proctoring.evidence.storage-type", havingValue = "minio")
public class MinioEvidenceStorageService implements EvidenceStorageService {
    private final MinioClient client;
    private final String bucket;
    private final int presignExpirySeconds;

    public MinioEvidenceStorageService(
            @Value("${proctoring.evidence.minio.endpoint:http://localhost:9000}") String endpoint,
            @Value("${proctoring.evidence.minio.access-key}") String accessKey,
            @Value("${proctoring.evidence.minio.secret-key}") String secretKey,
            @Value("${proctoring.evidence.minio.bucket:exam-proctoring-evidence}") String bucket,
            @Value("${proctoring.evidence.minio.presign-expiry-seconds:300}") int presignExpirySeconds) {
        if (accessKey == null || accessKey.isBlank() || secretKey == null || secretKey.isBlank()) {
            throw new IllegalStateException(
                    "proctoring.evidence.minio.access-key and secret-key must be configured when storage-type=minio");
        }
        this.client = MinioClient.builder()
                .endpoint(endpoint)
                .credentials(accessKey, secretKey)
                .build();
        this.bucket = bucket;
        this.presignExpirySeconds = presignExpirySeconds;
        ensurePrivateBucket();
    }

    private void ensurePrivateBucket() {
        try {
            boolean exists = client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
            if (!exists) {
                client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            }
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to initialise MinIO private bucket: " + bucket, exception);
        }
    }

    @Override
    public void write(String storageKey, byte[] content) {
        validateKey(storageKey);
        if (exists(storageKey)) {
            throw ApiException.conflict("Evidence storage key already exists");
        }
        try {
            client.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(storageKey)
                    .stream(new ByteArrayInputStream(content), content.length, -1)
                    .contentType("application/octet-stream")
                    .build());
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to write evidence to MinIO: " + storageKey, exception);
        }
    }

    @Override
    public InputStream open(String storageKey) {
        validateKey(storageKey);
        try {
            return client.getObject(GetObjectArgs.builder()
                    .bucket(bucket)
                    .object(storageKey)
                    .build());
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to read evidence from MinIO: " + storageKey, exception);
        }
    }

    @Override
    public void delete(String storageKey) {
        validateKey(storageKey);
        try {
            client.removeObject(RemoveObjectArgs.builder()
                    .bucket(bucket)
                    .object(storageKey)
                    .build());
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to delete evidence from MinIO: " + storageKey, exception);
        }
    }

    /**
     * Generates a short-lived pre-signed GET URL for authorised proctor/admin evidence viewing.
     * MinIO credentials are never exposed to browsers.
     */
    public String presignedGetUrl(String storageKey) {
        validateKey(storageKey);
        try {
            return client.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET)
                    .bucket(bucket)
                    .object(storageKey)
                    .expiry(presignExpirySeconds, TimeUnit.SECONDS)
                    .build());
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to generate pre-signed MinIO URL for: " + storageKey, exception);
        }
    }

    private boolean exists(String storageKey) {
        try {
            client.statObject(StatObjectArgs.builder().bucket(bucket).object(storageKey).build());
            return true;
        } catch (ErrorResponseException exception) {
            String code = exception.errorResponse() != null ? exception.errorResponse().code() : "";
            if ("NoSuchKey".equals(code) || "NoSuchObject".equals(code)) {
                return false;
            }
            throw new IllegalStateException("Failed to check MinIO object existence: " + storageKey, exception);
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to check MinIO object existence: " + storageKey, exception);
        }
    }

    private static void validateKey(String storageKey) {
        if (storageKey == null || storageKey.isBlank() || storageKey.contains("..")) {
            throw ApiException.badRequest("Invalid evidence storage key");
        }
    }
}
