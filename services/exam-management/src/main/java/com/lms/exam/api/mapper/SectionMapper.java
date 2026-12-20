package com.lms.exam.api.mapper;

import com.lms.exam.service.SectionService;
import com.lms.exam.entity.ExamSection;
import com.lms.exam.api.request.SectionRequest;
import com.lms.exam.api.response.SectionResponse;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface SectionMapper {
    SectionResponse toResponse(ExamSection section);
    SectionService.SectionCommand toCommand(SectionRequest request);
}
