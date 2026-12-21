package com.lms.exam.service.proctoring.admitcardverification;

import org.springframework.stereotype.Component;

/**
 * Default extractor: no OCR engine is wired into this application yet, so this
 * implementation honestly reports that extraction is unavailable rather than
 * fabricating field values. Replace with a real OCR-backed implementation (and keep
 * {@code extraction_status} semantics intact) when that capability is introduced.
 */
@Component
public class UnavailableAdmitCardFieldExtractor implements AdmitCardFieldExtractor {
    @Override
    public ExtractionResult extract(byte[] content, String contentType) {
        return ExtractionResult.unavailable();
    }
}
