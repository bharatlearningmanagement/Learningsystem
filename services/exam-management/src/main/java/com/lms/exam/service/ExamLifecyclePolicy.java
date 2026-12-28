package com.lms.exam.service;

import com.lms.exam.application.ApiException;
import com.lms.exam.config.DomainConfigurationProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class ExamLifecyclePolicy {
    private final DomainConfigurationProperties config;

    public ExamLifecyclePolicy() {
        this(DomainConfigurationProperties.current());
    }

    @Autowired
    public ExamLifecyclePolicy(DomainConfigurationProperties config) {
        this.config = config;
    }

    public void validate(String current, String target) {
        String from = config.requireValid(DomainConfigurationProperties.EXAM_STATUS, current);
        String to = config.requireValid(DomainConfigurationProperties.EXAM_STATUS, target);
        if (!config.isValidExamTransition(from, to)) {
            throw ApiException.conflict("Invalid examination transition: " + from + " -> " + to);
        }
    }
}
