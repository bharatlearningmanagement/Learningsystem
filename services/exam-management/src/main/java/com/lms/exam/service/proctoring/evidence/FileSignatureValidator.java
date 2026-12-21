package com.lms.exam.service.proctoring.evidence;

import com.lms.exam.application.ApiException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Verifies that uploaded evidence content actually matches one of the declared
 * allowed file extensions by inspecting magic bytes, not just the filename or the
 * client-declared content type (both of which are trivially spoofable).
 */
@Component
public class FileSignatureValidator {
    // Only extensions with a reliable magic-byte check are registered here. New
    // evidence types (video formats, etc.) must add a verified signature before
    // being added to any allow-list; do not add unreliable/partial signatures.
    private static final Map<String, byte[][]> SIGNATURES = Map.of(
            "pdf", new byte[][] { {0x25, 0x50, 0x44, 0x46} },
            "jpg", new byte[][] { {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF} },
            "jpeg", new byte[][] { {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF} },
            "png", new byte[][] { {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A} });

    public void requireValid(String originalFilename, byte[] content, Set<String> allowedExtensions) {
        if (content == null || content.length == 0) throw ApiException.badRequest("Uploaded file is empty");
        String extension = extensionOf(originalFilename);
        if (extension.isEmpty() || !allowedExtensions.contains(extension)) {
            throw ApiException.badRequest("File type is not permitted for this evidence");
        }
        byte[][] candidates = SIGNATURES.get(extension);
        if (candidates == null) return;
        for (byte[] signature : candidates) {
            if (matches(content, signature)) return;
        }
        throw ApiException.badRequest("File content does not match its declared file type");
    }

    private static String extensionOf(String filename) {
        if (filename == null) return "";
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) return "";
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static boolean matches(byte[] content, byte[] signature) {
        if (content.length < signature.length) return false;
        for (int i = 0; i < signature.length; i++) {
            if (content[i] != signature[i]) return false;
        }
        return true;
    }
}
