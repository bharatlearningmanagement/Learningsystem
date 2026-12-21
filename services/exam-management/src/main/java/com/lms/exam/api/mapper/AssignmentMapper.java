package com.lms.exam.api.mapper;

import com.lms.exam.entity.ExamAssignment;
import com.lms.exam.bean.response.AssignmentResponse;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface AssignmentMapper {
    AssignmentResponse toResponse(ExamAssignment assignment);
}
