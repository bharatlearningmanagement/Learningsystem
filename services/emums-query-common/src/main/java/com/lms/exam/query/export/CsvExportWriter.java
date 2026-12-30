package com.lms.exam.query.export;

import com.lms.exam.query.metadata.FieldMetadata;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.util.List;
import java.util.function.BiFunction;

/**
 * RFC 4180 compliant streaming CSV writer with UTF-8 BOM and OWASP formula-injection neutralization.
 */
public final class CsvExportWriter {

    private CsvExportWriter() {}

    public static <T> byte[] write(
            List<FieldMetadata> columns,
            List<T> rows,
            BiFunction<T, String, Object> valueExtractor,
            ZoneId zoneId
    ) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(Math.max(1024, rows.size() * 96));
        // UTF-8 BOM for clean Unicode rendering in Excel
        baos.write(0xEF);
        baos.write(0xBB);
        baos.write(0xBF);
        try (OutputStreamWriter writer = new OutputStreamWriter(baos, StandardCharsets.UTF_8)) {
            for (int c = 0; c < columns.size(); c++) {
                if (c > 0) writer.write(',');
                writer.write(escapeCsv(SpreadsheetSanitizer.neutralizeFormulaInjection(columns.get(c).label())));
            }
            writer.write("\r\n");

            for (T row : rows) {
                for (int c = 0; c < columns.size(); c++) {
                    if (c > 0) writer.write(',');
                    Object raw = valueExtractor.apply(row, columns.get(c).field());
                    String formatted = SpreadsheetSanitizer.formatValue(raw, zoneId);
                    writer.write(escapeCsv(formatted));
                }
                writer.write("\r\n");
            }
            writer.flush();
        }
        return baos.toByteArray();
    }

    private static String escapeCsv(String value) {
        if (value == null || value.isEmpty()) return "";
        boolean needsQuotes = value.indexOf(',') >= 0
                || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0
                || value.indexOf('\r') >= 0;
        if (!needsQuotes) return value;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
