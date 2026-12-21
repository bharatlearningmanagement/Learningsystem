package com.lms.exam.service.proctoring.evidence;

import com.lms.exam.application.ApiException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Sha256EvidenceIntegrityServiceTest {
    private final Sha256EvidenceIntegrityService service = new Sha256EvidenceIntegrityService();

    @Test
    void computesStableLowercaseHexDigest() {
        byte[] content = "hello evidence".getBytes(StandardCharsets.UTF_8);
        String hash = service.sha256Hex(content);
        assertThat(hash).hasSize(64).matches("[0-9a-f]{64}");
        assertThat(service.sha256Hex(content)).isEqualTo(hash);
    }

    @Test
    void verifyPassesOnlyWhenHashMatchesContent() {
        byte[] content = "evidence bytes".getBytes(StandardCharsets.UTF_8);
        String hash = service.sha256Hex(content);
        service.verify(hash, content);
        assertThatThrownBy(() -> service.verify(hash, "tampered bytes".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(ApiException.class);
    }
}
