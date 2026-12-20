package com.lms.exam.service;

import com.lms.exam.entity.ExamCategory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.UUID;

public interface CategoryService {
    ExamCategory create(String code, String name, String description, UUID actorId);
    ExamCategory get(UUID categoryId);
    ExamCategory update(UUID categoryId, String code, String name, String description, UUID actorId);
    void deactivate(UUID categoryId, UUID actorId);
    Page<ExamCategory> list(Pageable pageable);
}
