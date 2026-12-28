package com.lms.exam.service;

import java.util.List;
import java.util.UUID;

public interface QuestionBankQuestionProvider {
    List<Question> search(UUID organisationId, Filter filter, String accessToken);

    record Filter(String difficulty, UUID categoryId, String questionType, int size) {
    }

    record Question(UUID questionVersionId, String difficulty, String questionType, String text) {
    }
}
