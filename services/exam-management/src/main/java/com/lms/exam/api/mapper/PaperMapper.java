package com.lms.exam.api.mapper;

import com.lms.exam.service.PaperService;
import com.lms.exam.entity.ExamPaperItem;
import com.lms.exam.entity.ExamPaperSnapshot;
import com.lms.exam.bean.request.PaperItemRequest;
import com.lms.exam.bean.response.PaperItemResponse;
import com.lms.exam.bean.response.PaperSnapshotResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface PaperMapper {
    @Mapping(target = "version", source = "versionNo")
    PaperSnapshotResponse toResponse(ExamPaperSnapshot snapshot);

    @Mapping(target = "sequence", source = "questionSequence")
    PaperItemResponse toResponse(ExamPaperItem item);

    PaperService.PaperItemCommand toCommand(PaperItemRequest request);
}
