package com.lms.exam.lms.service;

import com.lms.exam.lms.dto.LmsDtos.CreateContentRequest;
import com.lms.exam.lms.dto.LmsDtos.StudentAccessSummary;
import com.lms.exam.lms.dto.LmsDtos.SubjectSummary;
import com.lms.exam.lms.dto.LmsDtos.UpdateContentRequest;
import com.lms.exam.lms.entity.LmsContent;
import com.lms.exam.lms.entity.LmsContentVersion;
import com.lms.exam.lms.exception.LmsApiException;
import com.lms.exam.lms.integration.AcademicIntegrationClient;
import com.lms.exam.lms.repository.LmsContentRepository;
import com.lms.exam.lms.repository.LmsContentVersionRepository;
import com.lms.exam.lms.security.LmsActor;
import com.lms.exam.lms.service.LmsSlmService.StoredBinary;
import com.lms.exam.lms.storage.LmsStorageService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class LmsContentService {
    private static final Set<String> VALID_TYPES = Set.of(
            "PDF", "DOCUMENT", "PRESENTATION", "VIDEO_LINK", "RECORDED_LECTURE", "STUDY_NOTE", "REFERENCE_LINK");

    private final LmsContentRepository contentRepo;
    private final LmsContentVersionRepository versionRepo;
    private final EnrolmentAccessGateService accessGate;
    private final AcademicIntegrationClient academicClient;
    private final LmsStorageService storage;
    private final LmsAuditAndNotificationService audit;

    public LmsContentService(
            LmsContentRepository contentRepo,
            LmsContentVersionRepository versionRepo,
            EnrolmentAccessGateService accessGate,
            AcademicIntegrationClient academicClient,
            LmsStorageService storage,
            LmsAuditAndNotificationService audit) {
        this.contentRepo = contentRepo;
        this.versionRepo = versionRepo;
        this.accessGate = accessGate;
        this.academicClient = academicClient;
        this.storage = storage;
        this.audit = audit;
    }

    public List<LmsContent> listForStudent(LmsActor actor, UUID subjectId) {
        StudentAccessSummary access = accessGate.requireEligibleStudent(actor);
        Set<UUID> allowed = access.mappedSubjects().stream().map(SubjectSummary::subjectId).collect(Collectors.toSet());
        if (subjectId != null) {
            accessGate.requireAssignedSubject(access, subjectId);
        }
        return contentRepo.findByUniversityIdAndProgrammeStructureIdAndSemesterIdAndStatusOrderByUnitNumberAsc(
                        access.universityId(), access.programmeStructureId(), access.currentSemesterId(), "PUBLISHED")
                .stream()
                .filter(c -> allowed.contains(c.getSubjectId()))
                .filter(c -> subjectId == null || subjectId.equals(c.getSubjectId()))
                .toList();
    }

    public Page<LmsContent> listForStaff(LmsActor actor, Pageable pageable) {
        if (!actor.canAuthorContent() && !actor.canViewReports()) {
            throw LmsApiException.forbidden("Not authorised to view e-content");
        }
        return contentRepo.findByUniversityId(actor.requireUniversityId(), pageable);
    }

    @Transactional
    public LmsContent create(LmsActor actor, CreateContentRequest req) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Only faculty or admins can create learning content");
        }
        UUID uniId = actor.requireUniversityId();
        String type = req.resourceType().trim().toUpperCase();
        if (!VALID_TYPES.contains(type)) {
            throw LmsApiException.badRequest("Invalid resourceType. Allowed: " + VALID_TYPES);
        }
        storage.validateHttpsUrl(req.externalUrl());
        academicClient.validateSubjectMapping(req.programmeStructureId(), req.semesterId(), req.subjectId(), actor.bearerToken(), uniId);

        LmsContent c = new LmsContent();
        c.setUniversityId(uniId);
        c.setProgrammeStructureId(req.programmeStructureId());
        c.setSemesterId(req.semesterId());
        c.setSubjectId(req.subjectId());
        c.setUnitNumber(req.unitNumber());
        c.setUnitTitle(req.unitTitle().trim());
        c.setTitle(req.title().trim());
        c.setDescription(req.description());
        c.setResourceType(type);
        c.setExternalUrl(req.externalUrl() == null || req.externalUrl().isBlank() ? null : req.externalUrl().trim());
        c.setStatus("DRAFT");
        c.setVersionNumber(1);
        c.setCreatedBy(actor.userId());
        c.setUpdatedBy(actor.userId());
        c.setCreatedAt(Instant.now());
        c.setUpdatedAt(Instant.now());

        LmsContent saved = contentRepo.save(c);
        snapshotVersion(saved, actor.userId(), "Initial version");
        audit.audit(actor, uniId, "CONTENT_CREATED", "LMS_CONTENT", saved.getId(), saved.getTitle());
        return saved;
    }

    @Transactional
    public LmsContent update(LmsActor actor, UUID contentId, UpdateContentRequest req) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Not authorised to update learning content");
        }
        UUID uniId = actor.requireUniversityId();
        LmsContent c = contentRepo.findByUniversityIdAndId(uniId, contentId)
                .orElseThrow(() -> LmsApiException.notFound("Learning content not found"));
        storage.validateHttpsUrl(req.externalUrl());
        c.setUnitNumber(req.unitNumber());
        c.setUnitTitle(req.unitTitle().trim());
        c.setTitle(req.title().trim());
        c.setDescription(req.description());
        c.setExternalUrl(req.externalUrl() == null || req.externalUrl().isBlank() ? null : req.externalUrl().trim());
        c.setVersionNumber(c.getVersionNumber() + 1);
        c.setUpdatedBy(actor.userId());
        c.setUpdatedAt(Instant.now());
        LmsContent saved = contentRepo.save(c);
        snapshotVersion(saved, actor.userId(), req.changeNote());
        audit.audit(actor, uniId, "CONTENT_UPDATED", "LMS_CONTENT", saved.getId(), "v" + saved.getVersionNumber());
        return saved;
    }

    @Transactional
    public LmsContent uploadFile(LmsActor actor, UUID contentId, MultipartFile file) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Not authorised to upload learning content files");
        }
        UUID uniId = actor.requireUniversityId();
        LmsContent c = contentRepo.findByUniversityIdAndId(uniId, contentId)
                .orElseThrow(() -> LmsApiException.notFound("Learning content not found"));
        byte[] bytes = LmsSlmService.readBytes(file);
        String key = storage.buildTenantObjectKey(uniId, "content", contentId, file.getOriginalFilename(), bytes.length);
        storage.storeBytes(key, bytes);
        try {
            c.setObjectKey(key);
            c.setFileName(file.getOriginalFilename());
            c.setFileSizeBytes((long) bytes.length);
            c.setContentType(storage.contentTypeFor(file.getOriginalFilename()));
            c.setVersionNumber(c.getVersionNumber() + 1);
            c.setUpdatedBy(actor.userId());
            c.setUpdatedAt(Instant.now());
            LmsContent saved = contentRepo.save(c);
            snapshotVersion(saved, actor.userId(), "File uploaded: " + file.getOriginalFilename());
            audit.audit(actor, uniId, "CONTENT_FILE_UPLOADED", "LMS_CONTENT", saved.getId(), file.getOriginalFilename());
            return saved;
        } catch (RuntimeException ex) {
            storage.deleteQuietly(key);
            throw ex;
        }
    }

    @Transactional
    public LmsContent publish(LmsActor actor, UUID contentId) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Not authorised to publish content");
        }
        UUID uniId = actor.requireUniversityId();
        LmsContent c = contentRepo.findByUniversityIdAndId(uniId, contentId)
                .orElseThrow(() -> LmsApiException.notFound("Learning content not found"));
        if (c.getObjectKey() == null && c.getExternalUrl() == null && (c.getDescription() == null || c.getDescription().isBlank())) {
            throw LmsApiException.badRequest("Add a file, HTTPS resource URL, or description before publishing");
        }
        c.setStatus("PUBLISHED");
        c.setPublishedAt(Instant.now());
        c.setPublishedBy(actor.userId());
        c.setUpdatedBy(actor.userId());
        c.setUpdatedAt(Instant.now());
        LmsContent saved = contentRepo.save(c);
        audit.audit(actor, uniId, "CONTENT_PUBLISHED", "LMS_CONTENT", saved.getId(), saved.getTitle());
        return saved;
    }

    @Transactional
    public LmsContent withdraw(LmsActor actor, UUID contentId) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Not authorised to withdraw content");
        }
        UUID uniId = actor.requireUniversityId();
        LmsContent c = contentRepo.findByUniversityIdAndId(uniId, contentId)
                .orElseThrow(() -> LmsApiException.notFound("Learning content not found"));
        c.setStatus("WITHDRAWN");
        c.setWithdrawnAt(Instant.now());
        c.setUpdatedBy(actor.userId());
        c.setUpdatedAt(Instant.now());
        LmsContent saved = contentRepo.save(c);
        audit.audit(actor, uniId, "CONTENT_WITHDRAWN", "LMS_CONTENT", saved.getId(), saved.getTitle());
        return saved;
    }

    public List<LmsContentVersion> listVersions(LmsActor actor, UUID contentId) {
        if (!actor.canAuthorContent() && !actor.canViewReports()) {
            throw LmsApiException.forbidden("Not authorised to view content versions");
        }
        return versionRepo.findByUniversityIdAndContentIdOrderByVersionNumberDesc(actor.requireUniversityId(), contentId);
    }

    public StoredBinary downloadFile(LmsActor actor, UUID contentId) {
        UUID uniId = actor.requireUniversityId();
        LmsContent c = contentRepo.findByUniversityIdAndId(uniId, contentId)
                .orElseThrow(() -> LmsApiException.notFound("Learning content not found"));
        if (actor.isStudent()) {
            StudentAccessSummary access = accessGate.requireEligibleStudent(actor);
            accessGate.requireAssignedSubject(access, c.getSubjectId());
            if (!"PUBLISHED".equals(c.getStatus())) {
                throw LmsApiException.forbidden("Only published learning content is accessible");
            }
        }
        if (c.getObjectKey() == null) {
            throw LmsApiException.notFound("No downloadable file is attached to this resource");
        }
        return new StoredBinary(storage.readBytes(c.getObjectKey()), c.getFileName(), c.getContentType());
    }

    private void snapshotVersion(LmsContent c, UUID actorId, String note) {
        LmsContentVersion v = new LmsContentVersion();
        v.setUniversityId(c.getUniversityId());
        v.setContentId(c.getId());
        v.setVersionNumber(c.getVersionNumber());
        v.setTitle(c.getTitle());
        v.setDescription(c.getDescription());
        v.setExternalUrl(c.getExternalUrl());
        v.setObjectKey(c.getObjectKey());
        v.setFileName(c.getFileName());
        v.setChangeNote(note);
        v.setCreatedBy(actorId);
        v.setCreatedAt(Instant.now());
        versionRepo.save(v);
    }
}
