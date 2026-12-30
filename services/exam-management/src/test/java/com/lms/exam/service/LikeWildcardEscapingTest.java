package com.lms.exam.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.exam.entity.Examination;
import com.lms.exam.repository.ExamAttemptRepository;
import com.lms.exam.repository.ExamAuditLogRepository;
import com.lms.exam.repository.ExamCategoryRepository;
import com.lms.exam.repository.ExamSettingsRepository;
import com.lms.exam.repository.ExamStatusHistoryRepository;
import com.lms.exam.repository.ExaminationRepository;
import com.lms.exam.repository.OutboxEventRepository;
import com.lms.exam.service.academic.AcademicMasterServiceImpl;
import com.lms.exam.service.academic.SubjectMasterServiceImpl;
import com.lms.exam.service.academic.UniversityMasterServiceImpl;
import com.lms.exam.service.impl.ExaminationServiceImpl;
import com.lms.exam.tenantmanagement.service.SubscriptionService;
import com.lms.exam.tenantmanagement.service.TenantManagementService;
import com.lms.exam.tenantmanagement.service.UserUniversityAssignmentService;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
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

class LikeWildcardEscapingTest {

    private static final String RAW_QUERY = "A%B_C\\D";
    private static final String EXPECTED_PATTERN = "%a\\%b\\_c\\\\d%";

    @Test
    void tenantManagementEscapesLikeWildcards() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        TenantManagementService service = new TenantManagementService(
                jdbc, new ObjectMapper(), mock(SubscriptionService.class), mock(UserUniversityAssignmentService.class));

        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        service.listTenants(null, RAW_QUERY);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> params = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), params.capture());

        assertThat(sql.getValue())
                .contains("lower(u.name) LIKE ? ESCAPE '\\'")
                .contains("lower(u.code) LIKE ? ESCAPE '\\'")
                .contains("lower(u.tenant_key) LIKE ? ESCAPE '\\'");
        assertThat(params.getValue())
                .containsExactly(EXPECTED_PATTERN, EXPECTED_PATTERN, EXPECTED_PATTERN);
    }

    @Test
    void academicMasterEscapesLikeWildcards() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        AcademicMasterServiceImpl service = new AcademicMasterServiceImpl(jdbc, new ObjectMapper());
        UUID orgId = UUID.randomUUID();

        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        service.listDepartments(orgId, null, null, RAW_QUERY, 0, 20);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> params = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForObject(sql.capture(), eq(Long.class), params.capture());

        assertThat(sql.getValue())
                .contains("lower(d.code) LIKE ? ESCAPE '\\'")
                .contains("lower(d.name) LIKE ? ESCAPE '\\'");
        assertThat(params.getValue())
                .containsExactly(orgId, EXPECTED_PATTERN, EXPECTED_PATTERN);
    }

    @Test
    void subjectMasterEscapesLikeWildcards() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        SubjectMasterServiceImpl service = new SubjectMasterServiceImpl(jdbc, new ObjectMapper());
        UUID orgId = UUID.randomUUID();

        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        service.listSubjects(orgId, null, null, null, RAW_QUERY, 0, 20);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> params = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForObject(sql.capture(), eq(Long.class), params.capture());

        assertThat(sql.getValue())
                .contains("lower(s.subject_code) LIKE ? ESCAPE '\\'")
                .contains("lower(s.subject_name) LIKE ? ESCAPE '\\'");
        assertThat(params.getValue())
                .containsExactly(orgId, EXPECTED_PATTERN, EXPECTED_PATTERN);
    }

    @Test
    void universityMasterEscapesLikeWildcards() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UniversityMasterServiceImpl service = new UniversityMasterServiceImpl(jdbc, new ObjectMapper());
        UUID orgId = UUID.randomUUID();

        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        service.list(orgId, null, RAW_QUERY, 0, 20);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> params = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForObject(sql.capture(), eq(Long.class), params.capture());

        assertThat(sql.getValue())
                .contains("lower(code) LIKE ? ESCAPE '\\'")
                .contains("lower(name) LIKE ? ESCAPE '\\'")
                .contains("lower(COALESCE(short_name, '')) LIKE ? ESCAPE '\\'");
        assertThat(params.getValue())
                .containsExactly(orgId, EXPECTED_PATTERN, EXPECTED_PATTERN, EXPECTED_PATTERN);
    }

    @Test
    @SuppressWarnings("unchecked")
    void examinationServiceUsesEscapedLikeAndEscapeChar() {
        ExaminationRepository exams = mock(ExaminationRepository.class);
        ExaminationServiceImpl service = new ExaminationServiceImpl(
                exams,
                mock(ExamCategoryRepository.class),
                mock(ExamStatusHistoryRepository.class),
                mock(ExamSettingsRepository.class),
                mock(ExamAuditLogRepository.class),
                mock(OutboxEventRepository.class),
                new ObjectMapper(),
                mock(ExamAttemptRepository.class),
                mock(ExamLifecyclePolicy.class),
                mock(ExamAccessPolicy.class),
                mock(WorkflowNotificationService.class));

        when(exams.findAll(any(Specification.class), any(PageRequest.class))).thenReturn(Page.empty());

        service.search(UUID.randomUUID(), UUID.randomUUID(), true, null, null, null, null, RAW_QUERY, PageRequest.of(0, 10));

        ArgumentCaptor<Specification<Examination>> specCaptor = ArgumentCaptor.forClass(Specification.class);
        verify(exams).findAll(specCaptor.capture(), any(PageRequest.class));

        Root<Examination> root = mock(Root.class);
        CriteriaQuery<?> criteria = mock(CriteriaQuery.class);
        CriteriaBuilder builder = mock(CriteriaBuilder.class);
        Path<Object> namePath = mock(Path.class);
        Path<Object> codePath = mock(Path.class);
        Expression<String> lowerName = mock(Expression.class);
        Expression<String> lowerCode = mock(Expression.class);
        Predicate nameLike = mock(Predicate.class);
        Predicate codeLike = mock(Predicate.class);
        Predicate orgEq = mock(Predicate.class);
        Predicate orPred = mock(Predicate.class);

        when(root.get("name")).thenReturn(namePath);
        when(root.get("code")).thenReturn(codePath);
        when(root.get("organisationId")).thenReturn(mock(Path.class));
        when(builder.equal(any(), any())).thenReturn(orgEq);
        when(builder.lower(any())).thenReturn(lowerName, lowerCode);
        when(builder.like(eq(lowerName), eq(EXPECTED_PATTERN), eq('\\'))).thenReturn(nameLike);
        when(builder.like(eq(lowerCode), eq(EXPECTED_PATTERN), eq('\\'))).thenReturn(codeLike);
        when(builder.or(nameLike, codeLike)).thenReturn(orPred);
        when(builder.and(any(Predicate.class), any(Predicate.class))).thenReturn(orPred);

        specCaptor.getValue().toPredicate(root, criteria, builder);

        verify(builder).like(lowerName, EXPECTED_PATTERN, '\\');
        verify(builder).like(lowerCode, EXPECTED_PATTERN, '\\');
    }
}
