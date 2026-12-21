package com.lms.exam.service.questionbank;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.CandidateQuestionContentProvider;
import com.lms.exam.service.QuestionGrader;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.JsonNodeFactory;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class LocalQuestionBankAdapter {
    private final QuestionBankService questions;
    private final ObjectMapper objectMapper;

    public LocalQuestionBankAdapter(QuestionBankService questions, ObjectMapper objectMapper) {
        this.questions = questions;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public boolean publishable(UUID organisationId, UUID versionId) {
        if (!questions.exists(organisationId, versionId)) return false;
        var version = questions.get(organisationId, versionId);
        long correct = version.options().stream().filter(QuestionBankService.Option::correct).count();
        return version.status().equals("PUBLISHED") && version.options().size() >= 2 && correct > 0
                && (!version.questionType().equals("SINGLE_CHOICE") || correct == 1);
    }

    @Transactional(readOnly = true)
    public CandidateQuestionContentProvider.CandidateQuestion candidateView(UUID organisationId, UUID versionId) {
        var version = published(organisationId, versionId);
        var options = JsonNodeFactory.instance.arrayNode();
        version.options().forEach(option -> options.add(JsonNodeFactory.instance.objectNode()
                .put("id", option.id().toString()).put("text", option.text())));
        return new CandidateQuestionContentProvider.CandidateQuestion(versionId, version.questionType(),
                JsonNodeFactory.instance.textNode(version.text()), options);
    }

    @Transactional(readOnly = true)
    public List<QuestionGrader.GradeResult> grade(UUID organisationId, List<QuestionGrader.Answer> answers) {
        return answers.stream().map(answer -> {
            var version = published(organisationId, answer.questionVersionId());
            Set<UUID> correct = new HashSet<>();
            Set<UUID> available = new HashSet<>();
            version.options().forEach(option -> {
                available.add(option.id());
                if (option.correct()) correct.add(option.id());
            });
            Set<UUID> selected = parseAnswer(version.questionType(), answer.answer());
            if (!available.containsAll(selected)) throw ApiException.badRequest("Answer contains an invalid option");
            return new QuestionGrader.GradeResult(answer.questionVersionId(), selected.isEmpty()
                    ? java.math.BigDecimal.ZERO
                    : selected.equals(correct) ? answer.marks() : answer.negativeMarks().negate());
        }).toList();
    }

    private QuestionBankService.Version published(UUID organisationId, UUID versionId) {
        var version = questions.get(organisationId, versionId);
        if (!version.status().equals("PUBLISHED")) throw ApiException.conflict("Question version is not published");
        return version;
    }

    private Set<UUID> parseAnswer(String type, String answer) {
        Set<UUID> selected = new HashSet<>();
        if (answer == null || answer.isBlank()) return selected;
        try {
            if (type.equals("SINGLE_CHOICE")) {
                selected.add(UUID.fromString(answer));
            } else {
                JsonNode array = objectMapper.readTree(answer);
                if (array == null || !array.isArray()) throw ApiException.badRequest("Expected an array of option IDs");
                for (JsonNode value : array) {
                    if (!value.isTextual() || !selected.add(UUID.fromString(value.asText()))) {
                        throw ApiException.badRequest("Invalid or duplicate option ID");
                    }
                }
            }
        } catch (IllegalArgumentException | tools.jackson.core.JacksonException exception) {
            throw ApiException.badRequest("Invalid choice answer");
        }
        return selected;
    }
}
