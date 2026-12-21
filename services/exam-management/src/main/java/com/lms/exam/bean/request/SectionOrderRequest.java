package com.lms.exam.bean.request;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;
import java.util.UUID;

public record SectionOrderRequest(@NotEmpty List<UUID> sectionIds) {
}
