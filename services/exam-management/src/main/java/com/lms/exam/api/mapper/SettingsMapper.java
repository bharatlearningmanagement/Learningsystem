package com.lms.exam.api.mapper;

import com.lms.exam.service.SettingsService;
import com.lms.exam.entity.ExamSettings;
import com.lms.exam.api.request.SettingsRequest;
import com.lms.exam.api.response.SettingsResponse;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface SettingsMapper {
    SettingsResponse toResponse(ExamSettings settings);
    SettingsService.SettingsCommand toCommand(SettingsRequest request);
}
