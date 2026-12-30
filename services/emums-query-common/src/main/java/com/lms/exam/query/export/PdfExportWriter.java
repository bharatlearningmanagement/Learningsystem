package com.lms.exam.query.export;

import com.lms.exam.query.metadata.FieldMetadata;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/**
 * Pure-JDK vector PDF 1.4 tabular report generator (A4 Landscape, Helvetica + Helvetica-Bold).
 */
public final class PdfExportWriter {

    private static final float PAGE_WIDTH = 842f;
    private static final float PAGE_HEIGHT = 595f;
    private static final float MARGIN = 36f;

    private PdfExportWriter() {}

    public static <T> byte[] write(
            String title,
            String subtitle,
            List<FieldMetadata> columns,
            List<T> rows,
            BiFunction<T, String, Object> valueExtractor,
            ZoneId zoneId
    ) throws IOException {
        List<FieldMetadata> safeCols = columns.size() > 9 ? columns.subList(0, 9) : columns;
        List<StringBuilder> pageStreams = new ArrayList<>();

        int maxRowsPerPage = 24;
        int totalPages = Math.max(1, (rows.size() + maxRowsPerPage - 1) / maxRowsPerPage);
        float usableWidth = PAGE_WIDTH - 2 * MARGIN;
        float colWidth = safeCols.isEmpty() ? usableWidth : usableWidth / safeCols.size();
        int maxCharsPerCol = Math.max(8, (int) (colWidth / 5.1f) - 2);

        for (int p = 0; p < totalPages; p++) {
            StringBuilder s = new StringBuilder();
            // Header band (IIMT Crimson)
            s.append("0.784 0.063 0.180 rg\n");
            s.append(MARGIN).append(" ").append(PAGE_HEIGHT - 64).append(" ").append(usableWidth).append(" 34 re f\n");
            s.append("1 1 1 rg\n");
            appendText(s, "F2", 13, MARGIN + 12, PAGE_HEIGHT - 44, title == null ? "EMUMS Export Report" : title);
            if (subtitle != null && !subtitle.isBlank()) {
                appendText(s, "F1", 8, MARGIN + 12, PAGE_HEIGHT - 57, truncate(subtitle, 130));
            }

            float tableTop = PAGE_HEIGHT - 82;
            // Column header background
            s.append("0.094 0.094 0.106 rg\n");
            s.append(MARGIN).append(" ").append(tableTop - 20).append(" ").append(usableWidth).append(" 20 re f\n");
            s.append("1 1 1 rg\n");
            for (int c = 0; c < safeCols.size(); c++) {
                float x = MARGIN + c * colWidth + 5;
                appendText(s, "F2", 8, x, tableTop - 13, truncate(safeCols.get(c).label(), maxCharsPerCol));
            }

            int start = p * maxRowsPerPage;
            int end = Math.min(rows.size(), start + maxRowsPerPage);
            float y = tableTop - 20;
            for (int r = start; r < end; r++) {
                float rowBottom = y - 18;
                if ((r - start) % 2 == 1) {
                    s.append("0.980 0.969 0.969 rg\n");
                    s.append(MARGIN).append(" ").append(rowBottom).append(" ").append(usableWidth).append(" 18 re f\n");
                }
                s.append("0.15 0.15 0.15 rg\n");
                T row = rows.get(r);
                for (int c = 0; c < safeCols.size(); c++) {
                    Object raw = valueExtractor.apply(row, safeCols.get(c).field());
                    String text = SpreadsheetSanitizer.formatValue(raw, zoneId);
                    float x = MARGIN + c * colWidth + 5;
                    appendText(s, "F1", 8, x, rowBottom + 5, truncate(text, maxCharsPerCol));
                }
                // Row divider
                s.append("0.88 0.88 0.88 RG 0.4 w ").append(MARGIN).append(" ").append(rowBottom)
                        .append(" m ").append(MARGIN + usableWidth).append(" ").append(rowBottom).append(" l S\n");
                y = rowBottom;
            }
            if (rows.isEmpty()) {
                s.append("0.35 0.35 0.35 rg\n");
                appendText(s, "F1", 9, MARGIN + 8, tableTop - 40, "No records matched the active query filters.");
            }

            // Footer
            s.append("0.45 0.45 0.45 rg\n");
            appendText(s, "F1", 8, MARGIN, 22, "Total Records: " + rows.size() + "   |   Page " + (p + 1) + " of " + totalPages);
            pageStreams.add(s);
        }

        return assemblePdfDocument(pageStreams);
    }

    private static byte[] assemblePdfDocument(List<StringBuilder> pageStreams) throws IOException {
        // Object layout:
        // 1: Catalog
        // 2: Pages
        // 3: Font F1 (Helvetica)
        // 4: Font F2 (Helvetica-Bold)
        // Per page i (0..n-1): Page object = 5 + 2*i, Content stream = 6 + 2*i
        List<byte[]> objects = new ArrayList<>();
        int pageCount = pageStreams.size();
        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < pageCount; i++) {
            if (i > 0) kids.append(' ');
            kids.append(5 + 2 * i).append(" 0 R");
        }

        objects.add("<< /Type /Catalog /Pages 2 0 R >>".getBytes(StandardCharsets.ISO_8859_1));
        objects.add(("<< /Type /Pages /Kids [" + kids + "] /Count " + pageCount + " >>").getBytes(StandardCharsets.ISO_8859_1));
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>".getBytes(StandardCharsets.ISO_8859_1));
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>".getBytes(StandardCharsets.ISO_8859_1));

        for (int i = 0; i < pageCount; i++) {
            int contentId = 6 + 2 * i;
            String pageDict = "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + (int) PAGE_WIDTH + " " + (int) PAGE_HEIGHT + "] "
                    + "/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents " + contentId + " 0 R >>";
            objects.add(pageDict.getBytes(StandardCharsets.ISO_8859_1));

            byte[] streamBytes = pageStreams.get(i).toString().getBytes(StandardCharsets.ISO_8859_1);
            ByteArrayOutputStream obj = new ByteArrayOutputStream();
            obj.write(("<< /Length " + streamBytes.length + " >>\nstream\n").getBytes(StandardCharsets.ISO_8859_1));
            obj.write(streamBytes);
            obj.write("\nendstream".getBytes(StandardCharsets.ISO_8859_1));
            objects.add(obj.toByteArray());
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write("%PDF-1.4\n".getBytes(StandardCharsets.ISO_8859_1));
        List<Integer> offsets = new ArrayList<>();
        for (int i = 0; i < objects.size(); i++) {
            offsets.add(out.size());
            out.write(((i + 1) + " 0 obj\n").getBytes(StandardCharsets.ISO_8859_1));
            out.write(objects.get(i));
            out.write("\nendobj\n".getBytes(StandardCharsets.ISO_8859_1));
        }

        int xrefPos = out.size();
        out.write(("xref\n0 " + (objects.size() + 1) + "\n").getBytes(StandardCharsets.ISO_8859_1));
        out.write("0000000000 65535 f \n".getBytes(StandardCharsets.ISO_8859_1));
        for (int off : offsets) {
            out.write(String.format("%010d 00000 n \n", off).getBytes(StandardCharsets.ISO_8859_1));
        }
        out.write(("trailer\n<< /Size " + (objects.size() + 1) + " /Root 1 0 R >>\nstartxref\n" + xrefPos + "\n%%EOF\n")
                .getBytes(StandardCharsets.ISO_8859_1));
        return out.toByteArray();
    }

    private static void appendText(StringBuilder s, String font, int size, float x, float y, String text) {
        s.append("BT /").append(font).append(" ").append(size).append(" Tf ")
                .append(x).append(" ").append(y).append(" Td (")
                .append(escapePdf(text)).append(") Tj ET\n");
    }

    private static String escapePdf(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\\' || c == '(' || c == ')') {
                sb.append('\\').append(c);
            } else if (c >= 32 && c <= 126) {
                sb.append(c);
            } else if (c >= 127) {
                sb.append(' ');
            }
        }
        return sb.toString();
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        if (s.length() <= max) return s;
        return max > 3 ? s.substring(0, max - 3) + "..." : s.substring(0, max);
    }
}
