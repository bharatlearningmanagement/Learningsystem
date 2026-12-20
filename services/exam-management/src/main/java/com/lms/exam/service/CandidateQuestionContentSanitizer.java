package com.lms.exam.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import java.util.Locale;
import java.util.Set;

public final class CandidateQuestionContentSanitizer {
    private static final Set<String> SENSITIVE_FIELDS = Set.of(
            "answer", "answers", "answerkey", "correctanswer", "correctanswers",
            "correctoption", "correctoptions", "iscorrect", "iscorrectanswer",
            "solution", "explanation", "answerexplanation");

    private CandidateQuestionContentSanitizer() {
    }

    public static JsonNode sanitize(JsonNode node) {
        if (node == null || node.isNull()) return node;
        if (node.isObject()) {
            ObjectNode safe = JsonNodeFactory.instance.objectNode();
            node.properties().forEach(field -> {
                String name = field.getKey().replaceAll("[^A-Za-z]", "").toLowerCase(Locale.ROOT);
                if (!SENSITIVE_FIELDS.contains(name)
                        && !name.startsWith("answerkey")
                        && !name.startsWith("correct")
                        && !name.startsWith("iscorrect")) {
                    safe.set(field.getKey(), sanitize(field.getValue()));
                }
            });
            return safe;
        }
        if (node.isArray()) {
            var safe = JsonNodeFactory.instance.arrayNode();
            node.forEach(value -> safe.add(sanitize(value)));
            return safe;
        }
        return node.deepCopy();
    }
}
