package com.lms.exam.role.service;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DepartmentServiceLikeEscapeTest {

    @Test
    void listDepartmentsEscapesLikeWildcardsAndUsesBackslashEscape() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        DepartmentService service = new DepartmentService(jdbc);
        UUID orgId = UUID.randomUUID();

        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        service.listDepartments(orgId, null, null, "100%_CS\\Dept", 0, 20);

        ArgumentCaptor<String> countSql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> countParams = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForObject(countSql.capture(), eq(Long.class), countParams.capture());

        assertThat(countSql.getValue())
                .contains("lower(d.code) LIKE ? ESCAPE '\\'")
                .contains("lower(d.name) LIKE ? ESCAPE '\\'");
        assertThat(countParams.getValue())
                .containsExactly(orgId, "%100\\%\\_cs\\\\dept%", "%100\\%\\_cs\\\\dept%");
    }
}
