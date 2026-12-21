package com.lms.exam.bean.request;

import jakarta.validation.constraints.NotNull;

public record MarkForReviewRequest(@NotNull Boolean marked) {
}
