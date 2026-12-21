package com.lms.exam.bean.request.questionbank;

import com.lms.exam.domain.QuestionDifficulty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public final class QuestionRequests {
    private QuestionRequests() {}

    public record OptionRequest(@NotBlank @Size(max = 4000) String text, boolean correct) {}
    public record QuestionRequest(UUID subjectId, @Size(max = 150) String subjectName,
            @NotNull QuestionDifficulty difficulty,
            @NotBlank String questionType, @NotBlank @Size(max = 20000) String text,
            @NotNull @Size(min = 2, max = 20) List<@NotNull @Valid OptionRequest> options) {}
}
