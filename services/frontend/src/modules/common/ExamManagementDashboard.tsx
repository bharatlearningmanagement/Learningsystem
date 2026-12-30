import { useCallback, useEffect, useMemo, useState } from "react";
import {
  Alert,
  Autocomplete,
  Box,
  Button,
  Chip,
  CircularProgress,
  Container,
  Divider,
  FormControl,
  FormControlLabel,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  Step,
  StepLabel,
  Stepper,
  TextField,
  Tooltip,
  Typography,
  Checkbox,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useAuthStore } from "../../shared/authStore";
import { canApproveExams } from "../../shared/roles";
import { useUserDirectory } from "../../shared/useUserDirectory";
import ApprovalActionDialog, { type ApprovalDialogConfig } from "./ApprovalActionDialog";
import RecordOwnershipDetails from "./RecordOwnershipDetails";
import WorkflowTimeline, { type WorkflowTimelineStep } from "./WorkflowTimeline";
import ExaminationReadinessChecklist, { type ExamReadinessResult } from "./ExaminationReadinessChecklist";
import ExamResultsDialog from "./ExamResultsDialog";
import PaginationBar from "./PaginationBar";
import { useTenantStore } from "../../shared/tenantStore";
import TechnicalIncidentsDialog from "./TechnicalIncidentsDialog";
import MonitoringConnectionsDialog from "./MonitoringConnectionsDialog";
import PaperQuestionText from "./PaperQuestionText";
import PageGuideCard from "./PageGuideCard";
import SmartCodeAutocomplete from "../../shared/SmartCodeAutocomplete";
import { UnifiedFilterToolbar } from "../../shared/query/UnifiedFilterToolbar";
import { useUnifiedQuery } from "../../shared/query/useUnifiedQuery";

type ExamStatus =
  | "DRAFT"
  | "READY_FOR_REVIEW"
  | "APPROVED"
  | "PUBLISHED"
  | "CLOSED"
  | "CANCELLED"
  | "ARCHIVED";

type Exam = {
  id: string;
  code: string;
  name: string;
  description: string | null;
  categoryId: string;
  type: "OBJECTIVE" | "DESCRIPTIVE" | "MIXED" | "CODING";
  mode: "ONLINE" | "OFFLINE" | "HYBRID";
  durationMinutes: number;
  passingMarks: number;
  passingPercentage: number | null;
  instructions: string | null;
  status: ExamStatus;
  version: number;
  resultsPublishedAt: string | null;
  createdBy?: string | null;
  submittedBy?: string | null;
  submittedAt?: string | null;
  reviewedBy?: string | null;
  reviewedAt?: string | null;
  approvedBy?: string | null;
  approvalComment?: string | null;
  returnReason?: string | null;
  publishedBy?: string | null;
  publishedAt?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
};

type Category = { id: string; code: string; name: string; description: string | null };
type Schedule = {
  id: string;
  startTime: string;
  endTime: string;
  timeZone: string;
  lateEntryAllowed: boolean;
  status: string;
};
type Section = {
  id: string;
  name: string;
  description: string | null;
  sequence: number;
  durationMinutes: number | null;
  negativeMarking: boolean;
  questionCount: number;
  totalMarks: number;
};
type PaperItem = {
  id: string;
  sectionId: string;
  questionVersionId: string;
  sequence: number;
  difficulty: "EASY" | "MEDIUM" | "HARD" | null;
  questionType: string | null;
  marks: number;
  negativeMarks: number | null;
};
type PaperSnapshot = {
  id: string;
  version: number;
  status: "DRAFT" | "PUBLISHED" | "RETIRED";
  contentHash: string;
  selectionCriteria: string;
  createdAt: string;
  publishedAt: string | null;
};
type PaperValidation = { valid: boolean; errors: string[] };
type Page<T> = { content: T[]; totalPages: number; totalElements: number };
type QuestionBankQuestion = {
  questionVersionId: string;
  difficulty: "EASY" | "MEDIUM" | "HARD" | null;
  questionType: string | null;
  text: string | null;
};
type ExamSettings = {
  shuffleQuestions: boolean;
  shuffleOptions: boolean;
  negativeMarking: boolean;
  allowBackNavigation: boolean;
  allowMarkForReview: boolean;
  autoSubmit: boolean;
  maxAttempts: number;
  webcamRequired: boolean;
  screenSharingRequired: boolean;
  tabChangeMonitoring: boolean;
  resultVisibility: "AFTER_SUBMISSION" | "AFTER_PUBLICATION" | "ADMIN_ONLY";
  lateEntryPolicy: "ALLOW" | "ALLOW_WITH_GRACE" | "DENY";
  lateEntryGraceMinutes: number;
  sessionRecoveryPolicy: "RESUME" | "RESTART" | "DENY";
};
type AuditLog = {
  id: string;
  action: string;
  performedBy: string;
  oldValues: unknown;
  newValues: unknown;
  createdAt: string;
};

type ExamForm = {
  code: string;
  name: string;
  description: string;
  categoryId: string;
  type: Exam["type"];
  mode: Exam["mode"];
  durationMinutes: number;
  passingMarks: number;
  passingPercentage: string;
  instructions: string;
};

const EMPTY_FORM: ExamForm = {
  code: "",
  name: "",
  description: "",
  categoryId: "",
  type: "OBJECTIVE",
  mode: "ONLINE",
  durationMinutes: 60,
  passingMarks: 0,
  passingPercentage: "",
  instructions: "",
};

const EXAM_STATUSES: ExamStatus[] = [
  "DRAFT", "READY_FOR_REVIEW", "APPROVED", "PUBLISHED", "CLOSED", "CANCELLED", "ARCHIVED",
];
const EXAM_SETUP_STEPS = [
  "Exam details",
  "Sections",
  "Question paper",
  "Settings",
  "Schedule",
  "Review and publish",
];

function messageFrom(reason: unknown, fallback: string): string {
  const error = reason as Partial<ApiError>;
  return error.message || fallback;
}

export default function ExamManagementDashboard() {
  const role = useAuthStore((state) => state.role);
  const activeUniversityId = useTenantStore((state) => state.activeUniversityId);
  const activeUniversityName = useTenantStore((state) => state.activeUniversityName);
  const { resolveActor } = useUserDirectory();
  const isAdmin = canApproveExams(role);
  const isProctor = role === "PROCTOR" || role === "INVIGILATOR";
  const canMonitor = isAdmin || isProctor;
  const canCreateCategory = isAdmin;
  const [incidentsExam, setIncidentsExam] = useState<Exam | null>(null);
  const [connectionsExam, setConnectionsExam] = useState<Exam | null>(null);
  const [readinessMap, setReadinessMap] = useState<Record<string, ExamReadinessResult>>({});
  const [readinessView, setReadinessView] = useState<{ exam: Exam; result: ExamReadinessResult } | null>(null);
  const [approvalDialog, setApprovalDialog] = useState<{
    exam: Exam;
    action: string;
    config: ApprovalDialogConfig;
  } | null>(null);
  const [approvalBusy, setApprovalBusy] = useState(false);
  const [exams, setExams] = useState<Exam[]>([]);

  useEffect(() => {
    const approvedIds = exams.filter((e) => e.status === "APPROVED").map((e) => e.id);
    if (approvedIds.length === 0) return;
    let active = true;
    void Promise.all(
      approvedIds.map((id) =>
        api
          .get<ExamReadinessResult>(`/v1/exams/${id}/readiness/publication`)
          .then((res) => [id, res.data] as const)
          .catch(() => null),
      ),
    ).then((entries) => {
      if (!active) return;
      const next: Record<string, ExamReadinessResult> = {};
      for (const entry of entries) {
        if (entry) next[entry[0]] = entry[1];
      }
      if (Object.keys(next).length > 0) {
        setReadinessMap((prev) => ({ ...prev, ...next }));
      }
    });
    return () => {
      active = false;
    };
  }, [exams]);
  const [categories, setCategories] = useState<Category[]>([]);
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [typeFilter, setTypeFilter] = useState("ALL");
  const [modeFilter, setModeFilter] = useState("ALL");
  const [categoryFilter, setCategoryFilter] = useState("ALL");
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(10);
  const [totalElements, setTotalElements] = useState(0);
  const [search, setSearch] = useState("");
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<Exam | null>(null);
  const [form, setForm] = useState<ExamForm>(EMPTY_FORM);
  const [categoryOpen, setCategoryOpen] = useState(false);
  const [categoryForm, setCategoryForm] = useState({ code: "", name: "", description: "" });
  const [scheduleExam, setScheduleExam] = useState<Exam | null>(null);
  const [schedules, setSchedules] = useState<Schedule[]>([]);
  const [schedulesLoaded, setSchedulesLoaded] = useState(false);
  const [scheduleSuccess, setScheduleSuccess] = useState("");
  const [scheduleStart, setScheduleStart] = useState("");
  const [scheduleEnd, setScheduleEnd] = useState("");
  const [lateEntryAllowed, setLateEntryAllowed] = useState(false);
  const [sectionExam, setSectionExam] = useState<Exam | null>(null);
  const [sections, setSections] = useState<Section[]>([]);
  const [sectionName, setSectionName] = useState("");
  const [sectionDescription, setSectionDescription] = useState("");
  const [editingSectionId, setEditingSectionId] = useState("");
  const [sectionSequence, setSectionSequence] = useState(1);
  const [sectionDuration, setSectionDuration] = useState("");
  const [sectionNegativeMarking, setSectionNegativeMarking] = useState(false);
  const [paperExam, setPaperExam] = useState<Exam | null>(null);
  const [paperSections, setPaperSections] = useState<Section[]>([]);
  const [paperSnapshots, setPaperSnapshots] = useState<PaperSnapshot[]>([]);
  const [paperSnapshot, setPaperSnapshot] = useState<PaperSnapshot | null>(null);
  const [paperItems, setPaperItems] = useState<PaperItem[]>([]);
  const [paperValidation, setPaperValidation] = useState<PaperValidation | null>(null);
  const [questionVersionId, setQuestionVersionId] = useState("");
  const [questionSearchLabel, setQuestionSearchLabel] = useState("");
  const [selectedBankIds, setSelectedBankIds] = useState<string[]>([]);
  const [examTotalMarks, setExamTotalMarks] = useState<number>(100);
  const [paperSectionId, setPaperSectionId] = useState("");
  const [questionMarks, setQuestionMarks] = useState(1);
  const [questionNegativeMarks, setQuestionNegativeMarks] = useState(0);
  const [questionDifficulty, setQuestionDifficulty] = useState("");
  const [questionCategoryId, setQuestionCategoryId] = useState("");
  const [questionType, setQuestionType] = useState("");
  const [questionCount, setQuestionCount] = useState(5);
  const [bankQuestions, setBankQuestions] = useState<QuestionBankQuestion[]>([]);
  const [settingsExam, setSettingsExam] = useState<Exam | null>(null);
  const [settingsForm, setSettingsForm] = useState<ExamSettings | null>(null);
  const [auditExam, setAuditExam] = useState<Exam | null>(null);
  const [auditLogs, setAuditLogs] = useState<AuditLog[]>([]);
  const [auditLookup, setAuditLookup] = useState<{
    sections: Record<string, string>;
    questions: Record<string, string>;
    snapshots: Record<string, string>;
  }>({ sections: {}, questions: {}, snapshots: {} });
  const [resultsExam, setResultsExam] = useState<Exam | null>(null);
  const [editingCategoryId, setEditingCategoryId] = useState("");

  const loadData = useCallback(async () => {
    setLoading(true);
    try {
      const [examResponse, categoryResponse] = await Promise.all([
        api.get<Page<Exam>>("/v1/exams", {
          params: {
            page, size: pageSize, sort: "createdAt", direction: "DESC",
            status: statusFilter === "ALL" ? undefined : statusFilter,
            type: typeFilter === "ALL" ? undefined : typeFilter,
            mode: modeFilter === "ALL" ? undefined : modeFilter,
            categoryId: categoryFilter === "ALL" ? undefined : categoryFilter,
            q: search.trim() || undefined,
          },
        }),
        api.get<Page<Category>>("/v1/exam-categories", { params: { page: 0, size: 100 } }),
      ]);
      setExams(examResponse.data.content);
      setTotalElements(examResponse.data.totalElements ?? examResponse.data.content.length);
      setCategories(categoryResponse.data.content);
    } catch (reason) {
      setError(messageFrom(reason, "Examinations could not be loaded."));
    } finally {
      setLoading(false);
    }
  }, [page, pageSize, statusFilter, typeFilter, modeFilter, categoryFilter, search, activeUniversityId]);

  useEffect(() => {
    const timer = window.setTimeout(() => void loadData(), search.trim() ? 250 : 0);
    return () => window.clearTimeout(timer);
  }, [loadData]);

  const visibleExams = useMemo(() => exams, [exams]);
  const startMillis = new Date(scheduleStart).getTime();
  const endMillis = new Date(scheduleEnd).getTime();
  const overlappingSchedule = Number.isFinite(startMillis) && Number.isFinite(endMillis)
    ? schedules.find((schedule) => schedule.status === "SCHEDULED"
      && startMillis < new Date(schedule.endTime).getTime()
      && endMillis > new Date(schedule.startTime).getTime())
    : undefined;

  const startCreate = () => {
    setEditing(null);
    setForm({ ...EMPTY_FORM, categoryId: categories[0]?.id ?? "" });
    setFormOpen(true);
    setError("");
  };

  const startEdit = (exam: Exam) => {
    setEditing(exam);
    setForm({
      code: exam.code,
      name: exam.name,
      description: exam.description ?? "",
      categoryId: exam.categoryId,
      type: exam.type,
      mode: exam.mode,
      durationMinutes: exam.durationMinutes,
      passingMarks: exam.passingMarks,
      passingPercentage: exam.passingPercentage?.toString() ?? "",
      instructions: exam.instructions ?? "",
    });
    setFormOpen(true);
    setError("");
  };

  const saveExam = async () => {
    setSaving(true);
    setError("");
    setSuccess("");
    const payload = {
      ...form,
      description: form.description || null,
      passingPercentage: form.passingPercentage === "" ? null : Number(form.passingPercentage),
      instructions: form.instructions || null,
    };
    try {
      if (editing) {
        await api.put(`/v1/exams/${editing.id}`, payload, {
          headers: { "If-Match": String(editing.version) },
        });
        setSuccess(`${form.name} was updated.`);
      } else {
        await api.post("/v1/exams", payload);
        setSuccess(`${form.name} was created as a draft.`);
      }
      setFormOpen(false);
      await loadData();
    } catch (reason) {
      setError(messageFrom(reason, "The examination could not be saved."));
    } finally {
      setSaving(false);
    }
  };

  const performAction = async (exam: Exam, action: string, confirmation?: string, reason?: string) => {
    void confirmation;
    setError("");
    setSuccess("");
    setApprovalBusy(true);
    try {
      if (action === "delete") {
        await api.delete(`/v1/exams/${exam.id}`);
      } else if (action === "publish") {
        await api.post(`/v1/exams/${exam.id}/publish`, reason ? { reason } : undefined);
      } else {
        await api.post(`/v1/exams/${exam.id}/${action}`, reason ? { reason } : {});
      }
      setSuccess(action === "delete" ? `${exam.name} was deleted.` : `${exam.name} status was updated.`);
      setApprovalDialog(null);
      await loadData();
    } catch (reason) {
      const message = messageFrom(reason, "The requested examination action failed.");
      setError(action === "publish" && (message.includes("must contain at least one question")
        || message === "A draft question paper is required"
        || message === "At least one examination section is required")
        ? `${message} Return the exam to draft to edit its paper; it must then be submitted and approved again.`
        : message);
    } finally {
      setApprovalBusy(false);
    }
  };

  const openApprovalDialog = (exam: Exam, action: string, config: ApprovalDialogConfig) => {
    const creator = resolveActor(exam.createdBy);
    const submitter = resolveActor(exam.submittedBy);
    const reviewer = resolveActor(exam.reviewedBy);
    const approver = resolveActor(exam.approvedBy);
    setApprovalDialog({
      exam,
      action,
      config: {
        ...config,
        details: (
          <RecordOwnershipDetails
            compact
            title="Examination Ownership"
            universityName={activeUniversityName || undefined}
            currentStatus={exam.status}
            pendingWith={
              exam.status === "READY_FOR_REVIEW"
                ? "Exam Controller or University Admin"
                : exam.status === "APPROVED"
                  ? "Exam Controller or University Admin (Publish)"
                  : undefined
            }
            createdBy={creator ? { actor: creator, timestamp: exam.createdAt } : undefined}
            submittedBy={submitter ? { actor: submitter, timestamp: exam.submittedAt } : undefined}
            reviewedBy={reviewer ? { actor: reviewer, timestamp: exam.reviewedAt, comments: exam.returnReason } : undefined}
            approvedBy={approver ? { actor: approver, comments: exam.approvalComment } : undefined}
          />
        ),
      },
    });
  };

  const openSchedules = async (exam: Exam) => {
    setScheduleExam(exam);
    setSchedules([]);
    setSchedulesLoaded(false);
    setScheduleStart("");
    setScheduleEnd("");
    setScheduleSuccess("");
    setError("");
    try {
      const response = await api.get<Schedule[]>(`/v1/exams/${exam.id}/schedules`);
      setSchedules(response.data);
      setSchedulesLoaded(true);
    } catch (reason) {
      setError(messageFrom(reason, "Schedules could not be loaded."));
    }
  };

  const createSchedule = async () => {
    if (!scheduleExam || !scheduleStart || !scheduleEnd || !schedulesLoaded || overlappingSchedule
      || !Number.isFinite(startMillis) || !Number.isFinite(endMillis) || startMillis >= endMillis) return;
    setSaving(true);
    setError("");
    setScheduleSuccess("");
    try {
      const response = await api.post<Schedule>(`/v1/exams/${scheduleExam.id}/schedules`, {
        startTime: new Date(scheduleStart).toISOString(),
        endTime: new Date(scheduleEnd).toISOString(),
        timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone || "UTC",
        lateEntryAllowed,
      });
      setSchedules((current) => [...current, response.data]);
      setScheduleStart("");
      setScheduleEnd("");
      setScheduleSuccess("The examination schedule was created. You can use it for publication.");
    } catch (reason) {
      setError(messageFrom(reason, "The schedule could not be created."));
      if ((reason as ApiError).status === 409) {
        try {
          const response = await api.get<Schedule[]>(`/v1/exams/${scheduleExam.id}/schedules`);
          setSchedules(response.data);
        } catch (refreshError) {
          setSchedulesLoaded(false);
          setError(`${messageFrom(reason, "The schedule could not be created.")} ${messageFrom(refreshError, "Schedules could not be refreshed.")}`);
        }
      }
    } finally {
      setSaving(false);
    }
  };

  const cancelSchedule = async (schedule: Schedule) => {
    if (!scheduleExam) return;
    setError("");
    setScheduleSuccess("");
    try {
      const response = await api.post<Schedule>(
        `/v1/exams/${scheduleExam.id}/schedules/${schedule.id}/cancel`,
        {},
      );
      setSchedules((current) => current.map((item) => item.id === schedule.id ? response.data : item));
      setScheduleSuccess("Schedule cancelled.");
    } catch (reason) {
      setError(messageFrom(reason, "The schedule could not be cancelled."));
    }
  };

  const createCategory = async () => {
    setSaving(true);
    setError("");
    try {
      const response = editingCategoryId
        ? await api.put<Category>(`/v1/exam-categories/${editingCategoryId}`, categoryForm)
        : await api.post<Category>("/v1/exam-categories", categoryForm);
      setCategories((current) => editingCategoryId
        ? current.map((category) => category.id === response.data.id ? response.data : category)
        : [...current, response.data]);
      setForm((current) => ({ ...current, categoryId: response.data.id }));
      setCategoryOpen(false);
      setEditingCategoryId("");
      setCategoryForm({ code: "", name: "", description: "" });
      setSuccess(editingCategoryId ? "Examination category updated." : "Examination category created.");
    } catch (reason) {
      setError(messageFrom(reason, "The category could not be created."));
    } finally {
      setSaving(false);
    }
  };

  const deactivateCategory = async (category: Category) => {
    void category;
    try {
      await api.delete(`/v1/exam-categories/${category.id}`);
      setCategories((current) => current.filter((item) => item.id !== category.id));
      if (form.categoryId === category.id) setForm((current) => ({ ...current, categoryId: "" }));
      setSuccess("Category deactivated.");
    } catch (reason) {
      setError(messageFrom(reason, "The category could not be deactivated."));
    }
  };

  const openSections = async (exam: Exam) => {
    setSectionExam(exam);
    setError("");
    try {
      const response = await api.get<Section[]>(`/v1/exams/${exam.id}/sections`);
      setSections(response.data);
      setEditingSectionId("");
      setSectionSequence(response.data.length + 1);
    } catch (reason) {
      setError(messageFrom(reason, "Exam sections could not be loaded."));
    }
  };

  const saveSection = async () => {
    if (!sectionExam || !sectionName.trim()) return;
    setSaving(true);
    setError("");
    const payload = {
      name: sectionName.trim(),
      description: sectionDescription || null,
      sequence: sectionSequence,
      durationMinutes: sectionDuration ? Number(sectionDuration) : null,
      negativeMarking: sectionNegativeMarking,
    };
    try {
      const response = editingSectionId
        ? await api.put<Section>(`/v1/exams/${sectionExam.id}/sections/${editingSectionId}`, payload)
        : await api.post<Section>(`/v1/exams/${sectionExam.id}/sections`, payload);
      setSections((current) => editingSectionId
        ? current.map((section) => section.id === response.data.id ? response.data : section)
        : [...current, response.data].sort((a, b) => a.sequence - b.sequence));
      setEditingSectionId("");
      setSectionName("");
      setSectionDescription("");
      setSectionSequence(sections.length + 2);
      setSectionDuration("");
      setSectionNegativeMarking(false);
    } catch (reason) {
      setError(messageFrom(reason, "The section could not be created."));
    } finally {
      setSaving(false);
    }
  };

  const editSection = (section: Section) => {
    setEditingSectionId(section.id);
    setSectionName(section.name);
    setSectionDescription(section.description ?? "");
    setSectionSequence(section.sequence);
    setSectionDuration(section.durationMinutes?.toString() ?? "");
    setSectionNegativeMarking(section.negativeMarking);
  };

  const moveSection = async (section: Section, offset: number) => {
    if (!sectionExam) return;
    const ordered = [...sections].sort((a, b) => a.sequence - b.sequence);
    const currentIndex = ordered.findIndex((item) => item.id === section.id);
    const targetIndex = currentIndex + offset;
    if (targetIndex < 0 || targetIndex >= ordered.length) return;
    [ordered[currentIndex], ordered[targetIndex]] = [ordered[targetIndex], ordered[currentIndex]];
    try {
      await api.put(`/v1/exams/${sectionExam.id}/sections/order`, {
        sectionIds: ordered.map((item) => item.id),
      });
      setSections(ordered.map((item, index) => ({ ...item, sequence: index + 1 })));
    } catch (reason) {
      setError(messageFrom(reason, "Section order could not be saved."));
    }
  };

  const deleteSection = async (section: Section) => {
    if (!sectionExam) return;
    try {
      await api.delete(`/v1/exams/${sectionExam.id}/sections/${section.id}`);
      setSections((current) => current.filter((item) => item.id !== section.id));
    } catch (reason) {
      setError(messageFrom(reason, "The section could not be deleted."));
    }
  };

  const openPaper = async (exam: Exam) => {
    setPaperExam(exam);
    setPaperSnapshot(null);
    setPaperItems([]);
    setPaperValidation(null);
    setBankQuestions([]);
    setError("");
    setSuccess("");
    try {
      const [sectionsResponse, snapshotsResponse] = await Promise.all([
        api.get<Section[]>(`/v1/exams/${exam.id}/sections`),
        api.get<PaperSnapshot[]>(`/v1/exams/${exam.id}/paper/snapshots`),
      ]);
      setPaperSections(sectionsResponse.data);
      setPaperSectionId(sectionsResponse.data[0]?.id ?? "");
      setPaperSnapshots(snapshotsResponse.data);
      const current = snapshotsResponse.data.find((snapshot) => snapshot.status === "DRAFT")
        ?? snapshotsResponse.data[0]
        ?? null;
      setPaperSnapshot(current);
      if (current) {
        const { data } = await api.get<PaperItem[]>(
          `/v1/exams/${exam.id}/paper/snapshots/${current.id}/preview`,
        );
        setPaperItems(data);
      }
    } catch (reason) {
      setError(messageFrom(reason, "Paper sections could not be loaded."));
    }
  };

  const selectPaperSnapshot = async (snapshotId: string) => {
    if (!paperExam) return;
    const snapshot = paperSnapshots.find((item) => item.id === snapshotId) ?? null;
    setPaperSnapshot(snapshot);
    setPaperValidation(null);
    if (!snapshot) {
      setPaperItems([]);
      return;
    }
    try {
      const { data } = await api.get<PaperItem[]>(
        `/v1/exams/${paperExam.id}/paper/snapshots/${snapshot.id}/preview`,
      );
      setPaperItems(data);
    } catch (reason) {
      setError(messageFrom(reason, "The selected paper version could not be loaded."));
    }
  };

  const createPaperSnapshot = async () => {
    if (!paperExam) return;
    setSaving(true);
    setError("");
    try {
      const response = await api.post<PaperSnapshot>(`/v1/exams/${paperExam.id}/paper/snapshots`);
      setPaperSnapshots((current) => [response.data, ...current]);
      setPaperSnapshot(response.data);
      setPaperItems([]);
      setPaperValidation(null);
    } catch (reason) {
      setError(messageFrom(reason, "The question paper draft could not be created."));
    } finally {
      setSaving(false);
    }
  };

  const refreshPaperPreview = async () => {
    if (!paperExam || !paperSnapshot) return;
    try {
      const response = await api.get<PaperItem[]>(
        `/v1/exams/${paperExam.id}/paper/snapshots/${paperSnapshot.id}/preview`,
      );
      setPaperItems(response.data);
      setPaperValidation(null);
    } catch (reason) {
      setError(messageFrom(reason, "The paper preview could not be loaded."));
    }
  };

  const addPaperItem = async () => {
    if (!paperExam || !paperSnapshot || !paperSectionId || !questionVersionId.trim()) return;
    const rawId = questionVersionId.trim();
    const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
    if (!uuidPattern.test(rawId)) {
      setError("Please select a question from the Auto-Search dropdown (or click Use on a question below) or paste a valid published question version UUID.");
      return;
    }
    setSaving(true);
    setError("");
    try {
      await api.post(`/v1/exams/${paperExam.id}/paper/snapshots/${paperSnapshot.id}/items`, {
        sectionId: paperSectionId,
        questionVersionId: rawId,
        sequence: paperItems.filter((item) => item.sectionId === paperSectionId)
          .reduce((max, item) => Math.max(max, item.sequence), 0) + 1,
        difficulty: questionDifficulty || null,
        questionType: questionType.trim() || null,
        marks: questionMarks,
        negativeMarks: questionNegativeMarks,
      });
      setQuestionVersionId("");
      setQuestionSearchLabel("");
      setPaperValidation(null);
      await refreshPaperPreview();
    } catch (reason) {
      setError(messageFrom(reason, "The question could not be added to this paper."));
    } finally {
      setSaving(false);
    }
  };

  const removePaperItem = async (item: PaperItem) => {
    if (!paperExam || !paperSnapshot) return;
    try {
      await api.delete(
        `/v1/exams/${paperExam.id}/paper/snapshots/${paperSnapshot.id}/items/${item.id}`,
      );
      setPaperValidation(null);
      await refreshPaperPreview();
    } catch (reason) {
      setError(messageFrom(reason, "The question could not be removed from this paper."));
    }
  };

  const searchQuestionBank = async () => {
    if (!paperExam) return;
    setSaving(true);
    setError("");
    try {
      const { data } = await api.get<QuestionBankQuestion[]>(
        `/v1/exams/${paperExam.id}/paper/question-bank/search`,
        { params: {
          difficulty: questionDifficulty || undefined,
          categoryId: questionCategoryId || undefined,
          questionType: questionType.trim() || undefined,
          size: 100,
        } },
      );
      setBankQuestions(data);
      if (data.length === 0) setSuccess("No published question versions matched those filters.");
    } catch (reason) {
      setError(messageFrom(reason, "Questions could not be searched in the Question Bank."));
    } finally {
      setSaving(false);
    }
  };

  const autoSelectQuestions = async () => {
    if (!paperExam || !paperSnapshot || !paperSectionId) return;
    setSaving(true);
    setError("");
    try {
      const { data } = await api.post<PaperItem[]>(
        `/v1/exams/${paperExam.id}/paper/snapshots/${paperSnapshot.id}/auto-select`,
        {
          sectionId: paperSectionId,
          questionCount,
          difficulty: questionDifficulty || null,
          questionCategoryId: questionCategoryId || null,
          questionType: questionType.trim() || null,
          marks: questionMarks,
          negativeMarks: questionNegativeMarks,
        },
      );
      setSuccess(`${data.length} questions added from the filtered Question Bank results.`);
      setPaperValidation(null);
      await refreshPaperPreview();
    } catch (reason) {
      setError(messageFrom(reason, "Filtered questions could not be added."));
    } finally {
      setSaving(false);
    }
  };

  const addSelectedBankQuestions = async () => {
    if (!paperExam || !paperSnapshot || !paperSectionId || selectedBankIds.length === 0) return;
    setSaving(true);
    setError("");
    try {
      const existingIds = new Set(paperItems.map((item) => item.questionVersionId));
      let seq = paperItems.filter((item) => item.sectionId === paperSectionId)
        .reduce((max, item) => Math.max(max, item.sequence), 0);
      let added = 0;
      for (const qvId of selectedBankIds) {
        if (existingIds.has(qvId)) continue;
        const found = bankQuestions.find((q) => q.questionVersionId === qvId);
        seq += 1;
        await api.post(`/v1/exams/${paperExam.id}/paper/snapshots/${paperSnapshot.id}/items`, {
          sectionId: paperSectionId,
          questionVersionId: qvId,
          sequence: seq,
          difficulty: found?.difficulty || questionDifficulty || null,
          questionType: found?.questionType || questionType.trim() || null,
          marks: questionMarks,
          negativeMarks: questionNegativeMarks,
        });
        added += 1;
      }
      setSelectedBankIds([]);
      setPaperValidation(null);
      setSuccess(added > 0 ? `${added} selected question(s) added to the section.` : "All checked questions are already in this paper.");
      await refreshPaperPreview();
    } catch (reason) {
      setError(messageFrom(reason, "Some selected questions could not be added to this paper."));
    } finally {
      setSaving(false);
    }
  };

  const validatePaper = async () => {
    if (!paperExam || !paperSnapshot) return;
    setSaving(true);
    setError("");
    setPaperValidation(null);
    try {
      const { data } = await api.post<PaperValidation>(
        `/v1/exams/${paperExam.id}/paper/snapshots/${paperSnapshot.id}/validate`,
      );
      const extraErrors: string[] = [];
      const totalSelected = paperItems.length;
      const totalPaperMarks = paperItems.reduce((sum, item) => sum + Number(item.marks), 0);
      if (totalSelected === 0) {
        extraErrors.push("At least one question must be selected in the paper.");
      }
      if (Number(paperExam.passingMarks) > totalPaperMarks) {
        const deficit = (Number(paperExam.passingMarks) - totalPaperMarks).toFixed(2);
        extraErrors.push(
          `Passing marks (${paperExam.passingMarks}) cannot exceed total question paper marks (${totalPaperMarks}). Add at least ${deficit} more marks.`
        );
      }
      for (const sec of paperSections) {
        const secItems = paperItems.filter((item) => item.sectionId === sec.id);
        const secMarks = secItems.reduce((sum, item) => sum + Number(item.marks), 0);
        if (sec.questionCount > 0 && secItems.length < sec.questionCount) {
          extraErrors.push(
            `Section "${sec.name}": ${secItems.length} of ${sec.questionCount} questions selected (${sec.questionCount - secItems.length} remaining).`
          );
        } else if (sec.questionCount > 0 && secItems.length > sec.questionCount) {
          extraErrors.push(
            `Section "${sec.name}": ${secItems.length} questions selected exceeds target ${sec.questionCount} by ${secItems.length - sec.questionCount}.`
          );
        }
        if (Number(sec.totalMarks) > 0 && secMarks > Number(sec.totalMarks)) {
          extraErrors.push(
            `Section "${sec.name}": marks (${secMarks}) exceed section limit (${sec.totalMarks}) by ${(secMarks - Number(sec.totalMarks)).toFixed(2)}.`
          );
        }
      }
      const mergedErrors = Array.from(new Set([...(data.errors ?? []), ...extraErrors]));
      setPaperValidation({
        valid: data.valid && extraErrors.length === 0,
        errors: mergedErrors,
      });
    } catch (reason) {
      setError(messageFrom(reason, "The question paper could not be validated."));
    } finally {
      setSaving(false);
    }
  };

  const openSettings = async (exam: Exam) => {
    setSettingsExam(exam);
    setSettingsForm(null);
    setError("");
    window.requestAnimationFrame(() => {
      document.getElementById("exam-configuration-flow")?.scrollIntoView({ behavior: "smooth", block: "start" });
    });
    try {
      const { data } = await api.get<ExamSettings>(`/v1/exams/${exam.id}/settings`);
      setSettingsForm(data);
    } catch (reason) {
      setError(messageFrom(reason, "Examination settings could not be loaded."));
    }
  };

  const saveSettings = async () => {
    if (!settingsExam || !settingsForm) return;
    setSaving(true);
    setError("");
    try {
      const validation = await api.post<{ valid: boolean; errors: string[] }>(
        `/v1/exams/${settingsExam.id}/settings/validate`, settingsForm,
      );
      if (!validation.data.valid) {
        setError(validation.data.errors.join(", "));
        return;
      }
      await api.put(`/v1/exams/${settingsExam.id}/settings`, settingsForm);
      setSuccess("Examination settings saved.");
      setSettingsExam(null);
    } catch (reason) {
      setError(messageFrom(reason, "Settings could not be saved."));
    } finally {
      setSaving(false);
    }
  };

  const openAudit = async (exam: Exam) => {
    setAuditExam(exam);
    setAuditLogs([]);
    setAuditLookup({ sections: {}, questions: {}, snapshots: {} });
    setError("");
    try {
      const [auditRes, secRes, snapRes, qRes] = await Promise.all([
        api.get<Page<AuditLog>>(`/v1/exams/${exam.id}/audit-logs`, { params: { page: 0, size: 50 } }),
        api.get<Section[]>(`/v1/exams/${exam.id}/sections`).catch(() => ({ data: [] as Section[] })),
        api.get<PaperSnapshot[]>(`/v1/exams/${exam.id}/paper/snapshots`).catch(() => ({ data: [] as PaperSnapshot[] })),
        api.get<Array<{ questionVersionId?: string; versionId?: string; text?: string }>>("/v1/question-bank/versions", { params: { size: 200 } })
          .catch(() => ({ data: [] as Array<{ questionVersionId?: string; versionId?: string; text?: string }> })),
      ]);
      const sectionsMap: Record<string, string> = {};
      for (const s of Array.isArray(secRes.data) ? secRes.data : []) {
        sectionsMap[s.id] = s.name;
      }
      const snapshotsMap: Record<string, string> = {};
      for (const sn of Array.isArray(snapRes.data) ? snapRes.data : []) {
        snapshotsMap[sn.id] = `Paper v${sn.version} (${sn.status})`;
      }
      const questionsMap: Record<string, string> = {};
      for (const q of Array.isArray(qRes.data) ? qRes.data : []) {
        const key = q.questionVersionId ?? q.versionId;
        if (key && q.text) {
          questionsMap[key] = q.text.length > 90 ? `${q.text.slice(0, 90)}…` : q.text;
        }
      }
      setAuditLookup({ sections: sectionsMap, questions: questionsMap, snapshots: snapshotsMap });
      setAuditLogs(auditRes.data.content);
    } catch (reason) {
      setError(messageFrom(reason, "Audit history could not be loaded."));
    }
  };

  const updateForm = <K extends keyof ExamForm>(key: K, value: ExamForm[K]) =>
    setForm((current) => ({ ...current, [key]: value }));

  const anyInlineFlowOpen = Boolean(
    formOpen || categoryOpen || sectionExam || paperExam || scheduleExam || settingsExam || auditExam
  );
  useEffect(() => {
    if (!anyInlineFlowOpen) return;
    window.scrollTo({ top: 0, behavior: "smooth" });
  }, [anyInlineFlowOpen, formOpen, categoryOpen, sectionExam, paperExam, scheduleExam, settingsExam, auditExam]);

  return (
    <Box sx={{ flexGrow: 1, display: "flex", flexDirection: "column", bgcolor: "background.default" }}>
      <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 }, flexGrow: 1, width: "100%", minWidth: 0 }}>
        <Stack spacing={3}>
          <Box sx={{
            position: "relative", overflow: "hidden", py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 },
            borderRadius: 4, color: "#FFFFFF",
            background: "linear-gradient(135deg, #18181B 0%, #450A0A 55%, #991B1B 100%)", boxShadow: "0 10px 28px rgba(24,24,27,.16)",
            border: "none",
            "&::after": {
              content: '""', position: "absolute", width: 260, height: 260, borderRadius: "50%",
              right: { xs: -140, sm: 100 }, top: -160,
              bgcolor: "rgba(15,118,110,.07)", pointerEvents: "none",
            },
          }}>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}
              sx={{ position: "relative", zIndex: 1, alignItems: { sm: "center" } }}>
              <Box sx={{ flexGrow: 1 }}>
                <Chip size="small" label={isProctor ? "PROCTORING WORKSPACE" : "ASSESSMENT WORKSPACE"} sx={{
                  mb: 1, bgcolor: "rgba(255,255,255,.16)", color: "#FFFFFF",
                  fontWeight: 750, letterSpacing: ".07em", fontSize: 10,
                }} />
                <Typography variant="h4" component="h1" sx={{ fontWeight: 800, color: "#FFFFFF" }}>{isProctor ? "Live Examinations" : "Examinations"}</Typography>
                <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.5, maxWidth: 520 }}>
                  {isProctor
                    ? "Monitor active candidates, review heartbeat connections, manage incidents, and enforce proctoring controls."
                    : "Build, review and publish secure assessments—all from one workspace."}
                </Typography>
              </Box>
              {!isProctor && (
                <Stack direction={{ xs: "column", sm: "row" }} spacing={1}>
                  <Tooltip title="Create and organize reusable examination categories">
                    <Button variant="outlined" sx={{ color: "#FFFFFF", borderColor: "rgba(255,255,255,.45)", "&:hover": { borderColor: "#FFFFFF", bgcolor: "rgba(255,255,255,.12)" } }} onClick={() => {
                      setEditingCategoryId("");
                      setCategoryForm({ code: "", name: "", description: "" });
                      setCategoryOpen(true);
                    }}>Manage categories</Button>
                  </Tooltip>
                  <Tooltip title="Start a new examination draft">
                    <Button variant="contained" color="secondary" onClick={startCreate}>+ Create examination</Button>
                  </Tooltip>
                </Stack>
              )}
            </Stack>
          </Box>

      {settingsExam && (
        <Box
          id="exam-configuration-flow"
          component="section"
          sx={{
            py: { xs: 2.5, sm: 3.5 },
            px: { xs: 2.5, sm: 4 },
            borderRadius: 4,
            border: 1,
            borderColor: "primary.light",
            bgcolor: "background.paper",
            boxShadow: "0 12px 32px rgba(23,54,83,.09)",
            transition: "all .25s ease",
          }}
        >
          <Stack spacing={3}>
            <Stack
              direction={{ xs: "column", sm: "row" }}
              spacing={1.5}
              sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}
            >
              <Box>
                <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap", mb: 0.5 }}>
                  <Chip size="small" color="primary" variant="outlined" label="EXAM CONFIGURATION FLOW" />
                  <Chip
                    size="small"
                    label={settingsExam.status}
                    color={settingsExam.status === "PUBLISHED" ? "success" : settingsExam.status === "DRAFT" ? "default" : "info"}
                  />
                </Stack>
                <Typography variant="h5" sx={{ fontWeight: 700 }}>
                  {settingsExam.name}
                </Typography>
                <Typography variant="body2" color="text.secondary">
                  {settingsExam.code} · {settingsExam.durationMinutes} min · Pass marks: {settingsExam.passingMarks}
                </Typography>
              </Box>
              <Stack direction="row" spacing={1}>
                <Button variant="outlined" onClick={() => setSettingsExam(null)}>
                  ← Back to list
                </Button>
                {settingsExam.status === "DRAFT" && (
                  <Button
                    variant="contained"
                    onClick={() => void saveSettings()}
                    disabled={saving || !settingsForm}
                  >
                    {saving ? <CircularProgress size={20} /> : "Validate & save"}
                  </Button>
                )}
              </Stack>
            </Stack>

            {!settingsForm ? (
              <Box role="status" sx={{ py: 5, display: "flex", justifyContent: "center" }}>
                <CircularProgress />
              </Box>
            ) : (
              <Stack spacing={2.5}>
                {settingsExam.status !== "DRAFT" && (
                  <Alert severity="info">
                    Configuration is read-only after draft. Use an approved revision workflow before changing an approved or published examination.
                  </Alert>
                )}

                <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: { xs: "1fr", md: "1fr 1fr" } }}>
                  {/* Step 1: Question Behavior */}
                  <Box
                    sx={{
                      p: 2.5,
                      borderRadius: 3,
                      border: 1,
                      borderColor: "divider",
                      bgcolor: "#F8FAFC",
                      "&:hover": { borderColor: "primary.light" },
                    }}
                  >
                    <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 1.5 }}>
                      1. Question Behavior & Attempts
                    </Typography>
                    <Stack spacing={0.5}>
                      {([
                        ["shuffleQuestions", "Randomize question order"],
                        ["shuffleOptions", "Randomize multiple-choice options"],
                        ["negativeMarking", "Enable negative marking"],
                        ["allowBackNavigation", "Allow backward navigation"],
                        ["allowMarkForReview", "Allow marking questions for review"],
                        ["autoSubmit", "Automatically submit when time expires"],
                      ] as const).map(([field, label]) => (
                        <FormControlLabel
                          key={field}
                          label={label}
                          disabled={settingsExam.status !== "DRAFT"}
                          control={
                            <Checkbox
                              checked={settingsForm[field]}
                              disabled={settingsExam.status !== "DRAFT"}
                              onChange={(event) => setSettingsForm({ ...settingsForm, [field]: event.target.checked })}
                            />
                          }
                        />
                      ))}
                    </Stack>
                    <TextField
                      fullWidth
                      type="number"
                      label="Maximum attempts"
                      sx={{ mt: 2, bgcolor: "background.paper" }}
                      value={settingsForm.maxAttempts}
                      disabled={settingsExam.status !== "DRAFT"}
                      onChange={(event) => setSettingsForm({ ...settingsForm, maxAttempts: Number(event.target.value) })}
                      slotProps={{ htmlInput: { min: 1, step: 1 } }}
                    />
                  </Box>

                  {/* Step 2: Proctoring & Recovery */}
                  <Box
                    sx={{
                      p: 2.5,
                      borderRadius: 3,
                      border: 1,
                      borderColor: "divider",
                      bgcolor: "#F8FAFC",
                      "&:hover": { borderColor: "primary.light" },
                    }}
                  >
                    <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 1.5 }}>
                      2. Proctoring & Security Controls
                    </Typography>
                    <Stack spacing={0.5}>
                      {([
                        ["webcamRequired", "Require camera during examination"],
                        ["screenSharingRequired", "Require full-screen sharing"],
                        ["tabChangeMonitoring", "Monitor tab & visibility changes"],
                      ] as const).map(([field, label]) => (
                        <FormControlLabel
                          key={field}
                          label={label}
                          disabled={settingsExam.status !== "DRAFT"}
                          control={
                            <Checkbox
                              checked={settingsForm[field]}
                              disabled={settingsExam.status !== "DRAFT"}
                              onChange={(event) => setSettingsForm({ ...settingsForm, [field]: event.target.checked })}
                            />
                          }
                        />
                      ))}
                    </Stack>
                    {settingsForm.webcamRequired && (
                      <Alert severity="info" sx={{ mt: 1.5 }}>
                        Students must enable their webcam before starting. Combine with backend room inspection and screen-share enforcement for full proctoring.
                      </Alert>
                    )}
                    <FormControl fullWidth sx={{ mt: 2, bgcolor: "background.paper" }}>
                      <InputLabel id="recovery-policy-label">Session recovery</InputLabel>
                      <Select
                        labelId="recovery-policy-label"
                        label="Session recovery"
                        value={settingsForm.sessionRecoveryPolicy}
                        disabled={settingsExam.status !== "DRAFT"}
                        onChange={(event) =>
                          setSettingsForm({
                            ...settingsForm,
                            sessionRecoveryPolicy: event.target.value as ExamSettings["sessionRecoveryPolicy"],
                          })
                        }
                      >
                        <MenuItem value="RESUME">Resume saved session</MenuItem>
                        <MenuItem value="RESTART">Restart attempt</MenuItem>
                        <MenuItem value="DENY">Do not allow recovery</MenuItem>
                      </Select>
                    </FormControl>
                  </Box>
                </Box>

                {/* Step 3: Result & Late Entry Policies */}
                <Box
                  sx={{
                    p: 2.5,
                    borderRadius: 3,
                    border: 1,
                    borderColor: "divider",
                    bgcolor: "#F8FAFC",
                    "&:hover": { borderColor: "primary.light" },
                  }}
                >
                  <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 2 }}>
                    3. Result Visibility & Entry Policies
                  </Typography>
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <FormControl fullWidth sx={{ bgcolor: "background.paper" }}>
                      <InputLabel id="result-visibility-label">Result visibility</InputLabel>
                      <Select
                        labelId="result-visibility-label"
                        label="Result visibility"
                        disabled={settingsExam.status !== "DRAFT"}
                        value={settingsForm.resultVisibility}
                        onChange={(event) =>
                          setSettingsForm({
                            ...settingsForm,
                            resultVisibility: event.target.value as ExamSettings["resultVisibility"],
                          })
                        }
                      >
                        <MenuItem value="AFTER_SUBMISSION">After submission</MenuItem>
                        <MenuItem value="AFTER_PUBLICATION">After result publication</MenuItem>
                        <MenuItem value="ADMIN_ONLY">Administrators only</MenuItem>
                      </Select>
                    </FormControl>
                    <FormControl fullWidth sx={{ bgcolor: "background.paper" }}>
                      <InputLabel id="late-entry-label">Late entry policy</InputLabel>
                      <Select
                        labelId="late-entry-label"
                        label="Late entry policy"
                        value={settingsForm.lateEntryPolicy}
                        disabled={settingsExam.status !== "DRAFT"}
                        onChange={(event) =>
                          setSettingsForm({
                            ...settingsForm,
                            lateEntryPolicy: event.target.value as ExamSettings["lateEntryPolicy"],
                          })
                        }
                      >
                        <MenuItem value="DENY">Deny</MenuItem>
                        <MenuItem value="ALLOW">Allow</MenuItem>
                        <MenuItem value="ALLOW_WITH_GRACE">Allow with grace period</MenuItem>
                      </Select>
                    </FormControl>
                    {settingsForm.lateEntryPolicy === "ALLOW_WITH_GRACE" && (
                      <TextField
                        type="number"
                        label="Grace (minutes)"
                        sx={{ minWidth: 160, bgcolor: "background.paper" }}
                        value={settingsForm.lateEntryGraceMinutes}
                        disabled={settingsExam.status !== "DRAFT"}
                        onChange={(event) =>
                          setSettingsForm({ ...settingsForm, lateEntryGraceMinutes: Number(event.target.value) })
                        }
                        slotProps={{ htmlInput: { min: 1 } }}
                      />
                    )}
                  </Stack>
                </Box>
              </Stack>
            )}
          </Stack>
        </Box>
      )}

          {(formOpen || categoryOpen || sectionExam || paperExam || scheduleExam || auditExam) && (
            <Box id="active-exam-flow">
              <Stack spacing={3}>
            {formOpen && (
              <Box
                id="exam-details-flow"
                component="section"
                sx={{
                  py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 4, border: 1,
                  borderColor: "primary.light", bgcolor: "background.paper",
                  boxShadow: "0 12px 32px rgba(23,54,83,.09)",
                }}
              >
                <Stack spacing={2.5}>
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}
                    sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
                    <Box>
                      <Chip size="small" color="primary" variant="outlined" label={editing ? "EDIT DETAILS" : "CREATE EXAM"} sx={{ mb: 0.5 }} />
                      <Typography variant="h5" sx={{ fontWeight: 700 }}>
                        {editing ? "Edit draft examination" : "Create examination"}
                      </Typography>
                    </Box>
                    <Stack direction="row" spacing={1}>
                      <Button variant="outlined" onClick={() => setFormOpen(false)}>← Back to list</Button>
                      <Button variant="contained" onClick={() => void saveExam()}
                        disabled={saving || !form.code.trim() || !form.name.trim() || !form.categoryId
                          || form.durationMinutes < 1 || form.passingMarks < 0}>
                        {saving ? <CircularProgress size={20} /> : editing ? "Save changes" : "Create draft"}
                      </Button>
                    </Stack>
                  </Stack>
                  {error && <Alert severity="error">{error}</Alert>}
                  <Alert severity="info" variant="outlined" sx={{ bgcolor: "#F8FAFC" }}>
                    <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 0.5 }}>
                      How to Create an Examination Successfully
                    </Typography>
                    <Typography variant="caption" color="text.secondary" component="div">
                      <strong>Prerequisites:</strong> Ensure University configuration, Academic Session, Programme &amp; Semester, mapped Subjects, Marks scheme, Question Paper Blueprint, and an independent Approving Authority exist.
                    </Typography>
                    <Typography variant="caption" color="text.secondary" component="div" sx={{ mt: 0.5 }}>
                      <strong>Steps:</strong> 1. Basic Details &amp; Marks → 2. Sections → 3. Question Paper (approved versions) → 4. Settings → 5. Schedule → 6. Validate → 7. Submit for Approval (no self-approval) → 8. Publish.
                    </Typography>
                  </Alert>
                  <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: { xs: "1fr", sm: "1fr 1fr" } }}>
                    <SmartCodeAutocomplete
                      required
                      label="Exam code"
                      value={form.code}
                      maxLength={50}
                      options={exams.map((ex) => ({ id: ex.id, code: ex.code, name: ex.name }))}
                      onChange={(nextCode) => updateForm("code", nextCode)}
                    />
                    <TextField required label="Exam name" value={form.name} onChange={(event) => updateForm("name", event.target.value)} />
                  </Box>
                  <TextField label="Description" multiline minRows={2} value={form.description} onChange={(event) => updateForm("description", event.target.value)} />
                  <FormControl required fullWidth>
                    <InputLabel id="exam-category-label">Category</InputLabel>
                    <Select labelId="exam-category-label" label="Category" value={form.categoryId}
                      onChange={(event) => updateForm("categoryId", event.target.value)}>
                      {categories.map((category) => <MenuItem key={category.id} value={category.id}>{category.name}</MenuItem>)}
                    </Select>
                  </FormControl>
                  {categories.length === 0 && (
                    <Alert severity="warning">Create an examination category before creating an exam.</Alert>
                  )}
                  <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: { xs: "1fr", sm: "1fr 1fr 1fr", md: "1fr 1fr 1fr 1fr 1fr" } }}>
                    <FormControl fullWidth>
                      <InputLabel id="exam-type-label">Type</InputLabel>
                      <Select labelId="exam-type-label" label="Type" value={form.type}
                        onChange={(event) => updateForm("type", event.target.value as Exam["type"])}>
                        {["OBJECTIVE", "DESCRIPTIVE", "MIXED", "CODING"].map((item) => <MenuItem key={item} value={item}>{item}</MenuItem>)}
                      </Select>
                    </FormControl>
                    <FormControl fullWidth>
                      <InputLabel id="exam-mode-label">Mode</InputLabel>
                      <Select labelId="exam-mode-label" label="Mode" value={form.mode}
                        onChange={(event) => updateForm("mode", event.target.value as Exam["mode"])}>
                        {["ONLINE", "OFFLINE", "HYBRID"].map((item) => <MenuItem key={item} value={item}>{item}</MenuItem>)}
                      </Select>
                    </FormControl>
                    <TextField required type="number" label="Duration (minutes)" value={form.durationMinutes}
                      onChange={(event) => updateForm("durationMinutes", Number(event.target.value))}
                      slotProps={{ htmlInput: { min: 1 } }} fullWidth />
                    <TextField required type="number" label="Total marks" value={examTotalMarks}
                      onChange={(event) => setExamTotalMarks(Number(event.target.value))}
                      slotProps={{ htmlInput: { min: 1, step: 0.5 } }} fullWidth />
                    <TextField required type="number" label="Passing marks" value={form.passingMarks}
                      error={examTotalMarks > 0 && form.passingMarks > examTotalMarks}
                      helperText={examTotalMarks > 0 && form.passingMarks > examTotalMarks ? "Cannot exceed total marks" : undefined}
                      onChange={(event) => updateForm("passingMarks", Number(event.target.value))}
                      slotProps={{ htmlInput: { min: 0, step: 0.01 } }} fullWidth />
                  </Box>
                  <TextField type="number" label="Passing percentage (optional)" value={form.passingPercentage}
                    helperText="When set, candidates must meet both the passing marks and percentage."
                    onChange={(event) => updateForm("passingPercentage", event.target.value)}
                    slotProps={{ htmlInput: { min: 0, max: 100, step: 0.01 } }} />
                  <TextField label="Instructions" multiline minRows={3} value={form.instructions}
                    onChange={(event) => updateForm("instructions", event.target.value)} />
                </Stack>
              </Box>
            )}

            {categoryOpen && (
              <Box
                id="exam-categories-flow"
                component="section"
                sx={{
                  py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 4, border: 1,
                  borderColor: "primary.light", bgcolor: "background.paper",
                  boxShadow: "0 12px 32px rgba(23,54,83,.09)",
                }}
              >
                <Stack spacing={2.5}>
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}
                    sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
                    <Box>
                      <Chip size="small" color="primary" variant="outlined" label="CATEGORIES" sx={{ mb: 0.5 }} />
                      <Typography variant="h5" sx={{ fontWeight: 700 }}>Examination categories</Typography>
                    </Box>
                    <Stack direction="row" spacing={1}>
                      <Button variant="outlined" onClick={() => setCategoryOpen(false)}>← Back to list</Button>
                      {canCreateCategory && (
                        <Button variant="contained" onClick={() => void createCategory()}
                          disabled={saving || !categoryForm.code.trim() || !categoryForm.name.trim()}>
                          {editingCategoryId ? "Save category" : "Create category"}
                        </Button>
                      )}
                    </Stack>
                  </Stack>
                  {error && <Alert severity="error">{error}</Alert>}
                  <Stack spacing={1}>
                    {categories.map((category) => (
                      <Box key={category.id} sx={{ p: 1.5, border: 1, borderColor: "divider", borderRadius: 2, bgcolor: "#F8FAFC" }}>
                        <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                          <Typography variant="body2" sx={{ flexGrow: 1, fontWeight: 600 }}>{category.code} — {category.name}</Typography>
                          {canCreateCategory && <>
                            <Button size="small" onClick={() => {
                              setEditingCategoryId(category.id);
                              setCategoryForm({ code: category.code, name: category.name, description: category.description ?? "" });
                            }}>Edit</Button>
                            <Button size="small" color="error" onClick={() => void deactivateCategory(category)}>Deactivate</Button>
                          </>}
                        </Stack>
                      </Box>
                    ))}
                    {categories.length === 0 && <Typography color="text.secondary">No categories created.</Typography>}
                  </Stack>
                  {!canCreateCategory ? (
                    <Alert severity="info">Only administrators can add categories.</Alert>
                  ) : (
                    <Box sx={{ p: 2, border: 1, borderColor: "divider", borderRadius: 3, bgcolor: "#F8FAFC" }}>
                      <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 1.5 }}>
                        {editingCategoryId ? "Edit category" : "Add a category"}
                      </Typography>
                      <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                        <SmartCodeAutocomplete
                          required
                          label="Code"
                          value={categoryForm.code}
                          maxLength={50}
                          excludeId={editingCategoryId || null}
                          options={categories.map((cat) => ({ id: cat.id, code: cat.code, name: cat.name }))}
                          onChange={(nextCode) => setCategoryForm({ ...categoryForm, code: nextCode })}
                        />
                        <TextField required label="Name" fullWidth value={categoryForm.name}
                          onChange={(event) => setCategoryForm({ ...categoryForm, name: event.target.value })} />
                        <TextField label="Description" fullWidth value={categoryForm.description}
                          onChange={(event) => setCategoryForm({ ...categoryForm, description: event.target.value })} />
                      </Stack>
                    </Box>
                  )}
                </Stack>
              </Box>
            )}

            {sectionExam && (
              <Box
                id="exam-sections-flow"
                component="section"
                sx={{
                  py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 4, border: 1,
                  borderColor: "primary.light", bgcolor: "background.paper",
                  boxShadow: "0 12px 32px rgba(23,54,83,.09)",
                }}
              >
                <Stack spacing={2.5}>
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}
                    sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
                    <Box>
                      <Chip size="small" color="primary" variant="outlined" label="SECTIONS FLOW" sx={{ mb: 0.5 }} />
                      <Typography variant="h5" sx={{ fontWeight: 700 }}>Sections — {sectionExam.name}</Typography>
                    </Box>
                    <Stack direction="row" spacing={1}>
                      <Button variant="outlined" onClick={() => setSectionExam(null)}>← Back to list</Button>
                      <Button variant="contained" onClick={() => void saveSection()}
                        disabled={saving || !sectionName.trim() || sectionSequence < 1
                          || (sectionDuration !== "" && Number(sectionDuration) < 1)}>
                        {saving ? <CircularProgress size={20} /> : editingSectionId ? "Save section" : "Add section"}
                      </Button>
                    </Stack>
                  </Stack>
                  {error && <Alert severity="error">{error}</Alert>}
                  <Stack spacing={1.25}>
                    {sections.map((section) => (
                      <Box key={section.id} sx={{ border: 1, borderColor: "divider", borderRadius: 2.5, p: 1.75, bgcolor: "#F8FAFC" }}>
                        <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                          <Box sx={{ flexGrow: 1 }}>
                            <Typography sx={{ fontWeight: 700 }}>{section.sequence}. {section.name}</Typography>
                            <Typography variant="caption" color="text.secondary">
                              {section.questionCount} questions · {section.totalMarks} marks
                              {section.durationMinutes ? ` · ${section.durationMinutes} min` : ""}
                              {section.negativeMarking ? " · Negative marking" : ""}
                            </Typography>
                            {section.description && (
                              <Typography variant="body2" color="text.secondary">{section.description}</Typography>
                            )}
                          </Box>
                          <Tooltip title="Move this section earlier">
                            <span><Button size="small" onClick={() => void moveSection(section, -1)} aria-label="Move section up">↑</Button></span>
                          </Tooltip>
                          <Tooltip title="Move this section later">
                            <span><Button size="small" onClick={() => void moveSection(section, 1)} aria-label="Move section down">↓</Button></span>
                          </Tooltip>
                          <Button size="small" onClick={() => editSection(section)}>Edit</Button>
                          <Button size="small" color="error" onClick={() => void deleteSection(section)}>Delete</Button>
                        </Stack>
                      </Box>
                    ))}
                    {sections.length === 0 && <Typography color="text.secondary">Add at least one section before building the paper.</Typography>}
                  </Stack>
                  <Box sx={{ p: 2, border: 1, borderColor: "divider", borderRadius: 3, bgcolor: "#F8FAFC" }}>
                    <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 1.5 }}>
                      {editingSectionId ? "Edit section" : "Add a section"}
                    </Typography>
                    <Stack spacing={1.5}>
                      <TextField required label="Section name" value={sectionName}
                        onChange={(event) => setSectionName(event.target.value)} />
                      <TextField label="Description" value={sectionDescription}
                        onChange={(event) => setSectionDescription(event.target.value)} />
                      <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                        <TextField required type="number" label="Sequence" value={sectionSequence}
                          onChange={(event) => setSectionSequence(Number(event.target.value))}
                          slotProps={{ htmlInput: { min: 1, step: 1 } }} />
                        <TextField type="number" label="Duration (minutes)" value={sectionDuration}
                          onChange={(event) => setSectionDuration(event.target.value)}
                          slotProps={{ htmlInput: { min: 1, step: 1 } }} />
                      </Stack>
                      <FormControlLabel control={<Checkbox checked={sectionNegativeMarking}
                        onChange={(event) => setSectionNegativeMarking(event.target.checked)} />}
                        label="Apply negative marking in this section" />
                    </Stack>
                  </Box>
                </Stack>
              </Box>
            )}

            {paperExam && (
              <Box
                id="exam-paper-flow"
                component="section"
                sx={{
                  py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 4, border: 1,
                  borderColor: "primary.light", bgcolor: "background.paper",
                  boxShadow: "0 12px 32px rgba(23,54,83,.09)",
                }}
              >
                <Stack spacing={2.5}>
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}
                    sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
                    <Box>
                      <Chip size="small" color="primary" variant="outlined" label="QUESTION PAPER FLOW" sx={{ mb: 0.5 }} />
                      <Typography variant="h5" sx={{ fontWeight: 700 }}>Question paper — {paperExam.name}</Typography>
                    </Box>
                    <Button variant="outlined" onClick={() => setPaperExam(null)}>← Back to list</Button>
                  </Stack>
                  <Stack direction="row" spacing={1} sx={{ flexWrap: "wrap", p: 1, borderRadius: 2.5, bgcolor: "#F1F5F9" }}>
                    <Button size="small" variant="text" onClick={() => { const ex = paperExam; setPaperExam(null); startEdit(ex); }}>1. Details</Button>
                    <Button size="small" variant="text" onClick={() => { const ex = paperExam; setPaperExam(null); void openSections(ex); }}>2. Sections</Button>
                    <Button size="small" variant="contained">3. Question Paper</Button>
                    <Button size="small" variant="text" onClick={() => { const ex = paperExam; setPaperExam(null); void openSettings(ex); }}>4. Settings</Button>
                    <Button size="small" variant="text" onClick={() => { const ex = paperExam; setPaperExam(null); void openSchedules(ex); }}>5. Schedule</Button>
                    <Button size="small" variant="text" onClick={() => { const ex = paperExam; setPaperExam(null); void openAudit(ex); }}>6. Audit</Button>
                  </Stack>
                  {error && <Alert severity="error">{error}</Alert>}
                  {paperSections.length === 0 ? (
                    <Alert severity="warning">Create at least one section before creating a question paper.</Alert>
                  ) : (
                    <>
                      <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: "center" }}>
                        {paperSnapshots.length > 0 && (
                          <FormControl fullWidth>
                            <InputLabel id="paper-version-label">Paper version</InputLabel>
                            <Select labelId="paper-version-label" label="Paper version"
                              value={paperSnapshot?.id ?? ""}
                              onChange={(event) => void selectPaperSnapshot(event.target.value)}>
                              {paperSnapshots.map((snapshot) => (
                                <MenuItem key={snapshot.id} value={snapshot.id}>
                                  v{snapshot.version} · {snapshot.status}
                                  {snapshot.publishedAt ? ` · ${new Date(snapshot.publishedAt).toLocaleDateString()}` : ""}
                                </MenuItem>
                              ))}
                            </Select>
                          </FormControl>
                        )}
                        <Button variant="outlined" onClick={() => void createPaperSnapshot()} disabled={saving}>
                          {paperSnapshot ? "Create new version" : "Start paper draft"}
                        </Button>
                      </Stack>
                      {paperSnapshot && (
                        <Alert severity={paperSnapshot.status === "DRAFT" ? "info" : "success"}>
                          Paper v{paperSnapshot.version} · {paperSnapshot.status}
                          {paperSnapshot.status !== "DRAFT" && " · Published snapshots are immutable."}
                          {paperSnapshot.status !== "DRAFT" && paperSnapshot.contentHash
                            ? ` Content hash: ${paperSnapshot.contentHash}` : ""}
                        </Alert>
                      )}
                      {paperValidation && (
                        <Alert severity={paperValidation.valid ? "success" : "warning"}>
                          {paperValidation.valid
                            ? "Question paper validation passed. Publication also requires the exam to be approved and scheduled."
                            : (
                              <>
                                <Typography variant="subtitle2">The question paper needs attention:</Typography>
                                {paperValidation.errors.map((validationError) => (
                                  <Typography key={validationError} variant="body2">• {validationError}</Typography>
                                ))}
                              </>
                            )}
                        </Alert>
                      )}
                      {!paperSnapshot && (
                        <Alert severity="info">Create a version to start adding questions.</Alert>
                      )}
                      {paperSnapshot && (() => {
                        const totalSelectedQ = paperItems.length;
                        const targetTotalQ = paperSections.reduce((sum, s) => sum + Number(s.questionCount || 0), 0);
                        const totalPaperMarks = paperItems.reduce((sum, item) => sum + Number(item.marks), 0);
                        const targetTotalMarks = paperSections.reduce((sum, s) => sum + Number(s.totalMarks || 0), 0);
                        const remainingQ = targetTotalQ > 0 ? Math.max(0, targetTotalQ - totalSelectedQ) : 0;
                        const exceededQ = targetTotalQ > 0 ? Math.max(0, totalSelectedQ - targetTotalQ) : 0;
                        const passingNum = Number(paperExam.passingMarks || 0);
                        const passingExceeded = passingNum > totalPaperMarks;
                        const marksShort = Math.max(0, passingNum - totalPaperMarks);
                        const marksExceeded = targetTotalMarks > 0 ? Math.max(0, totalPaperMarks - targetTotalMarks) : 0;
                        const activeSec = paperSections.find((s) => s.id === paperSectionId);
                        const activeSecCount = paperItems.filter((i) => i.sectionId === paperSectionId).length;
                        const activeSecMarks = paperItems.filter((i) => i.sectionId === paperSectionId)
                          .reduce((sum, i) => sum + Number(i.marks), 0);
                        const existingPaperVersionIds = new Set(paperItems.map((i) => i.questionVersionId));

                        return (
                        <>
                          {/* Live Paper Summary & Passing Marks Validation Box */}
                          <Box sx={{
                            p: 2, borderRadius: 2.5, border: 1,
                            borderColor: passingExceeded || exceededQ > 0 || marksExceeded > 0 ? "warning.main" : "success.light",
                            bgcolor: passingExceeded || exceededQ > 0 || marksExceeded > 0 ? "#FFFBEB" : "#F0FDF4",
                          }}>
                            <Stack spacing={1.25}>
                              <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                                Question Paper Summary & Marks Validation
                              </Typography>
                              <Box sx={{ display: "grid", gap: 1.25, gridTemplateColumns: { xs: "1fr 1fr", sm: "repeat(4, 1fr)" } }}>
                                <Box sx={{ p: 1.25, borderRadius: 2, bgcolor: "#FFFFFF", border: 1, borderColor: "divider" }}>
                                  <Typography variant="caption" color="text.secondary">Questions Selected</Typography>
                                  <Typography variant="h6" sx={{ fontWeight: 800 }}>
                                    {totalSelectedQ}{targetTotalQ > 0 ? ` / ${targetTotalQ}` : ""}
                                  </Typography>
                                </Box>
                                <Box sx={{ p: 1.25, borderRadius: 2, bgcolor: "#FFFFFF", border: 1, borderColor: "divider" }}>
                                  <Typography variant="caption" color="text.secondary">Remaining / Exceeded</Typography>
                                  <Typography variant="h6" sx={{ fontWeight: 800, color: exceededQ > 0 ? "error.main" : remainingQ > 0 ? "warning.dark" : "success.dark" }}>
                                    {exceededQ > 0 ? `+${exceededQ} exceeded` : targetTotalQ > 0 ? `${remainingQ} remaining` : "Flexible"}
                                  </Typography>
                                </Box>
                                <Box sx={{ p: 1.25, borderRadius: 2, bgcolor: "#FFFFFF", border: 1, borderColor: "divider" }}>
                                  <Typography variant="caption" color="text.secondary">Paper Total Marks</Typography>
                                  <Typography variant="h6" sx={{ fontWeight: 800, color: marksExceeded > 0 ? "error.main" : "text.primary" }}>
                                    {totalPaperMarks}{targetTotalMarks > 0 ? ` / ${targetTotalMarks}` : ""}
                                  </Typography>
                                </Box>
                                <Box sx={{ p: 1.25, borderRadius: 2, bgcolor: "#FFFFFF", border: 1, borderColor: "divider" }}>
                                  <Typography variant="caption" color="text.secondary">Exam Passing Marks</Typography>
                                  <Typography variant="h6" sx={{ fontWeight: 800, color: passingExceeded ? "error.main" : "success.dark" }}>
                                    {passingNum}
                                  </Typography>
                                </Box>
                              </Box>
                              {passingExceeded ? (
                                <Alert severity="error" sx={{ py: 0.25 }}>
                                  Passing marks ({passingNum}) cannot exceed total question paper marks ({totalPaperMarks}). Add at least <strong>{marksShort.toFixed(2)} more marks</strong>.
                                </Alert>
                              ) : (
                                <Typography variant="caption" sx={{ color: "success.dark", fontWeight: 600 }}>
                                  ✓ Passing marks ({passingNum}) are covered by current paper total ({totalPaperMarks} marks).
                                  {marksExceeded > 0 ? ` Note: Total marks exceed section target by ${marksExceeded.toFixed(2)}.` : ""}
                                </Typography>
                              )}
                              {activeSec && (
                                <Typography variant="caption" color="text.secondary">
                                  Active section <strong>{activeSec.name}</strong>: {activeSecCount}
                                  {activeSec.questionCount > 0 ? ` / ${activeSec.questionCount}` : ""} questions · {activeSecMarks}
                                  {Number(activeSec.totalMarks) > 0 ? ` / ${activeSec.totalMarks}` : ""} marks configured.
                                </Typography>
                              )}
                            </Stack>
                          </Box>

                          <FormControl fullWidth>
                            <InputLabel id="paper-section-label">Section</InputLabel>
                            <Select labelId="paper-section-label" label="Section" value={paperSectionId}
                              onChange={(event) => setPaperSectionId(event.target.value)}>
                              {paperSections.map((section) => (
                                <MenuItem key={section.id} value={section.id}>{section.sequence}. {section.name}</MenuItem>
                              ))}
                            </Select>
                          </FormControl>
                          <Divider />
                          <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>Question Bank selection</Typography>
                          <Stack direction={{ xs: "column", md: "row" }} spacing={1.5}>
                            <FormControl fullWidth>
                              <InputLabel id="question-difficulty-label">Difficulty</InputLabel>
                              <Select labelId="question-difficulty-label" label="Difficulty" value={questionDifficulty}
                                onChange={(event) => setQuestionDifficulty(event.target.value)}>
                                <MenuItem value="">Any difficulty</MenuItem>
                                {["EASY", "MEDIUM", "HARD"].map((item) =>
                                  <MenuItem key={item} value={item}>{item}</MenuItem>)}
                              </Select>
                            </FormControl>
                            <Autocomplete
                              freeSolo
                              fullWidth
                              options={categories}
                              getOptionLabel={(opt) => (typeof opt === "string" ? opt : `${opt.name} (${opt.code})`)}
                              value={categories.find((c) => c.id === questionCategoryId) ?? (questionCategoryId || null)}
                              onChange={(_, val) => {
                                if (typeof val === "string") setQuestionCategoryId(val.trim());
                                else if (val) setQuestionCategoryId(val.id);
                                else setQuestionCategoryId("");
                              }}
                              renderInput={(params) => (
                                <TextField
                                  {...params}
                                  label="Question category"
                                  placeholder="Any category"
                                  helperText="Optional — pick category or paste UUID"
                                  fullWidth
                                />
                              )}
                            />
                            <TextField label="Question type" value={questionType}
                              onChange={(event) => setQuestionType(event.target.value)} fullWidth />
                          </Stack>
                          <Button variant="outlined" onClick={() => void searchQuestionBank()} disabled={saving}>
                            Search Question Bank
                          </Button>
                          {bankQuestions.length > 0 && (
                            <Stack spacing={1.25}>
                              <Stack direction={{ xs: "column", sm: "row" }} spacing={1} sx={{ alignItems: { sm: "center" }, justifyContent: "space-between", flexWrap: "wrap" }}>
                                <FormControlLabel
                                  control={
                                    <Checkbox
                                      checked={bankQuestions.length > 0 && bankQuestions.filter((q) => !existingPaperVersionIds.has(q.questionVersionId)).every((q) => selectedBankIds.includes(q.questionVersionId))}
                                      indeterminate={selectedBankIds.length > 0 && !bankQuestions.filter((q) => !existingPaperVersionIds.has(q.questionVersionId)).every((q) => selectedBankIds.includes(q.questionVersionId))}
                                      onChange={(e) => {
                                        if (e.target.checked) {
                                          setSelectedBankIds(
                                            bankQuestions
                                              .filter((q) => !existingPaperVersionIds.has(q.questionVersionId))
                                              .map((q) => q.questionVersionId),
                                          );
                                        } else {
                                          setSelectedBankIds([]);
                                        }
                                      }}
                                    />
                                  }
                                  label={`${bankQuestions.length} published question(s) found · Select all available`}
                                />
                                <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                                  <Chip
                                    size="small"
                                    color={selectedBankIds.length > 0 ? "primary" : "default"}
                                    label={`${selectedBankIds.length} checked · +${(selectedBankIds.length * questionMarks).toFixed(2)} marks`}
                                  />
                                  <Button
                                    size="small"
                                    variant="contained"
                                    disabled={saving || paperSnapshot.status !== "DRAFT" || selectedBankIds.length === 0 || questionMarks <= 0}
                                    onClick={() => void addSelectedBankQuestions()}
                                  >
                                    Add {selectedBankIds.length} selected
                                  </Button>
                                </Stack>
                              </Stack>
                              {bankQuestions.slice(0, 25).map((question) => {
                                const alreadyAdded = existingPaperVersionIds.has(question.questionVersionId);
                                const isChecked = selectedBankIds.includes(question.questionVersionId);
                                return (
                                  <Box key={question.questionVersionId}
                                    sx={{
                                      p: 1.25, border: 1,
                                      borderColor: isChecked ? "primary.main" : "divider",
                                      borderRadius: 2,
                                      bgcolor: alreadyAdded ? "#F4F4F5" : isChecked ? "#FEF2F2" : "#FAFAFA",
                                    }}>
                                    <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                                      <Checkbox
                                        size="small"
                                        disabled={alreadyAdded || paperSnapshot.status !== "DRAFT"}
                                        checked={alreadyAdded || isChecked}
                                        onChange={(e) => {
                                          setSelectedBankIds((prev) =>
                                            e.target.checked
                                              ? Array.from(new Set([...prev, question.questionVersionId]))
                                              : prev.filter((id) => id !== question.questionVersionId),
                                          );
                                        }}
                                      />
                                      <Box sx={{ flexGrow: 1, minWidth: 0 }}>
                                        <Typography variant="body2" sx={{ whiteSpace: "pre-wrap", overflowWrap: "anywhere", fontWeight: 500 }}>
                                          {question.text?.trim() || "Question text unavailable from the Question Bank"}
                                        </Typography>
                                        <Typography variant="caption" color="text.secondary">
                                          {question.difficulty ?? "Unrated"}
                                          {question.questionType ? ` · ${question.questionType.replaceAll("_", " ")}` : ""}
                                          {` · ${questionMarks} marks`}
                                          {` · ID: ${question.questionVersionId.slice(0, 8)}…`}
                                        </Typography>
                                      </Box>
                                      {alreadyAdded ? (
                                        <Chip size="small" color="success" label="Added" />
                                      ) : (
                                        <Button size="small" onClick={() => {
                                          setQuestionVersionId(question.questionVersionId);
                                          setQuestionSearchLabel(question.text?.trim() || question.questionVersionId);
                                          setQuestionDifficulty(question.difficulty ?? "");
                                          setQuestionType(question.questionType ?? "");
                                        }}>Use</Button>
                                      )}
                                    </Stack>
                                  </Box>
                                );
                              })}
                              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: "center" }}>
                                <TextField type="number" label="Questions to select" value={questionCount}
                                  onChange={(event) => setQuestionCount(Number(event.target.value))}
                                  slotProps={{ htmlInput: { min: 1, max: 100 } }} />
                                <Button variant="outlined" onClick={() => void autoSelectQuestions()}
                                  disabled={saving || questionCount < 1 || questionCount > 100}>
                                  Auto-select {questionCount} questions
                                </Button>
                              </Stack>
                            </Stack>
                          )}
                          <Autocomplete
                            freeSolo
                            options={bankQuestions}
                            getOptionLabel={(opt) => typeof opt === "string"
                              ? opt
                              : (opt.text?.trim() || opt.questionVersionId)}
                            filterOptions={(options, state) => {
                              const q = state.inputValue.trim().toLowerCase();
                              if (!q) return options;
                              return options.filter((opt) =>
                                opt.questionVersionId.toLowerCase().includes(q)
                                || (opt.text ?? "").toLowerCase().includes(q)
                                || (opt.questionType ?? "").toLowerCase().includes(q),
                              );
                            }}
                            inputValue={questionSearchLabel}
                            onInputChange={(_, newInput, reason) => {
                              setQuestionSearchLabel(newInput);
                              if (reason === "input") {
                                const exact = bankQuestions.find((b) => (b.text?.trim() || "") === newInput.trim());
                                setQuestionVersionId(exact ? exact.questionVersionId : newInput.trim());
                              }
                              if (reason === "clear") {
                                setQuestionVersionId("");
                              }
                            }}
                            onChange={(_, newValue) => {
                              if (typeof newValue === "string") {
                                setQuestionSearchLabel(newValue);
                                setQuestionVersionId(newValue);
                              } else if (newValue) {
                                setQuestionSearchLabel(newValue.text?.trim() || newValue.questionVersionId);
                                setQuestionVersionId(newValue.questionVersionId);
                                if (newValue.difficulty) setQuestionDifficulty(newValue.difficulty);
                                if (newValue.questionType) setQuestionType(newValue.questionType);
                              } else {
                                setQuestionSearchLabel("");
                                setQuestionVersionId("");
                              }
                            }}
                            renderOption={(props, option) => (
                              <Box component="li" {...props} key={option.questionVersionId}>
                                <Box>
                                  <Typography variant="body2" sx={{ fontWeight: 500 }}>
                                    {option.text?.trim() || "Untitled question"}
                                  </Typography>
                                  <Typography variant="caption" color="text.secondary">
                                    {option.difficulty ?? "Unrated"}
                                    {option.questionType ? ` · ${option.questionType.replaceAll("_", " ")}` : ""}
                                  </Typography>
                                </Box>
                              </Box>
                            )}
                            renderInput={(params) => (
                              <TextField
                                {...params}
                                label="Question name or version ID (Auto-Search)"
                                helperText={
                                  bankQuestions.find((q) => q.questionVersionId === questionVersionId)
                                    ? "Selected question ready to add."
                                    : "Type to search by question name/text or paste a published version UUID."
                                }
                              />
                            )}
                          />
                          <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                            <TextField type="number" label="Marks" fullWidth value={questionMarks}
                              onChange={(event) => setQuestionMarks(Number(event.target.value))}
                              slotProps={{ htmlInput: { min: 0.01, step: 0.01 } }} />
                            <TextField type="number" label="Negative marks" fullWidth value={questionNegativeMarks}
                              onChange={(event) => setQuestionNegativeMarks(Number(event.target.value))}
                              slotProps={{ htmlInput: { min: 0, step: 0.01 } }} />
                            <Button variant="outlined" onClick={() => void addPaperItem()}
                              disabled={saving || paperSnapshot.status !== "DRAFT"
                                || !questionVersionId.trim() || questionMarks <= 0 || questionNegativeMarks < 0}>
                              {saving ? <CircularProgress size={20} /> : "Add question"}
                            </Button>
                          </Stack>
                          <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                            <Typography variant="subtitle1" sx={{ flexGrow: 1, fontWeight: 700 }}>
                              Paper preview ({paperItems.length} questions · {totalPaperMarks} marks)
                            </Typography>
                            <Button variant="outlined" onClick={() => void validatePaper()}
                              disabled={saving || paperSnapshot.status !== "DRAFT"}>
                              Validate paper
                            </Button>
                            <Button onClick={() => void refreshPaperPreview()} disabled={saving}>
                              Refresh preview
                            </Button>
                          </Stack>
                          {paperSections.map((section) => {
                            const sectionItems = paperItems
                              .filter((item) => item.sectionId === section.id)
                              .sort((a, b) => a.sequence - b.sequence);
                            const sectionMarks = sectionItems
                              .reduce((total, item) => total + Number(item.marks), 0);
                            return (
                              <Box key={section.id} sx={{ border: 1, borderColor: "divider", borderRadius: 2, p: 1.5, bgcolor: "#F8FAFC" }}>
                                <Typography variant="subtitle2">
                                  {section.sequence}. {section.name} · {sectionItems.length}
                                  {section.questionCount > 0 ? ` / ${section.questionCount}` : ""} questions · {sectionMarks}
                                  {Number(section.totalMarks) > 0 ? ` / ${section.totalMarks}` : ""} marks
                                  {section.negativeMarking ? " · Negative marking" : ""}
                                </Typography>
                                <Stack spacing={1} sx={{ mt: 1 }}>
                                  {sectionItems.map((item) => (
                                    <Box key={item.id} sx={{ borderTop: 1, borderColor: "divider", pt: 1 }}>
                                      <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                                        <Box sx={{ flexGrow: 1, minWidth: 0 }}>
                                          <Typography variant="body2" component="div" sx={{ overflowWrap: "anywhere" }}>
                                            {item.sequence}.{" "}
                                            <PaperQuestionText examId={paperExam.id} snapshotId={paperSnapshot.id}
                                              questionVersionId={item.questionVersionId} />
                                          </Typography>
                                          <Typography variant="caption" color="text.secondary">
                                            {item.marks} marks
                                            {Number(item.negativeMarks) > 0 ? ` · −${item.negativeMarks} negative` : ""}
                                            {item.difficulty ? ` · ${item.difficulty}` : ""}
                                            {item.questionType ? ` · ${item.questionType.replaceAll("_", " ")}` : ""}
                                          </Typography>
                                        </Box>
                                        {paperSnapshot.status === "DRAFT" && (
                                          <Button size="small" color="error" onClick={() => void removePaperItem(item)}>
                                            Remove
                                          </Button>
                                        )}
                                      </Stack>
                                    </Box>
                                  ))}
                                  {sectionItems.length === 0 && (
                                    <Typography variant="body2" color="text.secondary">No questions assigned.</Typography>
                                  )}
                                </Stack>
                              </Box>
                            );
                          })}
                        </>
                        );
                      })()}
                    </>
                  )}
                </Stack>
              </Box>
            )}

            {scheduleExam && (
              <Box
                id="exam-schedules-flow"
                component="section"
                sx={{
                  py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 4, border: 1,
                  borderColor: "primary.light", bgcolor: "background.paper",
                  boxShadow: "0 12px 32px rgba(23,54,83,.09)",
                }}
              >
                <Stack spacing={2.5}>
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}
                    sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
                    <Box>
                      <Chip size="small" color="primary" variant="outlined" label="SCHEDULES FLOW" sx={{ mb: 0.5 }} />
                      <Typography variant="h5" sx={{ fontWeight: 700 }}>Schedules — {scheduleExam.name}</Typography>
                    </Box>
                    <Stack direction="row" spacing={1}>
                      <Button variant="outlined" onClick={() => setScheduleExam(null)}>← Back to list</Button>
                      <Button variant="contained" onClick={() => void createSchedule()}
                        disabled={saving || !schedulesLoaded || !scheduleStart || !scheduleEnd || !!overlappingSchedule
                          || !Number.isFinite(startMillis) || !Number.isFinite(endMillis) || startMillis >= endMillis}>
                        {saving ? <CircularProgress size={20} /> : "Add schedule"}
                      </Button>
                    </Stack>
                  </Stack>
                  {error && <Alert severity="error">{error}</Alert>}
                  {scheduleSuccess && <Alert severity="success">{scheduleSuccess}</Alert>}
                  {schedulesLoaded && schedules.some((schedule) => schedule.status === "SCHEDULED"
                    && new Date(schedule.endTime).getTime() > Date.now()) && (
                    <Alert severity="info">An upcoming or active schedule already exists. You do not need to add another to publish.</Alert>
                  )}
                  <Stack spacing={1.25}>
                    {schedules.map((schedule) => (
                      <Box key={schedule.id} sx={{ border: 1, borderColor: "divider", borderRadius: 2, p: 1.5, bgcolor: "#F8FAFC" }}>
                        <Typography sx={{ fontWeight: 600 }}>
                          {new Date(schedule.startTime).toLocaleString()} – {new Date(schedule.endTime).toLocaleString()}
                        </Typography>
                        <Stack direction="row" spacing={1} sx={{ alignItems: "center", mt: 0.5 }}>
                          <Chip size="small" label={schedule.status} />
                          <Typography variant="caption">{schedule.timeZone}{schedule.lateEntryAllowed ? " · late entry allowed" : ""}</Typography>
                          {schedule.status === "SCHEDULED" && new Date(schedule.startTime).getTime() > Date.now() && (
                            <Button size="small" color="error" onClick={() => void cancelSchedule(schedule)}>Cancel schedule</Button>
                          )}
                        </Stack>
                      </Box>
                    ))}
                  </Stack>
                  <Box sx={{ p: 2, border: 1, borderColor: "divider", borderRadius: 3, bgcolor: "#F8FAFC" }}>
                    <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 1.5 }}>Add a schedule</Typography>
                    <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                      <TextField type="datetime-local" fullWidth label="Start time" value={scheduleStart}
                        onChange={(event) => setScheduleStart(event.target.value)} slotProps={{ inputLabel: { shrink: true } }} />
                      <TextField type="datetime-local" fullWidth label="End time" value={scheduleEnd}
                        onChange={(event) => setScheduleEnd(event.target.value)} slotProps={{ inputLabel: { shrink: true } }} />
                      <FormControl sx={{ minWidth: 160 }}>
                        <InputLabel id="late-entry-label">Late entry</InputLabel>
                        <Select labelId="late-entry-label" label="Late entry" value={lateEntryAllowed ? "yes" : "no"}
                          onChange={(event) => setLateEntryAllowed(event.target.value === "yes")}>
                          <MenuItem value="no">Not allowed</MenuItem>
                          <MenuItem value="yes">Allowed</MenuItem>
                        </Select>
                      </FormControl>
                    </Stack>
                    {overlappingSchedule && (
                      <Alert severity="warning" sx={{ mt: 1.5 }}>
                        This overlaps the existing schedule from {new Date(overlappingSchedule.startTime).toLocaleString()}
                        {" to "}{new Date(overlappingSchedule.endTime).toLocaleString()}. Choose another time or use the existing schedule.
                      </Alert>
                    )}
                  </Box>
                </Stack>
              </Box>
            )}

            {auditExam && (
              <Box
                id="exam-audit-flow"
                component="section"
                sx={{
                  py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 4, border: 1,
                  borderColor: "primary.light", bgcolor: "background.paper",
                  boxShadow: "0 12px 32px rgba(23,54,83,.09)",
                }}
              >
                <Stack spacing={2.5}>
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}
                    sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
                    <Box>
                      <Chip size="small" color="primary" variant="outlined" label="AUDIT HISTORY" sx={{ mb: 0.5 }} />
                      <Typography variant="h5" sx={{ fontWeight: 700 }}>Audit history — {auditExam.name}</Typography>
                    </Box>
                    <Button variant="outlined" onClick={() => setAuditExam(null)}>← Back to list</Button>
                  </Stack>
                  {(() => {
                    const creator = resolveActor(auditExam.createdBy);
                    const submitEntry = auditLogs.find((l) => l.action.includes("SUBMIT"));
                    const approveEntry = auditLogs.find((l) => l.action.includes("APPROV"));
                    const latestEntry = auditLogs[0];
                    const timelineSteps: WorkflowTimelineStep[] = auditLogs
                      .slice()
                      .reverse()
                      .map((entry, idx) => {
                        const actor = resolveActor(entry.performedBy);
                        const reasonText =
                          entry.newValues && typeof entry.newValues === "object" && "reason" in entry.newValues
                            ? String((entry.newValues as Record<string, unknown>).reason ?? "")
                            : "";
                        return {
                          stepNumber: idx + 1,
                          stepName: entry.action.replaceAll("_", " "),
                          performedByName: actor?.name ?? entry.performedBy,
                          performedByEmail: actor?.email,
                          performedByRole: actor?.roleLabel,
                          action: entry.action,
                          timestamp: entry.createdAt,
                          comments: reasonText || undefined,
                          status: entry.action.includes("RETURN") || entry.action.includes("REJECT")
                            ? "RETURNED"
                            : entry.action.includes("CANCEL")
                              ? "CANCELLED"
                              : "COMPLETED",
                        };
                      });
                    return (
                      <>
                        <RecordOwnershipDetails
                          universityName={activeUniversityName || undefined}
                          currentStatus={auditExam.status}
                          pendingWith={
                            auditExam.status === "READY_FOR_REVIEW"
                              ? "Exam Controller or University Admin"
                              : auditExam.status === "APPROVED"
                                ? "Ready to publish"
                                : auditExam.status === "DRAFT"
                                  ? "Exam Author (Draft)"
                                  : undefined
                          }
                          createdBy={creator ? { actor: creator, timestamp: auditExam.createdAt } : undefined}
                          submittedBy={
                            auditExam.submittedBy || submitEntry
                              ? {
                                  actor: resolveActor(auditExam.submittedBy ?? submitEntry?.performedBy),
                                  timestamp: auditExam.submittedAt ?? submitEntry?.createdAt,
                                }
                              : undefined
                          }
                          reviewedBy={
                            auditExam.reviewedBy
                              ? {
                                  actor: resolveActor(auditExam.reviewedBy),
                                  timestamp: auditExam.reviewedAt,
                                  comments: auditExam.returnReason,
                                }
                              : undefined
                          }
                          approvedBy={
                            auditExam.approvedBy || approveEntry
                              ? {
                                  actor: resolveActor(auditExam.approvedBy ?? approveEntry?.performedBy),
                                  timestamp: approveEntry?.createdAt,
                                  comments: auditExam.approvalComment,
                                }
                              : undefined
                          }
                          lastAction={
                            latestEntry
                              ? {
                                  action: latestEntry.action,
                                  performedBy: resolveActor(latestEntry.performedBy),
                                  timestamp: latestEntry.createdAt,
                                }
                              : null
                          }
                        />
                        {timelineSteps.length > 0 && (
                          <WorkflowTimeline
                            title="Examination Approval Journey"
                            steps={timelineSteps}
                            currentStatus={auditExam.status}
                            pendingWith={
                              auditExam.status === "READY_FOR_REVIEW"
                                ? "Exam Controller or University Admin"
                                : auditExam.status === "APPROVED"
                                  ? "Ready to publish"
                                  : auditExam.status === "DRAFT"
                                    ? "Exam Author (Draft)"
                                    : undefined
                            }
                            createdBy={creator}
                            submittedBy={resolveActor(auditExam.submittedBy ?? submitEntry?.performedBy)}
                            submittedAt={auditExam.submittedAt ?? submitEntry?.createdAt}
                          />
                        )}
                      </>
                    );
                  })()}
                  {auditLogs.length === 0 ? (
                    <Alert severity="info">No audit entries are available for this examination.</Alert>
                  ) : auditLogs.map((entry) => {
                    const entryActor = resolveActor(entry.performedBy);
                    return (
                    <Box key={entry.id} sx={{ border: 1, borderColor: "divider", borderRadius: 2, p: 1.5, bgcolor: "#F8FAFC" }}>
                      <Stack direction={{ xs: "column", sm: "row" }} spacing={1}>
                        <Typography variant="subtitle2" sx={{ flexGrow: 1 }}>{entry.action.replaceAll("_", " ")}</Typography>
                        <Typography variant="caption" color="text.secondary">
                          {new Date(entry.createdAt).toLocaleString()}
                        </Typography>
                      </Stack>
                      <Typography variant="caption" color="text.secondary">
                        Performed by <strong>{entryActor?.name ?? entry.performedBy}</strong>
                        {entryActor?.email ? ` (${entryActor.email})` : ""}
                        {entryActor?.roleLabel && entryActor.roleLabel !== "—" ? ` · ${entryActor.roleLabel}` : ""}
                      </Typography>
                      {(() => {
                        const JACKSON_META = new Set([
                          "array", "bigDecimal", "bigInteger", "binary", "boolean", "containerNode",
                          "double", "empty", "float", "floatingPointNumber", "int", "integralNumber",
                          "long", "missingNode", "nodeType", "null", "number", "object", "pojo",
                          "short", "textual", "valueNode",
                        ]);
                        const cleanObj = (val: unknown): Record<string, unknown> => {
                          if (!val || typeof val !== "object" || Array.isArray(val)) return {};
                          return Object.fromEntries(
                            Object.entries(val as Record<string, unknown>).filter(([k]) => !JACKSON_META.has(k)),
                          );
                        };
                        const before = cleanObj(entry.oldValues);
                        const after = cleanObj(entry.newValues);
                        const keys = Array.from(new Set([...Object.keys(before), ...Object.keys(after)]));
                        if (keys.length === 0) return null;
                        const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
                        const labelFor = (key: string): string => {
                          if (key === "sectionId" || key === "section_id") return "Section";
                          if (key === "questionVersionId" || key === "question_version_id") return "Question";
                          if (key === "snapshotId" || key === "snapshot_id") return "Paper Snapshot";
                          return key
                            .replace(/([A-Z])/g, " $1")
                            .replaceAll("_", " ")
                            .replace(/^./, (c) => c.toUpperCase());
                        };
                        const formatAuditValue = (key: string, v: unknown): string => {
                          if (v === undefined || v === null || v === "") return "—";
                          if (typeof v !== "string") return String(v);
                          if ((key === "sectionId" || key === "section_id") && auditLookup.sections[v]) {
                            return auditLookup.sections[v];
                          }
                          if ((key === "questionVersionId" || key === "question_version_id") && auditLookup.questions[v]) {
                            return auditLookup.questions[v];
                          }
                          if ((key === "snapshotId" || key === "snapshot_id") && auditLookup.snapshots[v]) {
                            return auditLookup.snapshots[v];
                          }
                          if (UUID_RE.test(v)) return `Ref #${v.slice(0, 8)}`;
                          return v.replaceAll("_", " ");
                        };
                        return (
                          <Stack spacing={0.5} sx={{ mt: 1 }}>
                            {keys.map((key) => {
                              const label = labelFor(key);
                              const oldVal = before[key];
                              const newVal = after[key];
                              return (
                                <Typography key={key} variant="caption" color="text.secondary">
                                  <strong>{label}:</strong>{" "}
                                  {oldVal !== undefined && newVal !== undefined && oldVal !== newVal
                                    ? `${formatAuditValue(key, oldVal)} → ${formatAuditValue(key, newVal)}`
                                    : formatAuditValue(key, newVal ?? oldVal)}
                                </Typography>
                              );
                            })}
                          </Stack>
                        );
                      })()}
                    </Box>
                    );
                  })}
                </Stack>
              </Box>
            )}
              </Stack>
            </Box>
          )}

          {error && <Alert severity="error">{error}</Alert>}
          {success && <Alert severity="success">{success}</Alert>}

          <Box id="exam-setup-guide" sx={{
            py: { xs: 2.5, sm: 3 }, px: { xs: 2.5, sm: 4 }, border: 1, borderColor: "divider",
            borderRadius: 3, bgcolor: "background.paper", boxShadow: "0 4px 16px rgba(30,41,59,.035)",
          }}>
            <Stack spacing={1.5}>
              <Box>
                <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                  <Box sx={{
                    width: 30, height: 30, borderRadius: 2, display: "grid", placeItems: "center",
                    bgcolor: "secondary.light", color: "secondary.dark", fontWeight: 800,
                  }}>✦</Box>
                  <Typography variant="h6">{isProctor ? "Live Proctoring Workflow" : "Create an examination in 6 steps"}</Typography>
                </Stack>
                <Typography variant="body2" color="text.secondary">
                  {isProctor
                    ? "Select any published examination below and click Live Monitoring or Technical reports."
                    : "Start with a draft, then complete each setup area before sending it for review."}
                </Typography>
              </Box>
              <PageGuideCard
                title="How Examinations Work & Who Can Approve"
                purpose="Create, configure sections, attach approved Question Paper versions, set proctoring/attempt settings, schedule, validate, and publish university examinations."
                rules="Draft → Ready for Review → Approved → Published. Passing marks cannot exceed total paper marks. Self-approval is strictly prohibited."
                approvers="Exam Controller or University Admin (independent of the draft creator)."
              />
              <Stepper alternativeLabel activeStep={-1} sx={{
                overflowX: "auto", px: { xs: 0, sm: 1 },
                "& .MuiStepLabel-label": { typography: "caption", mt: 0.5 },
                "& .MuiStepIcon-root": { color: "#B8C9D9" },
                "& .MuiStepIcon-root.Mui-active, & .MuiStepIcon-root.Mui-completed": { color: "secondary.main" },
                "& .MuiStepConnector-line": { borderColor: "#DCE5EE" },
              }}>
                {EXAM_SETUP_STEPS.map((step, index) => (
                  <Step key={step}>
                    <Tooltip title={[
                      "Enter the exam name, code, category, duration and passing marks.",
                      "Break the exam into ordered sections such as topics or subjects.",
                      "Choose published questions from the Question Bank and set marks.",
                      "Configure attempts, navigation, proctoring and result visibility.",
                      "Set the date, time zone and late-entry policy.",
                      "Submit for approval. An administrator can then publish the exam.",
                    ][index]}>
                      <StepLabel>{step}</StepLabel>
                    </Tooltip>
                  </Step>
                ))}
              </Stepper>
            </Stack>
          </Box>

          <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
            {[
              { label: "Visible exams", value: exams.length, status: "ALL" },
              { label: "Drafts on page", value: exams.filter((exam) => exam.status === "DRAFT").length, status: "DRAFT" },
              { label: "Published on page", value: exams.filter((exam) => exam.status === "PUBLISHED").length, status: "PUBLISHED" },
            ].map((item) => (
              <Button key={item.status} variant="outlined" color="inherit"
                onClick={() => { setPage(0); setStatusFilter(item.status); }}
                aria-label={`Show ${item.label.toLowerCase()}: ${item.value}`}
                sx={{
                  justifyContent: "space-between", flex: 1, px: { xs: 2.5, sm: 3 }, py: 1.75,
                  borderColor: statusFilter === item.status ? "primary.light" : "divider",
                  bgcolor: statusFilter === item.status ? "#FEF2F2" : "background.paper",
                  boxShadow: "0 3px 12px rgba(30,41,59,.035)",
                  "&:hover": { borderColor: "secondary.main", bgcolor: "#FFFBEB", transform: "translateY(-1px)" },
                  transition: "box-shadow .18s ease, border-color .18s ease",
                }}>
                <Typography variant="body2" color="text.secondary">{item.label}</Typography>
                <Typography variant="h6" color="text.primary">{item.value}</Typography>
              </Button>
            ))}
          </Stack>

          <ExamUnifiedToolbar
            search={search}
            onSearchChange={(val) => { setPage(0); setSearch(val); }}
            onRefresh={() => { setError(""); setLoading(true); void loadData(); }}
          />
          <Stack direction={{ xs: "column", lg: "row" }} spacing={1.5} sx={{ display: "none" }}>
            <TextField
              label="Search by name or code"
              size="small"
              value={search}
              onChange={(event) => { setPage(0); setSearch(event.target.value); }}
              fullWidth
            />
            <FormControl size="small" sx={{ minWidth: 200 }}>
              <InputLabel id="admin-exam-status-label">Status</InputLabel>
              <Select
                labelId="admin-exam-status-label"
                label="Status"
                value={statusFilter}
                onChange={(event) => { setPage(0); setStatusFilter(event.target.value); }}
              >
                <MenuItem value="ALL">All statuses</MenuItem>
                {EXAM_STATUSES.map((status) => <MenuItem key={status} value={status}>{status.replaceAll("_", " ")}</MenuItem>)}
              </Select>
            </FormControl>
            <FormControl size="small" sx={{ minWidth: 150 }}>
              <InputLabel id="exam-type-filter">Type</InputLabel>
              <Select labelId="exam-type-filter" label="Type" value={typeFilter}
                onChange={(event) => { setPage(0); setTypeFilter(event.target.value); }}>
                <MenuItem value="ALL">All types</MenuItem>
                {["OBJECTIVE", "DESCRIPTIVE", "MIXED", "CODING"].map((item) => <MenuItem key={item} value={item}>{item}</MenuItem>)}
              </Select>
            </FormControl>
            <FormControl size="small" sx={{ minWidth: 140 }}>
              <InputLabel id="exam-mode-filter">Mode</InputLabel>
              <Select labelId="exam-mode-filter" label="Mode" value={modeFilter}
                onChange={(event) => { setPage(0); setModeFilter(event.target.value); }}>
                <MenuItem value="ALL">All modes</MenuItem>
                {["ONLINE", "OFFLINE", "HYBRID"].map((item) => <MenuItem key={item} value={item}>{item}</MenuItem>)}
              </Select>
            </FormControl>
            <FormControl size="small" sx={{ minWidth: 190 }}>
              <InputLabel id="exam-category-filter">Category</InputLabel>
              <Select labelId="exam-category-filter" label="Category" value={categoryFilter}
                onChange={(event) => { setPage(0); setCategoryFilter(event.target.value); }}>
                <MenuItem value="ALL">All categories</MenuItem>
                {categories.map((category) => <MenuItem key={category.id} value={category.id}>{category.name}</MenuItem>)}
              </Select>
            </FormControl>
            <Tooltip title="Reload examinations and categories">
              <span>
                <Button onClick={() => { setError(""); setLoading(true); void loadData(); }} disabled={loading}>
                  Refresh
                </Button>
              </span>
            </Tooltip>
          </Stack>

          {loading ? (
            <Box role="status" sx={{ py: 5, display: "flex", justifyContent: "center" }}>
              <CircularProgress />
            </Box>
          ) : visibleExams.length === 0 ? (
            <Alert severity="info">No examinations match this view. Create an examination to get started.</Alert>
          ) : (
            <Stack spacing={1.5}>
              {visibleExams.map((exam) => (
                <Box key={exam.id} sx={{
                  position: "relative", overflow: "hidden", border: 1, borderColor: "divider",
                  borderRadius: 3, py: { xs: 2.5, sm: 3 }, px: { xs: 2.5, sm: 4 }, bgcolor: "background.paper",
                  boxShadow: "0 3px 12px rgba(30,41,59,.035)",
                  transition: "all .18s ease",
                  "&::before": {
                    content: '""', position: "absolute", inset: "0 auto 0 0", width: 4,
                    bgcolor: exam.status === "PUBLISHED" ? "success.main"
                      : exam.status === "DRAFT" ? "primary.light"
                        : exam.status === "CANCELLED" ? "error.main" : "secondary.main",
                  },
                  "&:hover, &:focus-within": {
                    borderColor: "primary.light", boxShadow: "0 8px 22px rgba(30,41,59,.09)",
                  },
                }}>
                  <Box sx={{
                    display: "grid", gridTemplateColumns: { xs: "minmax(0, 1fr)", lg: "minmax(0, 1fr) minmax(0, 690px)" },
                    alignItems: "center", gap: 2,
                  }}>
                    <Box sx={{ minWidth: 0 }}>
                      <Stack direction="row" spacing={1} useFlexGap sx={{ alignItems: "center", flexWrap: "wrap" }}>
                        <Typography variant="h6" sx={{ overflowWrap: "anywhere" }}>{exam.name}</Typography>
                        <Chip size="small" color={exam.status === "PUBLISHED" ? "success"
                          : exam.status === "DRAFT" ? "default"
                            : exam.status === "CANCELLED" ? "error" : "primary"}
                          label={exam.status.replaceAll("_", " ")}
                          sx={{ fontWeight: 700, letterSpacing: ".02em" }} />
                        {exam.status === "APPROVED" && readinessMap[exam.id] && (() => {
                          const r = readinessMap[exam.id];
                          const firstFail = r.checks.find((c) => c.status === "FAILED");
                          return (
                            <Chip
                              size="small"
                              variant="outlined"
                              color={r.ready ? "success" : "warning"}
                              label={r.ready ? "✓ Publication Ready" : `! Missing: ${firstFail?.name ?? "Prerequisites"}`}
                              onClick={() => setReadinessView({ exam, result: r })}
                              sx={{ fontWeight: 600, cursor: "pointer" }}
                            />
                          );
                        })()}
                      </Stack>
                      <Typography variant="body2" color="text.secondary" sx={{ overflowWrap: "anywhere" }}>
                        {exam.code} · {exam.type} · {exam.mode} · {exam.durationMinutes} min · Pass: {exam.passingMarks}
                      </Typography>
                      {(() => {
                        const creator = resolveActor(exam.createdBy);
                        const approver = resolveActor(exam.approvedBy);
                        if (!creator && !approver) return null;
                        return (
                          <Stack direction="row" spacing={1.25} useFlexGap sx={{ mt: 0.75, flexWrap: "wrap", alignItems: "center" }}>
                            {creator && (
                              <Typography variant="caption" color="text.secondary">
                                Created by <strong>{creator.name}</strong>
                                {creator.roleLabel !== "—" ? ` (${creator.roleLabel})` : ""}
                                {exam.createdAt ? ` · ${new Date(exam.createdAt).toLocaleDateString()}` : ""}
                              </Typography>
                            )}
                            {approver && (
                              <Typography variant="caption" color="success.main">
                                Approved by <strong>{approver.name}</strong>
                              </Typography>
                            )}
                          </Stack>
                        );
                      })()}
                    </Box>
                    <Box role="group" aria-label={`Actions for ${exam.name}`} sx={{
                      display: "grid", gridTemplateColumns: {
                        xs: "repeat(2, minmax(0, 1fr))", sm: "repeat(3, minmax(0, 1fr))",
                        lg: "repeat(5, minmax(0, 1fr))",
                      },
                      gap: 0.75,
                      "& .MuiButton-root": {
                        width: "100%", minWidth: 0, minHeight: 44, px: 1, lineHeight: 1.25,
                        textAlign: "center", overflowWrap: "anywhere",
                      },
                      "& .MuiButton-text": {
                        border: "1px solid", borderColor: "divider", bgcolor: "background.paper",
                        "&:hover": { borderColor: "currentColor", bgcolor: "action.hover" },
                      },
                    }}>
                      {exam.status === "DRAFT" && (
                        <>
                            <Tooltip title="Step 1: edit exam details">
                              <Button size="small" onClick={() => startEdit(exam)}>Edit details</Button>
                            </Tooltip>
                            <Tooltip title="Step 2: add and order exam sections">
                              <Button size="small" onClick={() => void openSections(exam)}>Sections</Button>
                            </Tooltip>
                            <Tooltip title="Step 3: select published questions and build the paper">
                              <Button size="small" onClick={() => void openPaper(exam)}>Question paper</Button>
                            </Tooltip>
                            <Tooltip title="Step 4: configure attempts, proctoring and candidate experience">
                              <Button size="small" onClick={() => void openSettings(exam)}>Settings</Button>
                            </Tooltip>
                            <Tooltip title="Step 5: set when candidates can take the exam">
                              <Button size="small" onClick={() => void openSchedules(exam)}>Schedule</Button>
                            </Tooltip>
                            <Tooltip title="Step 6: send this draft for administrator review">
                              <Button size="small" variant="contained"
                                onClick={() => void performAction(exam, "submit-review")}>Submit for review</Button>
                            </Tooltip>
                            {isAdmin && (
                              <Tooltip title="Remove this draft from the list; its records and audit history are retained">
                                <Button size="small" color="error" onClick={() =>
                                  void performAction(exam, "delete", `Remove draft "${exam.name}"? Its records and audit history will be retained.`)
                                }>Delete</Button>
                              </Tooltip>
                            )}
                            <Tooltip title="View examination change history">
                              <Button size="small" onClick={() => void openAudit(exam)}>Audit</Button>
                            </Tooltip>
                        </>
                      )}
                        {exam.status === "READY_FOR_REVIEW" && (
                          <>
                            {isAdmin && (
                              <>
                                <Tooltip title="Approve this examination so it can be published">
                                  <Button size="small" variant="contained" color="success"
                                    onClick={() => openApprovalDialog(exam, "approve", {
                                      title: `Approve "${exam.name}"`,
                                      description: "Once approved, this examination can be scheduled and published to candidates.",
                                      confirmLabel: "Approve exam",
                                      confirmColor: "success",
                                      commentLabel: "Approval comments (optional)",
                                      commentPlaceholder: "Add any approval notes or conditions (recorded in audit history)...",
                                      requireComment: false,
                                    })}>
                                    Approve
                                  </Button>
                                </Tooltip>
                                <Tooltip title="Send this examination back to draft for changes">
                                  <Button size="small" variant="outlined" color="warning"
                                    onClick={() => openApprovalDialog(exam, "return-to-draft", {
                                      title: `Return "${exam.name}" to draft`,
                                      description: "The exam will move back to DRAFT so the author can make corrections and resubmit.",
                                      confirmLabel: "Return to draft",
                                      confirmColor: "warning",
                                      commentLabel: "Reason for returning to draft (required)",
                                      commentPlaceholder: "Specify what needs to be corrected before resubmission...",
                                      requireComment: true,
                                    })}>
                                    Return to draft
                                  </Button>
                                </Tooltip>
                              </>
                            )}
                            <Tooltip title="View examination change history">
                              <Button size="small" onClick={() => void openAudit(exam)}>Audit</Button>
                            </Tooltip>
                          </>
                        )}
                        {exam.status === "APPROVED" && (
                          <>
                            <Tooltip title="Review or update the exam schedule">
                              <Button size="small" onClick={() => void openSchedules(exam)}>Schedules</Button>
                            </Tooltip>
                            <Tooltip title="Check all publication prerequisites">
                              <Button size="small" variant="outlined" onClick={() => {
                                void api.get<ExamReadinessResult>(`/v1/exams/${exam.id}/readiness/publication`)
                                  .then(({ data }) => {
                                    setReadinessMap((prev) => ({ ...prev, [exam.id]: data }));
                                    setReadinessView({ exam, result: data });
                                  })
                                  .catch((err) => setError(messageFrom(err, "Could not load publication readiness.")));
                              }}>Readiness</Button>
                            </Tooltip>
                          </>
                        )}
                        {exam.status === "APPROVED" && isAdmin && (
                          <Tooltip title="Withdraw approval to edit the paper">
                            <Button size="small" onClick={() => openApprovalDialog(exam, "return-to-draft", {
                              title: `Return "${exam.name}" to draft`,
                              description: "Its approval will be withdrawn and it must be submitted and approved again.",
                              confirmLabel: "Return to draft",
                              confirmColor: "warning",
                              commentLabel: "Reason for returning to draft (required)",
                              commentPlaceholder: "Explain why approval is being withdrawn...",
                              requireComment: true,
                            })}>
                              Return to draft
                            </Button>
                          </Tooltip>
                        )}
                        {exam.status === "PUBLISHED" && isAdmin && (
                          <>
                            <Tooltip title="Stop accepting attempts and close this examination">
                              <Button size="small" color="warning" sx={{ gridColumn: { lg: "1" } }} onClick={() =>
                                openApprovalDialog(exam, "close", {
                                  title: `Close "${exam.name}"`,
                                  description: "Candidates will no longer be able to start new attempts.",
                                  confirmLabel: "Close exam",
                                  confirmColor: "warning",
                                  commentLabel: "Reason for closing (required)",
                                  requireComment: true,
                                })
                              }>Close</Button>
                            </Tooltip>
                            <Tooltip title="Cancel this published examination">
                              <Button size="small" color="error" sx={{ gridColumn: { lg: "2" } }} onClick={() =>
                                openApprovalDialog(exam, "cancel", {
                                  title: `Cancel "${exam.name}"`,
                                  description: "This examination will be marked as cancelled.",
                                  confirmLabel: "Cancel exam",
                                  confirmColor: "error",
                                  commentLabel: "Reason for cancellation (required)",
                                  requireComment: true,
                                })
                              }>Cancel</Button>
                            </Tooltip>
                          </>
                        )}
                        {canMonitor && ["PUBLISHED", "CLOSED", "CANCELLED", "ARCHIVED"].includes(exam.status) && (
                          <>
                            {isAdmin && (
                              <Button size="small" sx={{ gridColumn: { lg: "3" } }}
                                onClick={() => setResultsExam(exam)}>Submitted tests &amp; results</Button>
                            )}
                            <Button size="small" variant={isProctor ? "outlined" : "text"}
                              sx={{ gridColumn: { lg: isProctor ? "3" : "4" } }}
                              onClick={() => {
                                setIncidentsExam(exam);
                                window.scrollTo({ top: document.body.scrollHeight, behavior: "smooth" });
                              }}>Technical reports</Button>
                            <Button size="small" variant={isProctor ? "contained" : "text"}
                              sx={{ gridColumn: { lg: isProctor ? "4 / span 2" : "5" } }}
                              onClick={() => {
                                setConnectionsExam(exam);
                                window.scrollTo({ top: document.body.scrollHeight, behavior: "smooth" });
                              }}>{isProctor ? "Live monitoring" : "Connection status"}</Button>
                          </>
                        )}
                        {exam.status === "APPROVED" && isAdmin && (() => {
                          const pubReady = readinessMap[exam.id];
                          const blocked = Boolean(pubReady && !pubReady.ready);
                          const failedLabel = pubReady?.checks.filter((c) => c.status === "FAILED").map((c) => c.name).join(", ");
                          return (
                            <Tooltip title={blocked ? `Publication blocked. Missing: ${failedLabel}` : "Validate the exam and make it available to assigned candidates"}>
                              <span>
                                <Button size="small" variant="contained" disabled={blocked}
                                  onClick={() => openApprovalDialog(exam, "publish", {
                                    title: `Publish "${exam.name}"`,
                                    description: "The question paper will be validated before making the exam available to assigned candidates.",
                                    confirmLabel: "Publish exam",
                                    confirmColor: "success",
                                    commentLabel: "Publication comments (optional)",
                                    requireComment: false,
                                  })}>
                                  Publish exam
                                </Button>
                              </span>
                            </Tooltip>
                          );
                        })()}
                    </Box>
                  </Box>
                </Box>
              ))}
            </Stack>
          )}

          <PaginationBar
            totalItems={totalElements}
            page={page}
            pageSize={pageSize}
            onPageChange={setPage}
            onPageSizeChange={(nextSize) => {
              setPageSize(nextSize);
              setPage(0);
            }}
            pageSizeOptions={[5, 10, 20, 50]}
          />
        </Stack>
      </Container>

      <Box component="footer" sx={{
        borderTop: 1, borderColor: "rgba(255,255,255,.14)", bgcolor: "primary.dark", color: "white",
      }}>
        <Container maxWidth="lg" sx={{
          py: 2, display: "flex", alignItems: "center", justifyContent: "space-between",
          gap: 1, flexWrap: "wrap",
        }}>
          <Typography variant="body2" sx={{ color: "rgba(255,255,255,.72)" }}>
            Examination Management · Build, review and publish assessments
          </Typography>
          <Stack direction="row" spacing={1}>
            <Button size="small" color="inherit" onClick={() =>
              document.getElementById("exam-setup-guide")?.scrollIntoView({ behavior: "smooth" })
            }>View setup steps</Button>
            <Button size="small" color="inherit" onClick={() => window.scrollTo({ top: 0, behavior: "smooth" })}>
              Back to top
            </Button>
          </Stack>
        </Container>
      </Box>

      {resultsExam && <ExamResultsDialog exam={resultsExam} onClose={() => setResultsExam(null)}
        onPublished={() => void loadData()} />}
      {incidentsExam && <TechnicalIncidentsDialog examId={incidentsExam.id} examName={incidentsExam.name}
        onClose={() => setIncidentsExam(null)} />}
      {connectionsExam && <MonitoringConnectionsDialog examId={connectionsExam.id} examName={connectionsExam.name}
        onClose={() => setConnectionsExam(null)} />}
      <ApprovalActionDialog
        open={Boolean(approvalDialog)}
        config={approvalDialog?.config ?? null}
        busy={approvalBusy}
        onClose={() => setApprovalDialog(null)}
        onConfirm={(comment) => {
          if (approvalDialog) {
            void performAction(approvalDialog.exam, approvalDialog.action, undefined, comment);
          }
        }}
      />
      {readinessView && (
        <Box
          role="dialog"
          aria-modal="true"
          sx={{
            position: "fixed", inset: 0, zIndex: 1300, bgcolor: "rgba(15,23,42,.45)",
            display: "flex", alignItems: "center", justifyContent: "center", p: 2,
          }}
          onClick={() => setReadinessView(null)}
        >
          <Box sx={{ width: "100%", maxWidth: 640, maxHeight: "90vh", overflowY: "auto" }} onClick={(e) => e.stopPropagation()}>
            <Box sx={{ bgcolor: "background.paper", borderRadius: 3, p: 2.5, boxShadow: 24 }}>
              <Stack spacing={2}>
                <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center" }}>
                  <Typography variant="h6" sx={{ fontWeight: 700 }}>
                    Readiness — {readinessView.exam.name}
                  </Typography>
                  <Button size="small" onClick={() => setReadinessView(null)}>Close</Button>
                </Stack>
                <ExaminationReadinessChecklist
                  result={readinessView.result}
                  onAction={(requiredAction) => {
                    const ex = readinessView.exam;
                    setReadinessView(null);
                    if (requiredAction === "CONFIGURE_SCHEDULE") void openSchedules(ex);
                    else if (requiredAction === "CONFIGURE_SECTIONS") void openSections(ex);
                    else if (requiredAction === "CONFIGURE_SETTINGS") void openSettings(ex);
                    else if (requiredAction === "CONFIGURE_PAPER") void openPaper(ex);
                  }}
                />
              </Stack>
            </Box>
          </Box>
        </Box>
      )}


    </Box>
  );
}

function ExamUnifiedToolbar({
  search,
  onSearchChange,
  onRefresh,
}: {
  search: string;
  onSearchChange: (val: string) => void;
  onRefresh: () => void;
}) {
  const uq = useUnifiedQuery<Record<string, any>>({
    pageKey: "exam-management-exams",
    moduleKey: "exams",
    resourceKey: "exams",
    endpointBase: "/v1/exams",
    exportJobBase: "/v1/exports/jobs",
    initialPageSize: 10,
  });

  useEffect(() => {
    if (uq.searchText !== search) {
      onSearchChange(uq.searchText);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [uq.searchText]);

  return (
    <UnifiedFilterToolbar
      metadata={uq.metadata}
      searchInput={uq.searchInput}
      onSearchInputChange={uq.setSearchInput}
      onSearchSubmit={uq.submitSearchNow}
      filters={uq.filters}
      combinator={uq.combinator}
      onApplyFilters={uq.applyFilters}
      dateRange={uq.dateRange}
      onApplyDateRange={uq.applyDateRange}
      sort={uq.sort}
      onApplySort={uq.applySort}
      totalElements={uq.totalElements}
      selectedCount={uq.selectedIds.length}
      loading={uq.loading}
      exporting={uq.exporting}
      error={uq.error}
      notice={uq.notice}
      onDismissError={() => uq.setError("")}
      onDismissNotice={() => uq.setNotice("")}
      onClearAll={uq.clearAll}
      onRefresh={() => {
        void uq.refresh();
        onRefresh();
      }}
      presets={uq.presets}
      activePresetId={uq.activePresetId}
      onApplyPreset={uq.applyPreset}
      onSavePreset={uq.savePreset}
      onDeletePreset={uq.deletePreset}
      onSetDefaultPreset={uq.setDefaultPreset}
      onExport={uq.runExport}
      placeholder="Search exam name, code, type, mode, status..."
    />
  );
}