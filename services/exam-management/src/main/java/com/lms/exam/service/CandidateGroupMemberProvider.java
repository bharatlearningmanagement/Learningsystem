package com.lms.exam.service;

import java.util.List;
import java.util.UUID;

public interface CandidateGroupMemberProvider {
    List<UUID> members(UUID groupId, String accessToken);
}
