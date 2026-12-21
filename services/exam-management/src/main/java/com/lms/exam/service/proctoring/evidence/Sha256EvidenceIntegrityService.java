package com.lms.exam.service.proctoring.evidence;

import com.lms.exam.application.ApiException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

@Component
public class Sha256EvidenceIntegrityService implements EvidenceIntegrityService {

    @Override
    public String sha256Hex(byte[] content) {
        return HexFormat.of().formatHex(digest(content));
    }

    @Override
    public void verify(String expectedHashHex, byte[] content) {
        if (!sha256Hex(content).equalsIgnoreCase(expectedHashHex)) {
            throw ApiException.conflict("Evidence content failed integrity verification");
        }
    }

    private static byte[] digest(byte[] content) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(content);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required but unavailable", exception);
        }
    }
}
