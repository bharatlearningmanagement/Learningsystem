package com.lms.exam.service;

import com.lms.exam.domain.QuestionDifficulty;

import java.util.List;
import java.util.UUID;

public interface QuestionBankQuestionProvider {
    List<Question> search(UUID organisationId, Filter filter, String accessToken);

    record Filter(QuestionDifficulty difficulty, UUID categoryId, String questionType, int size) {
    }

    record Question(UUID questionVersionId, QuestionDifficulty difficulty, String questionType, String text) {
    }
}
