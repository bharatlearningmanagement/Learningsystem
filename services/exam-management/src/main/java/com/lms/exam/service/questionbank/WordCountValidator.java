package com.lms.exam.service.questionbank;

import com.lms.exam.application.ApiException;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Component;

import java.text.BreakIterator;
import java.util.Locale;

/**
 * Consistent server-side HTML-stripping, Unicode-aware word counter and validator.
 * Used for both descriptive question configuration and student answer validation.
 */
@Component
public class WordCountValidator {

    public int countVisibleWords(String htmlOrText) {
        if (htmlOrText == null || htmlOrText.isBlank()) {
            return 0;
        }
        String visible = Jsoup.parse(htmlOrText).text().trim();
        if (visible.isEmpty()) {
            return 0;
        }
        int count = 0;
        BreakIterator boundary = BreakIterator.getWordInstance(Locale.ROOT);
        boundary.setText(visible);
        int start = boundary.first();
        for (int end = boundary.next(); end != BreakIterator.DONE; start = end, end = boundary.next()) {
            String segment = visible.substring(start, end);
            if (containsWordChar(segment)) {
                count++;
            }
        }
        return count;
    }

    public int validateWithinLimit(String htmlOrText, Integer maxWordLimit) {
        int current = countVisibleWords(htmlOrText);
        if (maxWordLimit != null && maxWordLimit > 0 && current > maxWordLimit) {
            throw ApiException.badRequest(
                    "Maximum word limit exceeded. Allowed: " + maxWordLimit
                            + " words. Current: " + current + " words.");
        }
        return current;
    }

    private boolean containsWordChar(String segment) {
        for (int i = 0; i < segment.length(); ) {
            int cp = segment.codePointAt(i);
            if (Character.isLetterOrDigit(cp)) {
                return true;
            }
            i += Character.charCount(cp);
        }
        return false;
    }
}
