package com.lms.exam.service.impl;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.CategoryService;
import com.lms.exam.entity.ExamCategory;
import com.lms.exam.repository.ExamCategoryRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CategoryServiceImpl implements CategoryService {
    private final ExamCategoryRepository categories;

    public CategoryServiceImpl(ExamCategoryRepository categories) {
        this.categories = categories;
    }

    @Override
    public ExamCategory create(String code, String name, String description) {
        try {
            return categories.saveAndFlush(ExamCategory.create(code.trim(), name.trim(), description));
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("An examination category with this code already exists");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ExamCategory> list(Pageable pageable) {
        return categories.findByActiveTrueOrderByNameAsc(pageable);
    }
}
