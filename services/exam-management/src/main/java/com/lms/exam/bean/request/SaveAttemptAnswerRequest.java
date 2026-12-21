package com.lms.exam.bean.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SaveAttemptAnswerRequest(@NotBlank @Size(max = 10_000) String answer) {
}
