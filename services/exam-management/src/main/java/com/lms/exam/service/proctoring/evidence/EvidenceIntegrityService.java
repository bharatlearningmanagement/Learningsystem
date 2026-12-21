package com.lms.exam.service.proctoring.evidence;

/**
 * Cryptographic integrity checks for evidence content. Used both at upload time (to
 * compute the persisted hash) and at retrieval time (to detect silent corruption).
 */
public interface EvidenceIntegrityService {

    /** Computes the lower-case hex SHA-256 digest of {@code content}. */
    String sha256Hex(byte[] content);

    /**
     * Verifies {@code content} still matches {@code expectedHashHex}. Throws
     * {@link com.lms.exam.application.ApiException} (409) if the content has been
     * altered or corrupted since it was uploaded.
     */
    void verify(String expectedHashHex, byte[] content);
}
