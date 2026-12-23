package com.lms.exam.service;

import java.util.UUID;

@FunctionalInterface
public interface QuestionPublicationVerifier {
    boolean isPublishableWithAnswerKey(UUID organisationId, UUID questionVersionId);
}
