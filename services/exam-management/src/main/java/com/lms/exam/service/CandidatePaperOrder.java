package com.lms.exam.service;

import com.lms.exam.entity.ExamPaperItem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;

public final class CandidatePaperOrder {
    private CandidatePaperOrder() {
    }

    public static List<ExamPaperItem> section(
            List<ExamPaperItem> items, UUID attemptId, UUID sectionId, boolean shuffle) {
        List<ExamPaperItem> ordered = new ArrayList<>(items);
        if (shuffle) Collections.shuffle(ordered, new Random(seed(attemptId, sectionId)));
        return ordered;
    }

    public static long seed(UUID attemptId, UUID itemId) {
        return attemptId.getMostSignificantBits() ^ attemptId.getLeastSignificantBits()
                ^ itemId.getMostSignificantBits() ^ itemId.getLeastSignificantBits();
    }
}
