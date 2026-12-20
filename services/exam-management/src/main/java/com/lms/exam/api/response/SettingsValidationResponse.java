package com.lms.exam.api.response;

import java.util.List;

public record SettingsValidationResponse(boolean valid, List<String> errors) {
}
