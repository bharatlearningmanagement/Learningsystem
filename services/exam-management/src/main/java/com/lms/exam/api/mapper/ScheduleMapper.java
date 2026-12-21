package com.lms.exam.api.mapper;

import com.lms.exam.service.ScheduleService;
import com.lms.exam.entity.ExamSchedule;
import com.lms.exam.bean.request.ScheduleRequest;
import com.lms.exam.bean.response.ScheduleResponse;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface ScheduleMapper {
    ScheduleResponse toResponse(ExamSchedule schedule);
    ScheduleService.ScheduleCommand toCommand(ScheduleRequest request);
}
