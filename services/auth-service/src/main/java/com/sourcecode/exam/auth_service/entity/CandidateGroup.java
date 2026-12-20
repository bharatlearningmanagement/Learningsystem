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
@Table(name = "candidate_groups")
public class CandidateGroup {
    @Id
    private UUID id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private UUID organisationId;

    @Column(name = "group_name", nullable = false, length = 150)
    private String name;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "candidate_group_members", joinColumns = @JoinColumn(name = "group_id"))
    @Column(name = "user_id", nullable = false)
    private Set<UUID> memberIds = new HashSet<>();

    protected CandidateGroup() {
    }

    public static CandidateGroup create(UUID organisationId, UUID createdBy, String name) {
        CandidateGroup group = new CandidateGroup();
        group.id = UUID.randomUUID();
        group.organisationId = organisationId;
        group.createdBy = createdBy;
        group.name = name;
        return group;
    }

    public void replaceMembers(Set<UUID> memberIds) {
        this.memberIds.clear();
        this.memberIds.addAll(memberIds);
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrganisationId() {
        return organisationId;
    }

    public String getName() {
        return name;
    }

    public Set<UUID> getMemberIds() {
        return Set.copyOf(memberIds);
    }
}
