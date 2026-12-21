package com.lms.exam.bean.response;

import java.util.List;

public record PaperValidationResponse(boolean valid, List<String> errors) {
}
