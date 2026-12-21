package com.lms.exam.service;

import com.lms.exam.entity.ExamPaperItem;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class CandidatePaperOrderTest {
    @Test
    void shufflesDeterministicallyWithoutChangingTheOriginalOrder() {
        List<ExamPaperItem> items = new ArrayList<>();
        for (int i = 0; i < 9; i++) items.add(mock(ExamPaperItem.class));
        List<ExamPaperItem> original = List.copyOf(items);
        UUID attempt = new UUID(0, 1);
        UUID section = new UUID(0, 2);

        List<ExamPaperItem> shuffled = CandidatePaperOrder.section(items, attempt, section, true);
        assertThat(shuffled).isEqualTo(CandidatePaperOrder.section(items, attempt, section, true));
        assertThat(shuffled).isNotEqualTo(original).containsExactlyInAnyOrderElementsOf(original);
        assertThat(items).isEqualTo(original);
        assertThat(CandidatePaperOrder.section(items, attempt, section, false)).isEqualTo(original);
    }
}
