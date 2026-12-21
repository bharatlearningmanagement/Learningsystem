package com.lms.exam.bean.request;

import jakarta.validation.constraints.Size;

public record CancelAssignmentRequest(@Size(max = 1000) String reason) {
}
