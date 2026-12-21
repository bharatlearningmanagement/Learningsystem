package com.lms.exam.api.mapper;

import com.lms.exam.service.ExaminationService;
import com.lms.exam.entity.Examination;
import com.lms.exam.bean.request.CreateExamRequest;
import com.lms.exam.bean.request.UpdateExamRequest;
import com.lms.exam.bean.response.ExamResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface ExaminationMapper {
    @Mapping(target = "categoryId", source = "category.id")
    ExamResponse toResponse(Examination examination);

    ExaminationService.CreateExamCommand toCreateCommand(CreateExamRequest request);

    ExaminationService.UpdateExamCommand toUpdateCommand(UpdateExamRequest request);
}
