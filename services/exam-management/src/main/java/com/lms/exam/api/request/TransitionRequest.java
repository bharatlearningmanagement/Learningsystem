package com.lms.exam.api.request;

import jakarta.validation.constraints.Size;

public record TransitionRequest(@Size(max = 1000) String reason) {
}
