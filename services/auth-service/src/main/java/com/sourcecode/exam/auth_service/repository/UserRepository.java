package com.sourcecode.exam.auth_service.repository;


import com.sourcecode.exam.auth_service.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmailHash(String emailHash);

    Optional<User> findByUsernameIgnoreCase(String username);

    List<User> findAllByRoleAndActiveTrue(com.sourcecode.exam.auth_service.entity.Role role);

    Optional<User> findByIdAndRoleAndActiveTrue(UUID id, com.sourcecode.exam.auth_service.entity.Role role);

    List<User> findAllByIdInAndRoleAndActiveTrue(Collection<UUID> ids, Role role);
}