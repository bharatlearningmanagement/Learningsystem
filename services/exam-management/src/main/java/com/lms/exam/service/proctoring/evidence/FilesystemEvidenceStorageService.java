package com.lms.exam.service.proctoring.evidence;

import com.lms.exam.application.ApiException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Filesystem-backed {@link EvidenceStorageService}. Files are written beneath a
 * single configured root directory that must not be web-served directly; all access
 * must go through {@link EvidenceAccessService}.
 *
 * <p>This is a working default suitable for a single-node or shared-volume
 * deployment. Deployments that need object storage (S3/MinIO) with built-in
 * replication should supply an alternative {@link EvidenceStorageService} bean;
 * no other proctoring code needs to change.
 */
@Component
@ConditionalOnProperty(name = "proctoring.evidence.storage-type", havingValue = "filesystem", matchIfMissing = true)
public class FilesystemEvidenceStorageService implements EvidenceStorageService {
    private final Path root;

    public FilesystemEvidenceStorageService(
            @Value("${proctoring.evidence.storage-path:#{null}}") String storagePath) {
        if (storagePath == null || storagePath.isBlank()) {
            throw new IllegalStateException(
                    "proctoring.evidence.storage-path must be configured to a private, non-web-served directory");
        }
        this.root = Path.of(storagePath).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to create evidence storage directory: " + root, exception);
        }
    }

    @Override
    public void write(String storageKey, byte[] content) {
        Path target = resolve(storageKey);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (java.nio.file.FileAlreadyExistsException exception) {
            throw ApiException.conflict("Evidence storage key already exists");
        } catch (IOException exception) {
            throw storageUnavailable(exception);
        }
    }

    @Override
    public InputStream open(String storageKey) {
        Path source = resolve(storageKey);
        try {
            return new ByteArrayInputStream(Files.readAllBytes(source));
        } catch (IOException exception) {
            throw storageUnavailable(exception);
        }
    }

    @Override
    public void delete(String storageKey) {
        Path target = resolve(storageKey);
        try {
            Files.deleteIfExists(target);
        } catch (IOException exception) {
            throw storageUnavailable(exception);
        }
    }

    private Path resolve(String storageKey) {
        if (storageKey == null || storageKey.isBlank() || storageKey.contains("..")) {
            throw ApiException.badRequest("Invalid evidence storage key");
        }
        Path resolved = root.resolve(storageKey).normalize();
        if (!resolved.startsWith(root)) {
            throw ApiException.badRequest("Invalid evidence storage key");
        }
        return resolved;
    }

    private static UncheckedIOException storageUnavailable(IOException cause) {
        throw new UncheckedIOException(cause);
    }
}
