package com.lms.exam.api.response;

import java.util.List;

public record PaperValidationResponse(boolean valid, List<String> errors) {
}
