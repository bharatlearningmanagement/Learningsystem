package com.lms.exam.lms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "lms_support_responses")
@Getter @Setter @NoArgsConstructor
public class LmsSupportResponse {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "university_id", nullable = false)
    private UUID universityId;

    @Column(name = "request_id", nullable = false)
    private UUID requestId;

    @Column(name = "author_id", nullable = false)
    private UUID authorId;

    @Column(name = "author_role", nullable = false, length = 40)
    private String authorRole;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    @Column(name = "object_key", length = 600)
    private String objectKey;

    @Column(name = "file_name", length = 255)
    private String fileName;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
}
