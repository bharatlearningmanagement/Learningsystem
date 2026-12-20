package com.lms.exam.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lms.exam.application.ApiException;
import com.lms.exam.entity.ExamAuditLog;
import com.lms.exam.entity.ExamCategory;
import com.lms.exam.repository.ExamAuditLogRepository;
import com.lms.exam.repository.ExamCategoryRepository;
import com.lms.exam.service.CategoryService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional
public class CategoryServiceImpl implements CategoryService {
    private final ExamCategoryRepository categories;
    private final ExamAuditLogRepository auditLogs;
    private final ObjectMapper objectMapper;

    public CategoryServiceImpl(
            ExamCategoryRepository categories, ExamAuditLogRepository auditLogs, ObjectMapper objectMapper) {
        this.categories = categories;
        this.auditLogs = auditLogs;
        this.objectMapper = objectMapper;
    }

    @Override
    public ExamCategory create(String code, String name, String description, UUID actorId) {
        try {
            ExamCategory saved = categories.saveAndFlush(ExamCategory.create(code.trim(), name.trim(), description));
            auditLogs.save(ExamAuditLog.create(null, "EXAM_CATEGORY_CREATED", actorId,
                    null, categoryValues(saved), null));
            return saved;
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("An examination category with this code already exists");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public ExamCategory get(UUID categoryId) {
        return categories.findById(categoryId)
                .orElseThrow(() -> ApiException.notFound("Examination category"));
    }

    @Override
    public ExamCategory update(UUID categoryId, String code, String name, String description, UUID actorId) {
        ExamCategory category = get(categoryId);
        ObjectNode oldValues = categoryValues(category);
        category.update(code.trim(), name.trim(), description);
        try {
            ExamCategory saved = categories.saveAndFlush(category);
            auditLogs.save(ExamAuditLog.create(null, "EXAM_CATEGORY_UPDATED", actorId,
                    oldValues, categoryValues(saved), null));
            return saved;
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("An examination category with this code already exists");
        }
    }

    @Override
    public void deactivate(UUID categoryId, UUID actorId) {
        ExamCategory category = get(categoryId);
        ObjectNode oldValues = categoryValues(category);
        category.deactivate();
        auditLogs.save(ExamAuditLog.create(null, "EXAM_CATEGORY_DEACTIVATED", actorId,
                oldValues, categoryValues(category), null));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ExamCategory> list(Pageable pageable) {
        return categories.findByActiveTrueOrderByNameAsc(pageable);
    }

    private ObjectNode categoryValues(ExamCategory category) {
        ObjectNode values = objectMapper.createObjectNode()
                .put("categoryId", category.getId().toString())
                .put("code", category.getCode())
                .put("name", category.getName())
                .put("active", category.isActive());
        if (category.getDescription() != null) values.put("description", category.getDescription());
        return values;
    }
}
