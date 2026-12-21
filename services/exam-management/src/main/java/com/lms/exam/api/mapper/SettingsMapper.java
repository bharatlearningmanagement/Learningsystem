package com.lms.exam.api.mapper;

import com.lms.exam.service.SettingsService;
import com.lms.exam.entity.ExamSettings;
import com.lms.exam.bean.request.SettingsRequest;
import com.lms.exam.bean.response.SettingsResponse;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface SettingsMapper {
    SettingsResponse toResponse(ExamSettings settings);
    SettingsService.SettingsCommand toCommand(SettingsRequest request);
}
