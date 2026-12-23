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
            "png", new byte[][] { {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A} },
            // EBML header used by WebM/Matroska containers.
            "webm", new byte[][] { {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3} },
            // RIFF container prefix used by WebP images (validated further for WEBP tag).
            "webp", new byte[][] { {0x52, 0x49, 0x46, 0x46} });

    public void requireValid(String originalFilename, byte[] content, Set<String> allowedExtensions) {
        if (content == null || content.length == 0) throw ApiException.badRequest("Uploaded file is empty");
        String extension = extensionOf(originalFilename);
        if (extension.isEmpty() || !allowedExtensions.contains(extension)) {
            throw ApiException.badRequest("File type is not permitted for this evidence");
        }
        if ("mp4".equals(extension)) {
            // ISO BMFF / MP4 stores 'ftyp' at byte offset 4.
            if (content.length < 8
                    || content[4] != 'f' || content[5] != 't' || content[6] != 'y' || content[7] != 'p') {
                throw ApiException.badRequest("File content does not match its declared file type");
            }
            return;
        }
        if ("webp".equals(extension)) {
            if (content.length < 12
                    || !matches(content, SIGNATURES.get("webp")[0])
                    || content[8] != 'W' || content[9] != 'E' || content[10] != 'B' || content[11] != 'P') {
                throw ApiException.badRequest("File content does not match its declared file type");
            }
            return;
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
