package com.lms.exam.service.questionbank;

import com.lms.exam.application.ApiException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WordCountValidatorTest {
    private final WordCountValidator validator = new WordCountValidator();

    @Test
    void countsVisibleWordsIgnoringHtmlTags() {
        String html = "<p><strong>Database</strong> <em>normalisation</em> reduces redundancy.</p><ul><li>1NF</li><li>2NF</li></ul>";
        assertEquals(6, validator.countVisibleWords(html));
    }

    @Test
    void supportsUnicodeMultilingualText() {
        assertEquals(3, validator.countVisibleWords("<p>डेटाबेस सामान्यीकरण महत्वपूर्ण</p>"));
    }

    @Test
    void acceptsAnswerWithin100WordLimit() {
        String words100 = "word ".repeat(100).trim();
        assertEquals(100, validator.validateWithinLimit("<p>" + words100 + "</p>", 100));
    }

    @Test
    void rejectsAnswerExceeding100WordLimitWithExactMessage() {
        String words101 = "word ".repeat(101).trim();
        ApiException ex = assertThrows(ApiException.class,
                () -> validator.validateWithinLimit("<p>" + words101 + "</p>", 100));
        assertTrue(ex.getMessage().contains("Allowed: 100 words. Current: 101 words."));
    }

    @Test
    void rejectsAnswerExceeding200WordLimit() {
        String words201 = "answer ".repeat(201).trim();
        ApiException ex = assertThrows(ApiException.class,
                () -> validator.validateWithinLimit(words201, 200));
        assertTrue(ex.getMessage().contains("Allowed: 200 words. Current: 201 words."));
    }
}
