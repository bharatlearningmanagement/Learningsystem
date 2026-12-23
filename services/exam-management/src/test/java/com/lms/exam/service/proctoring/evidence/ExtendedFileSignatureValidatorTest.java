package com.lms.exam.service.proctoring.evidence;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lms.exam.application.ApiException;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ExtendedFileSignatureValidatorTest {
    private final FileSignatureValidator validator = new FileSignatureValidator();

    @Test
    void acceptsValidWebmHeader() {
        byte[] webm = new byte[] {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, 0x01, 0x02};
        assertThatCode(() -> validator.requireValid("room.webm", webm, Set.of("webm", "mp4")))
                .doesNotThrowAnyException();
    }

    @Test
    void acceptsValidMp4FtypHeader() {
        byte[] mp4 = new byte[] {0x00, 0x00, 0x00, 0x18, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'};
        assertThatCode(() -> validator.requireValid("clip.mp4", mp4, Set.of("webm", "mp4")))
                .doesNotThrowAnyException();
    }

    @Test
    void acceptsValidWebpHeader() {
        byte[] webp = new byte[] {'R', 'I', 'F', 'F', 0x00, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P'};
        assertThatCode(() -> validator.requireValid("snap.webp", webp, Set.of("webp", "png")))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsSpoofedMp4() {
        byte[] bogus = new byte[] {0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08};
        assertThatThrownBy(() -> validator.requireValid("fake.mp4", bogus, Set.of("mp4")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("does not match");
    }
}
