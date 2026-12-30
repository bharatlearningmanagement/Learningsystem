package com.lms.exam.query.export;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Prevents CSV / Spreadsheet formula injection and ensures consistent timezone-aware formatting.
 */
public final class SpreadsheetSanitizer {

    private static final DateTimeFormatter DISPLAY_DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z").withLocale(Locale.ENGLISH);

    private SpreadsheetSanitizer() {}

    public static String neutralizeFormulaInjection(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String cleanControl = raw.replace('\u0000', ' ');
        char first = cleanControl.charAt(0);
        String trimmedLead = cleanControl.stripLeading();
        char firstNonSpace = trimmedLead.isEmpty() ? '\0' : trimmedLead.charAt(0);
        if (isFormulaTrigger(first) || isFormulaTrigger(firstNonSpace)) {
            return "'" + cleanControl;
        }
        return cleanControl;
    }

    private static boolean isFormulaTrigger(char c) {
        return c == '=' || c == '+' || c == '-' || c == '@' || c == '\t' || c == '\r';
    }

    public static String formatValue(Object val, ZoneId zoneId) {
        if (val == null) return "";
        if (val instanceof Instant inst) {
            return DISPLAY_DATE_TIME.format(inst.atZone(zoneId == null ? ZoneId.of("UTC") : zoneId));
        }
        if (val instanceof java.sql.Timestamp ts) {
            return DISPLAY_DATE_TIME.format(ts.toInstant().atZone(zoneId == null ? ZoneId.of("UTC") : zoneId));
        }
        if (val instanceof LocalDate ld) {
            return ld.toString();
        }
        if (val instanceof BigDecimal bd) {
            return bd.stripTrailingZeros().toPlainString();
        }
        return neutralizeFormulaInjection(String.valueOf(val));
    }

    public static String safeFilename(String base, String extension) {
        String clean = (base == null ? "export" : base)
                .replaceAll("[^a-zA-Z0-9._-]", "_")
                .replaceAll("_+", "_");
        if (clean.length() > 80) clean = clean.substring(0, 80);
        String ext = (extension != null && extension.startsWith(".")) ? extension : "." + (extension == null ? "dat" : extension);
        return clean + ext;
    }
}
