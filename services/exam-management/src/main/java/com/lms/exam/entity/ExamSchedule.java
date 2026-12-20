package com.lms.exam.entity;

import com.lms.exam.domain.ScheduleStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "exam_schedules")
public class ExamSchedule {
    @Id
    private UUID id;
    @Column(name = "exam_id", nullable = false, updatable = false)
    private UUID examId;
    @Column(name = "start_time", nullable = false)
    private Instant startTime;
    @Column(name = "end_time", nullable = false)
    private Instant endTime;
    @Column(name = "time_zone", nullable = false)
    private String timeZone;
    @Column(name = "late_entry_allowed", nullable = false)
    private boolean lateEntryAllowed;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ScheduleStatus status = ScheduleStatus.SCHEDULED;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ExamSchedule() {
    }

    public static ExamSchedule create(
            UUID examId, Instant startTime, Instant endTime, String timeZone, boolean lateEntryAllowed) {
        ExamSchedule schedule = new ExamSchedule();
        schedule.id = UUID.randomUUID();
        schedule.examId = examId;
        schedule.update(startTime, endTime, timeZone, lateEntryAllowed);
        return schedule;
    }

    public void update(Instant startTime, Instant endTime, String timeZone, boolean lateEntryAllowed) {
        this.startTime = startTime;
        this.endTime = endTime;
        this.timeZone = timeZone;
        this.lateEntryAllowed = lateEntryAllowed;
    }

    public void cancel() { this.status = ScheduleStatus.CANCELLED; }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() { updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getExamId() { return examId; }
    public Instant getStartTime() { return startTime; }
    public Instant getEndTime() { return endTime; }
    public String getTimeZone() { return timeZone; }
    public boolean isLateEntryAllowed() { return lateEntryAllowed; }
    public ScheduleStatus getStatus() { return status; }
}
