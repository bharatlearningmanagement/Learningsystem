package com.lms.exam.role.query;

import com.lms.exam.role.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

@Service
public class RoleExportStorageService {

    private final Path root;

    public RoleExportStorageService(
            @Value("${emums.query.export-storage-path:${user.home}/.local/share/role-management/exports}") String rootPath
    ) {
        this.root = Paths.get(rootPath).toAbsolutePath().normalize();
    }

    public String store(UUID universityId, UUID jobId, String fileName, byte[] content) {
        String safeUni = universityId == null ? "global" : universityId.toString();
        String cleanName = fileName.replaceAll("[^A-Za-z0-9._-]", "_");
        String objectKey = safeUni + "/" + jobId + "_" + cleanName;
        Path target = resolveSafe(objectKey);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
            return objectKey;
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to persist export file: " + ex.getMessage());
        }
    }

    public byte[] read(String objectKey) {
        Path target = resolveSafe(objectKey);
        if (!Files.exists(target)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Export file not found or expired");
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to read export file: " + ex.getMessage());
        }
    }

    private Path resolveSafe(String objectKey) {
        if (objectKey == null || objectKey.isBlank() || objectKey.contains("..")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid export storage key");
        }
        Path resolved = root.resolve(objectKey).normalize();
        if (!resolved.startsWith(root)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Path traversal denied");
        }
        return resolved;
    }
}
