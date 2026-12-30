package com.lms.exam.query.export;

import com.lms.exam.query.metadata.FieldMetadata;
import com.lms.exam.query.model.FilterDataType;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Pure-JDK streaming OOXML (.xlsx) workbook writer.
 * Produces Data + Audit Metadata sheets with styled headers, frozen top row, typed numeric cells,
 * and OWASP spreadsheet formula-injection prevention without external XML parser risks.
 */
public final class XlsxExportWriter {

    private XlsxExportWriter() {}

    public static <T> byte[] write(
            String sheetTitle,
            List<FieldMetadata> columns,
            List<T> rows,
            BiFunction<T, String, Object> valueExtractor,
            ZoneId zoneId,
            Map<String, String> auditMetadata
    ) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(Math.max(4096, rows.size() * 140));
        try (ZipOutputStream zip = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            writeEntry(zip, "[Content_Types].xml", CONTENT_TYPES_XML);
            writeEntry(zip, "_rels/.rels", ROOT_RELS_XML);
            writeEntry(zip, "xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML);
            writeEntry(zip, "xl/styles.xml", STYLES_XML);
            writeEntry(zip, "xl/workbook.xml", buildWorkbookXml(sheetTitle));
            writeEntry(zip, "xl/worksheets/sheet1.xml", buildDataSheetXml(columns, rows, valueExtractor, zoneId));
            writeEntry(zip, "xl/worksheets/sheet2.xml", buildAuditSheetXml(auditMetadata));
        }
        return baos.toByteArray();
    }

    private static void writeEntry(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static String buildWorkbookXml(String sheetTitle) {
        String safeName = sanitizeSheetName(sheetTitle);
        return """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets>
                    <sheet name="%s" sheetId="1" r:id="rId1"/>
                    <sheet name="Export Audit" sheetId="2" r:id="rId2"/>
                  </sheets>
                </workbook>
                """.formatted(escapeXml(safeName));
    }

    private static <T> String buildDataSheetXml(
            List<FieldMetadata> columns,
            List<T> rows,
            BiFunction<T, String, Object> valueExtractor,
            ZoneId zoneId
    ) {
        StringBuilder sb = new StringBuilder(Math.max(2048, rows.size() * 128));
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n");
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">\n");
        sb.append("  <sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews>\n");
        sb.append("  <cols>\n");
        for (int c = 0; c < columns.size(); c++) {
            int width = Math.min(48, Math.max(16, columns.get(c).label().length() + 6));
            sb.append("    <col min=\"").append(c + 1).append("\" max=\"").append(c + 1)
                    .append("\" width=\"").append(width).append("\" customWidth=\"1\"/>\n");
        }
        sb.append("  </cols>\n");
        sb.append("  <sheetData>\n");

        // Row 1: Header
        sb.append("    <row r=\"1\">\n");
        for (int c = 0; c < columns.size(); c++) {
            String cellRef = colName(c) + "1";
            String headerText = escapeXml(SpreadsheetSanitizer.neutralizeFormulaInjection(columns.get(c).label()));
            sb.append("      <c r=\"").append(cellRef).append("\" t=\"inlineStr\" s=\"1\"><is><t>")
                    .append(headerText).append("</t></is></c>\n");
        }
        sb.append("    </row>\n");

        // Data rows
        for (int r = 0; r < rows.size(); r++) {
            int rowNum = r + 2;
            T row = rows.get(r);
            sb.append("    <row r=\"").append(rowNum).append("\">\n");
            for (int c = 0; c < columns.size(); c++) {
                FieldMetadata col = columns.get(c);
                String cellRef = colName(c) + rowNum;
                Object raw = valueExtractor.apply(row, col.field());
                if (raw != null && col.type() == FilterDataType.NUMBER && raw instanceof Number) {
                    BigDecimal bd = raw instanceof BigDecimal b ? b : new BigDecimal(raw.toString());
                    sb.append("      <c r=\"").append(cellRef).append("\" t=\"n\"><v>")
                            .append(bd.stripTrailingZeros().toPlainString()).append("</v></c>\n");
                } else {
                    String formatted = SpreadsheetSanitizer.formatValue(raw, zoneId);
                    sb.append("      <c r=\"").append(cellRef).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                            .append(escapeXml(formatted)).append("</t></is></c>\n");
                }
            }
            sb.append("    </row>\n");
        }
        sb.append("  </sheetData>\n");
        sb.append("</worksheet>\n");
        return sb.toString();
    }

    private static String buildAuditSheetXml(Map<String, String> auditMetadata) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n");
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">\n");
        sb.append("  <cols><col min=\"1\" max=\"1\" width=\"28\" customWidth=\"1\"/><col min=\"2\" max=\"2\" width=\"72\" customWidth=\"1\"/></cols>\n");
        sb.append("  <sheetData>\n");
        sb.append("    <row r=\"1\"><c r=\"A1\" t=\"inlineStr\" s=\"1\"><is><t>Property</t></is></c><c r=\"B1\" t=\"inlineStr\" s=\"1\"><is><t>Value</t></is></c></row>\n");
        if (auditMetadata != null) {
            int row = 2;
            for (Map.Entry<String, String> entry : auditMetadata.entrySet()) {
                String k = escapeXml(SpreadsheetSanitizer.neutralizeFormulaInjection(entry.getKey()));
                String v = escapeXml(SpreadsheetSanitizer.neutralizeFormulaInjection(entry.getValue()));
                sb.append("    <row r=\"").append(row).append("\">")
                        .append("<c r=\"A").append(row).append("\" t=\"inlineStr\"><is><t>").append(k).append("</t></is></c>")
                        .append("<c r=\"B").append(row).append("\" t=\"inlineStr\"><is><t>").append(v).append("</t></is></c>")
                        .append("</row>\n");
                row++;
            }
        }
        sb.append("  </sheetData>\n</worksheet>\n");
        return sb.toString();
    }

    private static String sanitizeSheetName(String raw) {
        String s = (raw == null || raw.isBlank()) ? "Export" : raw.replaceAll("[\\\\/?*\\[\\]:]", " ").trim();
        if (s.length() > 31) s = s.substring(0, 31).trim();
        return s.isEmpty() ? "Export" : s;
    }

    private static String colName(int zeroBased) {
        StringBuilder sb = new StringBuilder();
        int n = zeroBased + 1;
        while (n > 0) {
            int rem = (n - 1) % 26;
            sb.append((char) ('A' + rem));
            n = (n - 1) / 26;
        }
        return sb.reverse().toString();
    }

    private static String escapeXml(String input) {
        if (input == null || input.isEmpty()) return "";
        StringBuilder out = new StringBuilder(input.length() + 16);
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&apos;");
                default -> {
                    // Strip invalid XML 1.0 control chars except tab, lf, cr
                    if (c == 0x9 || c == 0xA || c == 0xD || (c >= 0x20 && c <= 0xD7FF) || (c >= 0xE000 && c <= 0xFFFD)) {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }

    private static final String CONTENT_TYPES_XML = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
              <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
              <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
              <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
            </Types>
            """;

    private static final String ROOT_RELS_XML = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
            </Relationships>
            """;

    private static final String WORKBOOK_RELS_XML = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
              <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
              <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
            </Relationships>
            """;

    private static final String STYLES_XML = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <fonts count="2">
                <font><sz val="10"/><name val="Calibri"/></font>
                <font><b/><sz val="10"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
              </fonts>
              <fills count="3">
                <fill><patternFill patternType="none"/></fill>
                <fill><patternFill patternType="gray125"/></fill>
                <fill><patternFill patternType="solid"><fgColor rgb="FFC8102E"/><bgColor indexed="64"/></patternFill></fill>
              </fills>
              <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
              <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
              <cellXfs count="2">
                <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
                <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
              </cellXfs>
            </styleSheet>
            """;
}
