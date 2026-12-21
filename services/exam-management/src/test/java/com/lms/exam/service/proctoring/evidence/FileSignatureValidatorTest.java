package com.lms.exam.service.proctoring.evidence;

import com.lms.exam.application.ApiException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileSignatureValidatorTest {
    private final FileSignatureValidator validator = new FileSignatureValidator();

    @Test
    void acceptsContentWhoseMagicBytesMatchTheDeclaredExtension() {
        byte[] pdf = concat(new byte[] {0x25, 0x50, 0x44, 0x46}, "-1.4 body".getBytes(StandardCharsets.US_ASCII));
        validator.requireValid("card.pdf", pdf, Set.of("pdf", "png"));
    }

    @Test
    void rejectsContentWhoseMagicBytesDoNotMatchTheDeclaredExtension() {
        byte[] notAPdf = "plain text pretending to be a pdf".getBytes(StandardCharsets.US_ASCII);
        assertThatThrownBy(() -> validator.requireValid("card.pdf", notAPdf, Set.of("pdf")))
                .isInstanceOfSatisfying(ApiException.class,
                        exception -> assertThat(exception.getMessage()).contains("does not match"));
    }

    @Test
    void rejectsExtensionsOutsideTheAllowedSet() {
        byte[] content = {0x25, 0x50, 0x44, 0x46};
        assertThatThrownBy(() -> validator.requireValid("card.exe", content, Set.of("pdf", "png")))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsMissingOrEmptyFilenameExtension() {
        assertThatThrownBy(() -> validator.requireValid("card", new byte[] {1}, Set.of("pdf")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> validator.requireValid(null, new byte[] {1}, Set.of("pdf")))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsEmptyContent() {
        assertThatThrownBy(() -> validator.requireValid("card.pdf", new byte[0], Set.of("pdf")))
                .isInstanceOf(ApiException.class);
    }

    private static byte[] concat(byte[] first, byte[] second) {
        byte[] result = new byte[first.length + second.length];
        System.arraycopy(first, 0, result, 0, first.length);
        System.arraycopy(second, 0, result, first.length, second.length);
        return result;
    }
}
