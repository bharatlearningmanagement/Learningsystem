package com.lms.exam.service;

import com.lms.exam.entity.ExamCategory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface CategoryService {
    ExamCategory create(String code, String name, String description);
    Page<ExamCategory> list(Pageable pageable);
}
