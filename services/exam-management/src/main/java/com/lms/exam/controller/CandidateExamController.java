package com.lms.exam.controller;

import com.lms.exam.api.response.CandidateExamResponse;
import com.lms.exam.application.ActorContext;
import com.lms.exam.service.CandidateExamService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/candidate/exams")
@PreAuthorize("hasRole('CANDIDATE')")
public class CandidateExamController {
    private final CandidateExamService service;
    private final ActorContext actorContext;

    public CandidateExamController(CandidateExamService service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    @GetMapping
    public List<CandidateExamResponse> listAssignedExams(JwtAuthenticationToken authentication) {
        return service.listAssignedExams(actorContext.userId(authentication));
    }
}
