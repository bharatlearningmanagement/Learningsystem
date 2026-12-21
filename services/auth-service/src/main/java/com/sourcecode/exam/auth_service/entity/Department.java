package com.sourcecode.exam.auth_service.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "departments")
public class Department {
    @Id
    private UUID id;
    @Column(name = "organisation_id", nullable = false, updatable = false)
    private UUID organisationId;
    @Column(nullable = false, length = 150)
    private String name;
    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "department_members", joinColumns = @JoinColumn(name = "department_id"))
    @Column(name = "user_id", nullable = false)
    private Set<UUID> members = new HashSet<>();

    protected Department() {}

    public static Department create(UUID organisationId, UUID createdBy, String name) {
        Department department = new Department();
        department.id = UUID.randomUUID();
        department.organisationId = organisationId;
        department.createdBy = createdBy;
        department.name = name;
        return department;
    }

    public void addMember(UUID userId) { members.add(userId); }
    public void removeMember(UUID userId) { members.remove(userId); }
    public UUID getId() { return id; }
    public String getName() { return name; }
    public Set<UUID> getMembers() { return Set.copyOf(members); }
}
