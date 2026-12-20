package com.lms.exam.service;

import java.util.UUID;

public interface QuestionPublicationVerifier {
    boolean isPublishableWithAnswerKey(UUID questionVersionId);
}
