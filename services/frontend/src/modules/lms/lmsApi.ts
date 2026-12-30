import { api } from "../../shared/api";

export type PageResponse<T> = {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
};

export type AcademicStructureOption = {
  id: string;
  programmeId: string;
  programmeName: string;
  specialisationName: string | null;
  structureVersion: number;
  status: string;
};

export type SemesterOption = {
  id: string;
  structureId: string;
  academicYearNumber: number;
  semesterNumber: number;
  semesterName: string;
  status: string;
};

export type SubjectMappingOption = {
  id: string;
  programmeStructureId: string;
  semesterId: string;
  subjectId: string;
  effectiveSubjectCode: string;
  subjectName: string;
  subjectType: string;
  credits: number;
  isMandatory: boolean;
  status: string;
};

export type EnrolmentOption = {
  id: string;
  studentId: string;
  enrolmentCode: string;
  programmeName: string;
  programmeStructureId: string;
  currentSemesterId: string;
  currentSemesterName: string;
  enrolmentStatus: string;
};

export type LmsStudentAccess = {
  id: string;
  universityId: string;
  studentId: string;
  enrolmentId: string;
  enrolmentCode: string;
  admissionRef: string | null;
  programmeStructureId: string;
  semesterId: string;
  accessStatus: string;
  holdReason: string | null;
  activatedAt: string | null;
  updatedAt: string;
};

export type SubjectSummary = {
  subjectId: string;
  subjectCode: string;
  subjectName: string;
  subjectType: string;
  credits: number | null;
  isMandatory: boolean;
};

export type StudentAccessSummary = {
  eligible: boolean;
  reason: string;
  universityId: string;
  studentId: string;
  enrolmentId: string | null;
  enrolmentCode: string | null;
  enrolmentStatus: string;
  accessStatus: string;
  holdReason: string | null;
  programmeName: string | null;
  programmeStructureId: string | null;
  currentSemesterId: string | null;
  currentSemesterName: string | null;
  mappedSubjects: SubjectSummary[];
};

export type DashboardResponse = {
  role: string;
  universityId: string;
  access: StudentAccessSummary | null;
  approvedSlmCount: number;
  publishedContentCount: number;
  activeActivitiesCount: number;
  publishedAssignmentsCount: number;
  completedItemsCount: number;
  overallProgressPct: number;
  openSupportCount: number;
  pendingApprovalsCount: number;
  unreadNotificationsCount: number;
};

export type SlmMaterial = {
  id: string;
  programmeStructureId: string;
  semesterId: string;
  subjectId: string;
  slmCode: string;
  title: string;
  description: string | null;
  materialFormat: string;
  editionLabel: string;
  fileName: string | null;
  fileSizeBytes: number | null;
  approvalStatus: string;
  reviewRemarks: string | null;
  createdBy: string;
  submittedBy: string | null;
  approvedBy: string | null;
  approvedAt: string | null;
  updatedAt: string;
};

export type SlmDispatch = {
  id: string;
  slmId: string;
  studentId: string;
  enrolmentCode: string;
  dispatchMode: string;
  dispatchStatus: string;
  trackingReference: string | null;
  courierName: string | null;
  dispatchAddress: string | null;
  remarks: string | null;
  dispatchedAt: string | null;
  deliveredAt: string | null;
  acknowledgedAt: string | null;
};

export type LmsApprovalHistory = {
  id: string;
  fromStatus: string | null;
  toStatus: string;
  action: string;
  actorId: string;
  actorRole: string;
  remarks: string | null;
  occurredAt: string;
};

export type LmsContent = {
  id: string;
  programmeStructureId: string;
  semesterId: string;
  subjectId: string;
  unitNumber: number;
  unitTitle: string;
  title: string;
  description: string | null;
  resourceType: string;
  externalUrl: string | null;
  fileName: string | null;
  status: string;
  versionNumber: number;
  publishedAt: string | null;
};

export type LmsContentVersion = {
  id: string;
  versionNumber: number;
  title: string;
  description: string | null;
  externalUrl: string | null;
  fileName: string | null;
  changeNote: string | null;
  createdAt: string;
};

export type LmsAnnouncement = {
  id: string;
  scopeType: string;
  programmeStructureId: string | null;
  semesterId: string | null;
  subjectId: string | null;
  title: string;
  body: string;
  priority: string;
  pinned: boolean;
  status: string;
  publishAt: string;
  expiresAt: string | null;
};

export type LmsActivity = {
  id: string;
  programmeStructureId: string;
  semesterId: string;
  subjectId: string;
  title: string;
  activityType: string;
  instructions: string;
  mandatory: boolean;
  dueAt: string | null;
  status: string;
};

export type LmsAssignment = {
  id: string;
  programmeStructureId: string;
  semesterId: string;
  subjectId: string;
  title: string;
  instructions: string;
  assignmentType: string;
  maxMarks: number;
  weightagePct: number;
  dueAt: string | null;
  allowLateSubmission: boolean;
  allowResubmission: boolean;
  maxAttempts: number;
  attachmentFileName: string | null;
  status: string;
};

export type LmsSubmission = {
  id: string;
  assignmentId: string;
  studentId: string;
  enrolmentCode: string;
  attemptNumber: number;
  submissionText: string | null;
  fileName: string | null;
  lateSubmission: boolean;
  status: string;
  internalScore: number | null;
  feedback: string | null;
  submittedAt: string;
  gradedAt: string | null;
};

export type LmsProgressItem = {
  id: string;
  subjectId: string;
  itemType: string;
  itemId: string;
  completedAt: string;
};

export type SubjectProgressSummary = {
  subjectId: string;
  totalItems: number;
  completedItems: number;
  progressPct: number;
};

export type LmsSupportRequest = {
  id: string;
  studentId: string;
  enrolmentCode: string;
  subjectId: string | null;
  category: string;
  subjectLine: string;
  description: string;
  priority: string;
  status: string;
  resolutionSummary: string | null;
  createdAt: string;
};

export type LmsSupportResponse = {
  id: string;
  requestId: string;
  authorId: string;
  authorRole: string;
  message: string;
  createdAt: string;
};

export type LmsNotification = {
  id: string;
  eventType: string;
  title: string;
  message: string;
  readFlag: boolean;
  createdAt: string;
};

export type LmsAuditEvent = {
  id: string;
  correlationId: string | null;
  actorId: string;
  actorRole: string;
  action: string;
  entityType: string;
  entityId: string | null;
  details: string | null;
  occurredAt: string;
};

export type LmsReportSummary = {
  universityId: string;
  activeStudentAccessCount: number;
  holdOrSuspendedAccessCount: number;
  approvedSlmCount: number;
  pendingSlmApprovalsCount: number;
  dispatchedSlmCount: number;
  acknowledgedSlmCount: number;
  publishedContentCount: number;
  publishedAssignmentsCount: number;
  gradedSubmissionsCount: number;
  pendingSubmissionsCount: number;
  openSupportCount: number;
  resolvedSupportCount: number;
  totalCompletedLearningItems: number;
};

export type InternalComponentEvidence = {
  submissionId: string;
  assignmentTitle: string;
  assignmentType: string;
  studentId: string;
  enrolmentCode: string;
  subjectId: string;
  internalScore: number;
  maxMarks: number;
  weightagePct: number;
  gradedAt: string;
};

export async function downloadProtectedFile(path: string, fallbackName: string): Promise<void> {
  const res = await api.get<Blob>(path, { responseType: "blob" });
  const disposition = String(res.headers["content-disposition"] ?? "");
  const match = disposition.match(/filename="?([^"]+)"?/i);
  const fileName = match?.[1] ?? fallbackName;
  const url = URL.createObjectURL(res.data);
  const a = document.createElement("a");
  a.href = url;
  a.download = fileName;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}

export const lmsApi = {
  // Authoritative academic lookups from exam-management (no duplicate masters)
  listStructures: () =>
    api.get<PageResponse<AcademicStructureOption>>("/v1/academic/structures", { params: { page: 0, size: 100 } }).then((r) => r.data.content),
  listSemesters: (structureId: string) =>
    api.get<SemesterOption[]>(`/v1/academic/structures/${structureId}/semesters`).then((r) => r.data),
  listSubjectMappings: async (programmeStructureId?: string, semesterId?: string): Promise<SubjectMappingOption[]> => {
    const first = await api.get<PageResponse<SubjectMappingOption>>("/v1/academic/programme-subject-mappings", {
      params: {
        status: "ACTIVE",
        page: 0,
        size: 100,
        ...(programmeStructureId ? { programmeStructureId } : {}),
        ...(semesterId ? { semesterId } : {}),
      },
    }).then((r) => r.data);
    const items = [...(first.content ?? [])];
    const totalPages = Math.min(first.totalPages ?? 1, 5);
    for (let p = 1; p < totalPages; p += 1) {
      const next = await api.get<PageResponse<SubjectMappingOption>>("/v1/academic/programme-subject-mappings", {
        params: {
          status: "ACTIVE",
          page: p,
          size: 100,
          ...(programmeStructureId ? { programmeStructureId } : {}),
          ...(semesterId ? { semesterId } : {}),
        },
      }).then((r) => r.data);
      items.push(...(next.content ?? []));
    }
    return items;
  },
  listEnrolments: () =>
    api.get<PageResponse<EnrolmentOption>>("/v1/academic/enrolments", { params: { page: 0, size: 100 } }).then((r) => r.data.content),

  // Dashboard & Access Gate
  dashboard: () => api.get<DashboardResponse>("/v1/lms/dashboard").then((r) => r.data),
  myAccess: () => api.get<StudentAccessSummary>("/v1/lms/access/me").then((r) => r.data),
  listAccess: () => api.get<PageResponse<LmsStudentAccess>>("/v1/lms/access", { params: { page: 0, size: 100 } }).then((r) => r.data),
  syncAccess: (payload: { studentId: string; enrolmentId: string; enrolmentCode: string; admissionRef?: string; programmeStructureId: string; semesterId: string }) =>
    api.post<LmsStudentAccess>("/v1/lms/access/sync", payload).then((r) => r.data),
  updateAccessStatus: (id: string, accessStatus: string, holdReason?: string) =>
    api.post<LmsStudentAccess>(`/v1/lms/access/${id}/status`, { accessStatus, holdReason }).then((r) => r.data),

  // Notifications & Audit
  myNotifications: () => api.get<PageResponse<LmsNotification>>("/v1/lms/notifications/me", { params: { page: 0, size: 50 } }).then((r) => r.data),
  markNotificationRead: (id: string) => api.post<LmsNotification>(`/v1/lms/notifications/${id}/read`).then((r) => r.data),
  markAllNotificationsRead: () => api.post<{ updated: number }>("/v1/lms/notifications/read-all").then((r) => r.data),
  listAuditEvents: () => api.get<PageResponse<LmsAuditEvent>>("/v1/lms/audit", { params: { page: 0, size: 50 } }).then((r) => r.data),

  // SLM & Dispatches
  listSlmStudent: () => api.get<SlmMaterial[]>("/v1/lms/slm/me").then((r) => r.data),
  listSlmStaff: (status?: string) =>
    api.get<PageResponse<SlmMaterial>>("/v1/lms/slm", { params: { page: 0, size: 50, ...(status ? { status } : {}) } }).then((r) => r.data),
  createSlm: (payload: Record<string, unknown>) => api.post<SlmMaterial>("/v1/lms/slm", payload).then((r) => r.data),
  updateSlm: (id: string, payload: Record<string, unknown>) => api.put<SlmMaterial>(`/v1/lms/slm/${id}`, payload).then((r) => r.data),
  uploadSlmFile: (id: string, file: File) => {
    const fd = new FormData();
    fd.append("file", file);
    return api.post<SlmMaterial>(`/v1/lms/slm/${id}/upload`, fd, { headers: { "Content-Type": "multipart/form-data" } }).then((r) => r.data);
  },
  submitSlm: (id: string, remarks?: string) =>
    api.post<SlmMaterial>(`/v1/lms/slm/${id}/submit`, null, { params: remarks ? { remarks } : undefined }).then((r) => r.data),
  reviewSlm: (id: string, action: string, remarks: string) =>
    api.post<SlmMaterial>(`/v1/lms/slm/${id}/review`, { action, remarks }).then((r) => r.data),
  slmHistory: (id: string) => api.get<LmsApprovalHistory[]>(`/v1/lms/slm/${id}/history`).then((r) => r.data),

  myDispatches: () => api.get<SlmDispatch[]>("/v1/lms/slm/dispatches/me").then((r) => r.data),
  listDispatches: () => api.get<PageResponse<SlmDispatch>>("/v1/lms/slm/dispatches", { params: { page: 0, size: 50 } }).then((r) => r.data),
  createDispatch: (payload: Record<string, unknown>) => api.post<SlmDispatch>("/v1/lms/slm/dispatches", payload).then((r) => r.data),
  updateDispatchStatus: (id: string, dispatchStatus: string, trackingReference?: string, courierName?: string, remarks?: string) =>
    api.post<SlmDispatch>(`/v1/lms/slm/dispatches/${id}/status`, { dispatchStatus, trackingReference, courierName, remarks }).then((r) => r.data),
  acknowledgeDispatch: (id: string) => api.post<SlmDispatch>(`/v1/lms/slm/dispatches/${id}/acknowledge`).then((r) => r.data),

  // E-Content
  listContentStudent: () => api.get<LmsContent[]>("/v1/lms/content/me").then((r) => r.data),
  listContentStaff: () => api.get<PageResponse<LmsContent>>("/v1/lms/content", { params: { page: 0, size: 50 } }).then((r) => r.data),
  createContent: (payload: Record<string, unknown>) => api.post<LmsContent>("/v1/lms/content", payload).then((r) => r.data),
  updateContent: (id: string, payload: Record<string, unknown>) => api.put<LmsContent>(`/v1/lms/content/${id}`, payload).then((r) => r.data),
  contentVersions: (id: string) => api.get<LmsContentVersion[]>(`/v1/lms/content/${id}/versions`).then((r) => r.data),
  uploadContentFile: (id: string, file: File) => {
    const fd = new FormData();
    fd.append("file", file);
    return api.post<LmsContent>(`/v1/lms/content/${id}/upload`, fd, { headers: { "Content-Type": "multipart/form-data" } }).then((r) => r.data);
  },
  publishContent: (id: string) => api.post<LmsContent>(`/v1/lms/content/${id}/publish`).then((r) => r.data),
  withdrawContent: (id: string) => api.post<LmsContent>(`/v1/lms/content/${id}/withdraw`).then((r) => r.data),

  // Announcements
  listAnnouncementsStudent: () => api.get<LmsAnnouncement[]>("/v1/lms/announcements/me").then((r) => r.data),
  listAnnouncementsStaff: () => api.get<PageResponse<LmsAnnouncement>>("/v1/lms/announcements", { params: { page: 0, size: 50 } }).then((r) => r.data),
  createAnnouncement: (payload: Record<string, unknown>) => api.post<LmsAnnouncement>("/v1/lms/announcements", payload).then((r) => r.data),
  archiveAnnouncement: (id: string) => api.post<LmsAnnouncement>(`/v1/lms/announcements/${id}/archive`).then((r) => r.data),

  // Activities & Progress
  listActivitiesStudent: () => api.get<LmsActivity[]>("/v1/lms/activities/me").then((r) => r.data),
  listActivitiesStaff: () => api.get<PageResponse<LmsActivity>>("/v1/lms/activities", { params: { page: 0, size: 50 } }).then((r) => r.data),
  createActivity: (payload: Record<string, unknown>) => api.post<LmsActivity>("/v1/lms/activities", payload).then((r) => r.data),
  updateActivity: (id: string, payload: Record<string, unknown>) => api.put<LmsActivity>(`/v1/lms/activities/${id}`, payload).then((r) => r.data),
  archiveActivity: (id: string) => api.post<LmsActivity>(`/v1/lms/activities/${id}/archive`).then((r) => r.data),

  myProgress: () => api.get<LmsProgressItem[]>("/v1/lms/progress/me").then((r) => r.data),
  mySubjectProgress: () => api.get<SubjectProgressSummary[]>("/v1/lms/progress/subjects").then((r) => r.data),
  markComplete: (payload: { programmeStructureId: string; semesterId: string; subjectId: string; itemType: string; itemId: string; reflectionNote?: string }) =>
    api.post<LmsProgressItem>("/v1/lms/progress/complete", payload).then((r) => r.data),

  // Assignments & Submissions
  listAssignmentsStudent: () => api.get<LmsAssignment[]>("/v1/lms/assignments/me").then((r) => r.data),
  listAssignmentsStaff: () => api.get<PageResponse<LmsAssignment>>("/v1/lms/assignments", { params: { page: 0, size: 50 } }).then((r) => r.data),
  createAssignment: (payload: Record<string, unknown>) => api.post<LmsAssignment>("/v1/lms/assignments", payload).then((r) => r.data),
  updateAssignment: (id: string, payload: Record<string, unknown>) => api.put<LmsAssignment>(`/v1/lms/assignments/${id}`, payload).then((r) => r.data),
  publishAssignment: (id: string) => api.post<LmsAssignment>(`/v1/lms/assignments/${id}/publish`).then((r) => r.data),
  closeAssignment: (id: string) => api.post<LmsAssignment>(`/v1/lms/assignments/${id}/close`).then((r) => r.data),
  uploadAssignmentFile: (id: string, file: File) => {
    const fd = new FormData();
    fd.append("file", file);
    return api.post<LmsAssignment>(`/v1/lms/assignments/${id}/upload`, fd, { headers: { "Content-Type": "multipart/form-data" } }).then((r) => r.data);
  },
  mySubmissions: () => api.get<LmsSubmission[]>("/v1/lms/submissions/me").then((r) => r.data),
  listSubmissionsForAssignment: (assignmentId: string) =>
    api.get<PageResponse<LmsSubmission>>(`/v1/lms/assignments/${assignmentId}/submissions`, { params: { page: 0, size: 50 } }).then((r) => r.data),
  submitAssignment: (assignmentId: string, submissionText: string, file?: File | null) => {
    const fd = new FormData();
    if (submissionText.trim()) fd.append("submissionText", submissionText.trim());
    if (file) fd.append("file", file);
    return api.post<LmsSubmission>(`/v1/lms/assignments/${assignmentId}/submissions`, fd, { headers: { "Content-Type": "multipart/form-data" } }).then((r) => r.data);
  },
  reviewSubmission: (submissionId: string, status: string, internalScore: number | null, feedback: string) =>
    api.post<LmsSubmission>(`/v1/lms/submissions/${submissionId}/review`, { status, internalScore, feedback }).then((r) => r.data),

  // Academic Support
  listSupport: (status?: string) =>
    api.get<PageResponse<LmsSupportRequest>>("/v1/lms/support", { params: { page: 0, size: 50, ...(status ? { status } : {}) } }).then((r) => r.data),
  createSupport: (payload: Record<string, unknown>) => api.post<LmsSupportRequest>("/v1/lms/support", payload).then((r) => r.data),
  supportResponses: (id: string) => api.get<LmsSupportResponse[]>(`/v1/lms/support/${id}/responses`).then((r) => r.data),
  addSupportResponse: (id: string, message: string) => api.post<LmsSupportResponse>(`/v1/lms/support/${id}/responses`, { message }).then((r) => r.data),
  updateSupportStatus: (id: string, status: string, resolutionSummary?: string) =>
    api.post<LmsSupportRequest>(`/v1/lms/support/${id}/status`, { status, resolutionSummary }).then((r) => r.data),

  // Reports
  reportSummary: () => api.get<LmsReportSummary>("/v1/lms/reports/summary").then((r) => r.data),
  internalComponents: () => api.get<InternalComponentEvidence[]>("/v1/lms/reports/internal-components").then((r) => r.data),
};
