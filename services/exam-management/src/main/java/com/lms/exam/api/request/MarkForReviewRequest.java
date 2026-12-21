package com.lms.exam.api.request;

import jakarta.validation.constraints.NotNull;

public record MarkForReviewRequest(@NotNull Boolean marked) {
}
