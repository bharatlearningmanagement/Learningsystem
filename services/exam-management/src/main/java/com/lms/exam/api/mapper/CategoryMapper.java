package com.lms.exam.api.mapper;

import com.lms.exam.entity.ExamCategory;
import com.lms.exam.api.response.CategoryResponse;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface CategoryMapper {
    CategoryResponse toResponse(ExamCategory category);
}
