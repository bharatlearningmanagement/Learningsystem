package com.lms.exam.bean.response;

import java.util.List;

public record SettingsValidationResponse(boolean valid, List<String> errors) {
}
