package com.lms.exam.lms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "lms_content")
@Getter @Setter @NoArgsConstructor
public class LmsContent {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "university_id", nullable = false)
    private UUID universityId;

    @Column(name = "programme_structure_id", nullable = false)
    private UUID programmeStructureId;

    @Column(name = "semester_id", nullable = false)
    private UUID semesterId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "unit_number", nullable = false)
    private int unitNumber;

    @Column(name = "unit_title", nullable = false, length = 200)
    private String unitTitle;

    @Column(nullable = false, length = 240)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "resource_type", nullable = false, length = 30)
    private String resourceType;

    @Column(name = "external_url", length = 1000)
    private String externalUrl;

    @Column(name = "object_key", length = 600)
    private String objectKey;

    @Column(name = "file_name", length = 255)
    private String fileName;

    @Column(name = "file_size_bytes")
    private Long fileSizeBytes;

    @Column(name = "content_type", length = 120)
    private String contentType;

    @Column(nullable = false, length = 24)
    private String status = "DRAFT";

    @Column(name = "version_number", nullable = false)
    private int versionNumber = 1;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "published_by")
    private UUID publishedBy;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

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
