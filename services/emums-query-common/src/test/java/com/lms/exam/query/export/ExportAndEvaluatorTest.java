package com.lms.exam.query.export;

import com.lms.exam.query.config.QueryFrameworkSettings;
import com.lms.exam.query.metadata.FieldMetadata;
import com.lms.exam.query.metadata.ResourceQuerySchema;
import com.lms.exam.query.model.*;
import com.lms.exam.query.sql.InMemoryUnifiedQueryEvaluator;
import com.lms.exam.query.validation.UnifiedQueryValidator;
import com.lms.exam.query.validation.ValidatedQuery;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.*;

class ExportAndEvaluatorTest {

    record SampleRow(String id, String name, BigDecimal score, String status, Instant createdAt) {}

    @Test
    void neutralizesFormulaInjectionAcrossCsvXlsxAndPdf() throws Exception {
        List<FieldMetadata> cols = List.of(
                FieldMetadata.builder("name", "Applicant Name", FilterDataType.TEXT).build(),
                FieldMetadata.builder("score", "Score", FilterDataType.NUMBER).build(),
                FieldMetadata.builder("createdAt", "Submitted At", FilterDataType.DATE_TIME).build()
        );
        List<SampleRow> rows = List.of(
                new SampleRow("1", "=CMD|'/C calc'!A0", new BigDecimal("92.5"), "APPROVED", Instant.parse("2026-12-15T10:00:00Z")),
                new SampleRow("2", "  +2+2", new BigDecimal("88"), "APPROVED", Instant.parse("2026-12-16T11:30:00Z"))
        );

        byte[] csvBytes = CsvExportWriter.write(cols, rows, (r, f) -> switch (f) {
            case "name" -> r.name();
            case "score" -> r.score();
            case "createdAt" -> r.createdAt();
            default -> "";
        }, ZoneId.of("UTC"));
        String csv = new String(csvBytes, StandardCharsets.UTF_8);
        assertTrue(csv.contains("'=CMD|'/C calc'!A0"));
        assertTrue(csv.contains("'  +2+2"));
        assertTrue(csv.contains("92.5"));

        byte[] xlsxBytes = XlsxExportWriter.write("Admissions", cols, rows, (r, f) -> switch (f) {
            case "name" -> r.name();
            case "score" -> r.score();
            case "createdAt" -> r.createdAt();
            default -> "";
        }, ZoneId.of("UTC"), Map.of("Digest", "abc123"));

        Map<String, String> entries = new HashMap<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(xlsxBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                entries.put(entry.getName(), new String(zis.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"));
        assertTrue(entries.containsKey("xl/worksheets/sheet2.xml"));
        assertTrue(entries.get("xl/worksheets/sheet1.xml").contains("&apos;=CMD|&apos;/C calc&apos;!A0"));
        assertTrue(entries.get("xl/worksheets/sheet1.xml").contains("<c r=\"B2\" t=\"n\"><v>92.5</v></c>"));

        byte[] pdfBytes = PdfExportWriter.write("Admissions Report", "Digest: abc123", cols, rows, (r, f) -> switch (f) {
            case "name" -> r.name();
            case "score" -> r.score();
            case "createdAt" -> r.createdAt();
            default -> "";
        }, ZoneId.of("UTC"));
        String pdf = new String(pdfBytes, StandardCharsets.ISO_8859_1);
        assertTrue(pdf.startsWith("%PDF-1.4"));
        assertTrue(pdf.contains("%%EOF"));
        assertTrue(pdf.contains("Total Records: 2"));
    }

    @Test
    void inMemoryEvaluatorMaintainsListingAndExportConsistency() {
        ResourceQuerySchema schema = new ResourceQuerySchema(
                "users", "Users", "createdAt", SortDirection.DESC, false,
                Set.of(ExportFormat.CSV, ExportFormat.XLSX),
                List.of(
                        FieldMetadata.builder("name", "Name", FilterDataType.TEXT).searchable(true).build(),
                        FieldMetadata.builder("status", "Status", FilterDataType.ENUM).enumValues(List.of("APPROVED", "DRAFT")).build(),
                        FieldMetadata.builder("createdAt", "Created", FilterDataType.DATE_TIME).dateRangeSupported(true).build()
                )
        );
        List<SampleRow> data = List.of(
                new SampleRow("1", "Semester Exam Alpha", new BigDecimal("10"), "APPROVED", Instant.parse("2026-12-05T10:00:00Z")),
                new SampleRow("2", "Semester Exam Beta", new BigDecimal("20"), "APPROVED", Instant.parse("2026-12-10T10:00:00Z")),
                new SampleRow("3", "Semester Exam Gamma", new BigDecimal("30"), "DRAFT", Instant.parse("2026-12-12T10:00:00Z")),
                new SampleRow("4", "Annual Quiz", new BigDecimal("40"), "APPROVED", Instant.parse("2026-12-15T10:00:00Z"))
        );

        UnifiedQueryRequest req = new UnifiedQueryRequest(
                new SearchCondition("Semester", null),
                List.of(new FilterCondition("status", FilterOperator.EQUALS, "APPROVED", null)),
                LogicalOperator.AND,
                new DateRangeCondition("createdAt", "2026-12-01", "2026-12-30", DateRangePreset.CUSTOM, "UTC"),
                new PaginationCondition(0, 1),
                null
        );
        ValidatedQuery vq = new UnifiedQueryValidator().validateQuery(req, schema, Set.of("ADMIN"), QueryFrameworkSettings.defaults());
        List<SampleRow> allFiltered = InMemoryUnifiedQueryEvaluator.filterAndSort(
                data,
                vq,
                (r, f) -> switch (f) {
                    case "name" -> r.name();
                    case "status" -> r.status();
                    case "createdAt" -> r.createdAt();
                    default -> null;
                },
                SampleRow::id
        );
        List<SampleRow> pageRows = InMemoryUnifiedQueryEvaluator.slicePage(allFiltered, vq.page(), vq.size());
        assertEquals(2, allFiltered.size());
        assertEquals(1, pageRows.size());
        assertEquals("2", allFiltered.get(0).id());
        assertEquals("1", allFiltered.get(1).id());
    }
}
