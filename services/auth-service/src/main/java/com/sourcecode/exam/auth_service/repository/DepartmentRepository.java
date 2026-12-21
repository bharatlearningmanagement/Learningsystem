package com.sourcecode.exam.auth_service.repository;

import com.sourcecode.exam.auth_service.entity.Department;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DepartmentRepository extends JpaRepository<Department, UUID> {
    List<Department> findByOrganisationIdOrderByNameAsc(UUID organisationId);
    boolean existsByOrganisationIdAndNameIgnoreCase(UUID organisationId, String name);
    Optional<Department> findByIdAndOrganisationId(UUID id, UUID organisationId);

    @Query("select d from Department d join d.members m where d.organisationId = :organisationId and m = :userId order by d.name")
    List<Department> findMemberships(@Param("organisationId") UUID organisationId, @Param("userId") UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Department d where d.id = :id and d.organisationId = :organisationId")
    Optional<Department> findLocked(@Param("id") UUID id, @Param("organisationId") UUID organisationId);
}
