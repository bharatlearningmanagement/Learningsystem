package com.lms.exam.lms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "lms_announcements")
@Getter @Setter @NoArgsConstructor
public class LmsAnnouncement {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "university_id", nullable = false)
    private UUID universityId;

    @Column(name = "scope_type", nullable = false, length = 24)
    private String scopeType = "UNIVERSITY";

    @Column(name = "programme_structure_id")
    private UUID programmeStructureId;

    @Column(name = "semester_id")
    private UUID semesterId;

    @Column(name = "subject_id")
    private UUID subjectId;

    @Column(nullable = false, length = 240)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String body;

    @Column(nullable = false, length = 16)
    private String priority = "NORMAL";

    @Column(nullable = false)
    private boolean pinned;

    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";

    @Column(name = "publish_at", nullable = false)
    private Instant publishAt = Instant.now();

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "updated_by", nullable = false)
    private UUID updatedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Version
    private long version;
}
