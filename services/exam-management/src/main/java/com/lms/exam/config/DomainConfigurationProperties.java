package com.lms.exam.config;

import com.lms.exam.application.ApiException;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Strongly typed property-driven registry bound from {@code classpath:configuration.properties}.
 * Replaces hardcoded Java enums across {@code com.lms.exam.domain.*}.
 */
@Component
@Validated
@ConfigurationProperties(prefix = "domain.config")
public class DomainConfigurationProperties {

    public static final String ASSIGNMENT_STATUS = "assignment-status";
    public static final String ATTEMPT_STATUS = "attempt-status";
    public static final String EXAM_MODE = "exam-mode";
    public static final String EXAM_STATUS = "exam-status";
    public static final String EXAM_TYPE = "exam-type";
    public static final String GRADING_STATUS = "grading-status";
    public static final String LATE_ENTRY_POLICY = "late-entry-policy";
    public static final String PAPER_SNAPSHOT_STATUS = "paper-snapshot-status";
    public static final String PROCTOR_EVENT_TYPE = "proctor-event-type";
    public static final String QUESTION_DIFFICULTY = "question-difficulty";
    public static final String RESULT_VISIBILITY = "result-visibility";
    public static final String SCHEDULE_STATUS = "schedule-status";
    public static final String SECTION_SELECTION_MODE = "section-selection-mode";
    public static final String SESSION_RECOVERY_POLICY = "session-recovery-policy";
    public static final String ACADEMIC_PATTERN = "academic-pattern";
    public static final String ACADEMIC_STATUS = "academic-status";
    public static final String DEGREE_LEVEL = "degree-level";
    public static final String STUDENT_ENROLMENT_STATUS = "student-enrolment-status";
    public static final String SUBJECT_TYPE = "subject-type";
    public static final String UNIVERSITY_STATUS = "university-status";
    public static final String UNIVERSITY_TYPE = "university-type";
    public static final String TENANT_ASSIGNMENT_STATUS = "tenant-assignment-status";
    public static final String TENANT_STATUS = "tenant-status";
    public static final String ROLE_SCOPE_LEVEL = "role-scope-level";
    public static final String SUBSCRIPTION_PLAN_CODE = "subscription-plan-code";
    public static final String PRE_EXAM_STATUS = "pre-exam-status";
    public static final String EVIDENCE_TYPE = "evidence-type";
    public static final String QUESTION_TYPE = "question-type";
    public static final String DEPARTMENT_TYPE = "department-type";
    public static final String DEPARTMENT_STATUS = "department-status";

    private static volatile DomainConfigurationProperties instance;

    @NotEmpty(message = "domain.config.values must not be empty")
    private Map<String, List<String>> values = new LinkedHashMap<>();

    private Map<String, String> defaults = new LinkedHashMap<>();

    @NotEmpty(message = "domain.config.exam-transitions must not be empty")
    private Map<String, List<String>> examTransitions = new LinkedHashMap<>();

    private Map<String, Integer> roleScopeRanks = new LinkedHashMap<>();

    public DomainConfigurationProperties() {
        instance = this;
    }

    public static DomainConfigurationProperties current() {
        DomainConfigurationProperties active = instance;
        if (active != null && !active.values.isEmpty()) {
            return active;
        }
        synchronized (DomainConfigurationProperties.class) {
            if (instance == null || instance.values.isEmpty()) {
                instance = loadFromClasspath();
            }
            return instance;
        }
    }

    private static DomainConfigurationProperties loadFromClasspath() {
        DomainConfigurationProperties cfg = new DomainConfigurationProperties();
        Properties props = new Properties();
        try (InputStream in = DomainConfigurationProperties.class.getClassLoader()
                .getResourceAsStream("configuration.properties")) {
            if (in == null) {
                throw new IllegalStateException("Missing configuration.properties on classpath");
            }
            props.load(in);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to load configuration.properties", ex);
        }
        for (String name : props.stringPropertyNames()) {
            String raw = props.getProperty(name, "").trim();
            if (name.startsWith("domain.config.values.")) {
                String key = name.substring("domain.config.values.".length());
                cfg.values.put(key, splitCsv(raw));
            } else if (name.startsWith("domain.config.defaults.")) {
                String key = name.substring("domain.config.defaults.".length());
                cfg.defaults.put(key, raw.toUpperCase(Locale.ROOT));
            } else if (name.startsWith("domain.config.exam-transitions.")) {
                String key = name.substring("domain.config.exam-transitions.".length()).toUpperCase(Locale.ROOT);
                cfg.examTransitions.put(key, splitCsv(raw));
            } else if (name.startsWith("domain.config.role-scope-ranks.")) {
                String key = name.substring("domain.config.role-scope-ranks.".length()).toUpperCase(Locale.ROOT);
                cfg.roleScopeRanks.put(key, Integer.parseInt(raw));
            }
        }
        return cfg;
    }

    private static List<String> splitCsv(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(s -> s.toUpperCase(Locale.ROOT))
                .toList();
    }

    public Map<String, List<String>> getValues() {
        return values;
    }

    public void setValues(Map<String, List<String>> values) {
        this.values = values == null ? new LinkedHashMap<>() : new LinkedHashMap<>(values);
        instance = this;
    }

    public Map<String, String> getDefaults() {
        return defaults;
    }

    public void setDefaults(Map<String, String> defaults) {
        this.defaults = defaults == null ? new LinkedHashMap<>() : new LinkedHashMap<>(defaults);
        instance = this;
    }

    public Map<String, List<String>> getExamTransitions() {
        return examTransitions;
    }

    public void setExamTransitions(Map<String, List<String>> examTransitions) {
        this.examTransitions = examTransitions == null ? new LinkedHashMap<>() : new LinkedHashMap<>(examTransitions);
        instance = this;
    }

    public Map<String, Integer> getRoleScopeRanks() {
        return roleScopeRanks;
    }

    public void setRoleScopeRanks(Map<String, Integer> roleScopeRanks) {
        this.roleScopeRanks = roleScopeRanks == null ? new LinkedHashMap<>() : new LinkedHashMap<>(roleScopeRanks);
        instance = this;
    }

    public int roleScopeRank(String scopeLevel) {
        String normalized = requireValid(ROLE_SCOPE_LEVEL, scopeLevel);
        Integer rank = roleScopeRanks.get(normalized);
        if (rank == null) {
            throw new IllegalStateException("No role scope rank configured for: " + normalized);
        }
        return rank;
    }

    public boolean canManageScope(String actorScope, String targetScope) {
        return roleScopeRank(actorScope) <= roleScopeRank(targetScope);
    }

    public Set<String> allowedValues(String key) {
        List<String> list = values.get(key);
        if (list == null || list.isEmpty()) {
            return Set.of();
        }
        return list.stream()
                .map(s -> s.trim().toUpperCase(Locale.ROOT))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public String defaultValue(String key) {
        String value = defaults.get(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("No default configured in configuration.properties for key: " + key);
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }

    public boolean isValid(String key, String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        return allowedValues(key).contains(value.trim().toUpperCase(Locale.ROOT));
    }

    public String requireValid(String key, String value) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("Invalid " + key + ": value is required. Allowed: " + allowedValues(key));
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        Set<String> allowed = allowedValues(key);
        if (!allowed.contains(normalized)) {
            throw ApiException.badRequest("Invalid " + key + " '" + value + "'. Allowed: " + allowed);
        }
        return normalized;
    }

    public String validateOptional(String key, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return requireValid(key, value);
    }

    public boolean isValidExamTransition(String current, String target) {
        if (current == null || target == null) {
            return false;
        }
        String from = current.trim().toUpperCase(Locale.ROOT);
        String to = target.trim().toUpperCase(Locale.ROOT);
        List<String> targets = examTransitions.get(from);
        if (targets == null) {
            return false;
        }
        return targets.stream().anyMatch(t -> t.trim().equalsIgnoreCase(to));
    }
}
