import { useCallback, useEffect, useMemo, useState } from "react";
import {
  Alert,
  Badge,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  CircularProgress,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Divider,
  Drawer,
  FormControlLabel,
  LinearProgress,
  MenuItem,
  Paper,
  Stack,
  Switch,
  Tab,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Tabs,
  TextField,
  Typography,
} from "@mui/material";
import { useAuthStore } from "../../shared/authStore";
import { useTenantStore } from "../../shared/tenantStore";
import { useUserDirectory } from "../../shared/useUserDirectory";
import type { ApiError } from "../../shared/api";
import AcademicSubjectPicker from "./AcademicSubjectPicker";
import SmartCodeAutocomplete from "../../shared/SmartCodeAutocomplete";
import {
  downloadProtectedFile,
  lmsApi,
  type AcademicStructureOption,
  type DashboardResponse,
  type EnrolmentOption,
  type InternalComponentEvidence,
  type LmsActivity,
  type LmsAnnouncement,
  type LmsApprovalHistory,
  type LmsAssignment,
  type LmsAuditEvent,
  type LmsContent,
  type LmsContentVersion,
  type LmsNotification,
  type LmsProgressItem,
  type LmsReportSummary,
  type LmsStudentAccess,
  type LmsSubmission,
  type LmsSupportRequest,
  type LmsSupportResponse,
  type SlmDispatch,
  type SlmMaterial,
  type SubjectProgressSummary,
} from "./lmsApi";

const AUTHOR_ROLES = new Set([
  "PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "UNIVERSITY_ADMIN", "ADMIN",
  "DEPARTMENT_ADMIN", "DEPARTMENT", "FACULTY",
]);
const APPROVER_ROLES = new Set([
  "PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "UNIVERSITY_ADMIN", "ADMIN",
  "DEPARTMENT_ADMIN", "DEPARTMENT",
]);
const REVIEW_ROLES = new Set([
  "PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "UNIVERSITY_ADMIN", "ADMIN",
  "DEPARTMENT_ADMIN", "DEPARTMENT", "FACULTY", "EXAMINER", "EVALUATOR",
]);
const REPORT_ROLES = new Set([
  "PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN",
  "UNIVERSITY_ADMIN", "ADMIN", "EXAM_CONTROLLER",
  "DEPARTMENT_ADMIN", "DEPARTMENT", "FACULTY", "EXAMINER", "EVALUATOR",
]);

function statusColor(status: string): "success" | "warning" | "error" | "info" | "default" {
  switch (status) {
    case "APPROVED":
    case "PUBLISHED":
    case "ACTIVE":
    case "DELIVERED":
    case "ACKNOWLEDGED":
    case "GRADED":
    case "RESOLVED":
      return "success";
    case "SUBMITTED":
    case "UNDER_REVIEW":
    case "IN_PROGRESS":
    case "DISPATCHED":
      return "info";
    case "RETURNED_FOR_CORRECTION":
    case "RETURNED_FOR_RESUBMIT":
    case "HOLD":
    case "REOPENED":
      return "warning";
    case "REJECTED":
    case "SUSPENDED":
    case "WITHDRAWN":
    case "EXPIRED":
    case "CLOSED":
    case "ARCHIVED":
      return "error";
    default:
      return "default";
  }
}

function csvCell(v: unknown): string {
  const s = v == null ? "" : String(v);
  const safe = /^[=+\-@\t\r]/.test(s) ? "'" + s : s;
  return `"${safe.replaceAll('"', '""')}"`;
}

export default function LmsPanelPage() {
  const role = useAuthStore((s) => s.role);
  const userId = useAuthStore((s) => s.userId);
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const { resolveActor } = useUserDirectory();

  const isStudent = role === "STUDENT";
  const canAuthor = Boolean(role && AUTHOR_ROLES.has(role));
  const canApprove = Boolean(role && APPROVER_ROLES.has(role));
  const canReview = Boolean(role && REVIEW_ROLES.has(role));
  const canReport = Boolean(role && REPORT_ROLES.has(role));

  const [tab, setTab] = useState(0);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [slmFilter, setSlmFilter] = useState("");
  const [supportFilter, setSupportFilter] = useState("");

  // Authoritative lookup lists (no duplicate masters)
  const [structures, setStructures] = useState<AcademicStructureOption[]>([]);
  const [subjectNames, setSubjectNames] = useState<Record<string, string>>({});
  const [enrolments, setEnrolments] = useState<EnrolmentOption[]>([]);

  const [dashboard, setDashboard] = useState<DashboardResponse | null>(null);
  const [slmList, setSlmList] = useState<SlmMaterial[]>([]);
  const [dispatches, setDispatches] = useState<SlmDispatch[]>([]);
  const [contentList, setContentList] = useState<LmsContent[]>([]);
  const [announcements, setAnnouncements] = useState<LmsAnnouncement[]>([]);
  const [activities, setActivities] = useState<LmsActivity[]>([]);
  const [assignments, setAssignments] = useState<LmsAssignment[]>([]);
  const [mySubmissions, setMySubmissions] = useState<LmsSubmission[]>([]);
  const [progressItems, setProgressItems] = useState<LmsProgressItem[]>([]);
  const [subjectProgress, setSubjectProgress] = useState<SubjectProgressSummary[]>([]);
  const [supportList, setSupportList] = useState<LmsSupportRequest[]>([]);
  const [accessRecords, setAccessRecords] = useState<LmsStudentAccess[]>([]);
  const [notifications, setNotifications] = useState<LmsNotification[]>([]);
  const [auditEvents, setAuditEvents] = useState<LmsAuditEvent[]>([]);
  const [reportSummary, setReportSummary] = useState<LmsReportSummary | null>(null);
  const [internalComponents, setInternalComponents] = useState<InternalComponentEvidence[]>([]);

  // Dialog & Drawer state
  const [notifOpen, setNotifOpen] = useState(false);
  const [historyDrawer, setHistoryDrawer] = useState<{ title: string; status: string; items: LmsApprovalHistory[] } | null>(null);
  const [versionDrawer, setVersionDrawer] = useState<{ title: string; items: LmsContentVersion[] } | null>(null);

  const [slmDialog, setSlmDialog] = useState<SlmMaterial | "new" | null>(null);
  const [slmForm, setSlmForm] = useState({ programmeStructureId: "", semesterId: "", subjectId: "", slmCode: "", title: "", description: "", materialFormat: "DIGITAL", editionLabel: "1.0" });
  const [reviewDialog, setReviewDialog] = useState<SlmMaterial | null>(null);
  const [reviewAction, setReviewAction] = useState("APPROVE");
  const [reviewRemarks, setReviewRemarks] = useState("");

  const [dispatchDialogOpen, setDispatchDialogOpen] = useState(false);
  const [dispatchForm, setDispatchForm] = useState({ slmId: "", enrolmentId: "", dispatchMode: "DIGITAL", trackingReference: "", courierName: "", dispatchAddress: "", remarks: "" });
  const [dispatchStatusDialog, setDispatchStatusDialog] = useState<SlmDispatch | null>(null);
  const [dispatchStatusForm, setDispatchStatusForm] = useState({ dispatchStatus: "DELIVERED", trackingReference: "", courierName: "", remarks: "" });
  const [dispatchDetailsDialog, setDispatchDetailsDialog] = useState<SlmDispatch | null>(null);

  const [contentDialog, setContentDialog] = useState<LmsContent | "new" | null>(null);
  const [contentForm, setContentForm] = useState({ programmeStructureId: "", semesterId: "", subjectId: "", unitNumber: "1", unitTitle: "Unit 1", title: "", description: "", resourceType: "PDF", externalUrl: "", changeNote: "" });

  const [annDialogOpen, setAnnDialogOpen] = useState(false);
  const [annForm, setAnnForm] = useState({ scopeType: "UNIVERSITY", programmeStructureId: "", semesterId: "", subjectId: "", title: "", body: "", priority: "NORMAL", pinned: false, expiresAt: "" });

  const [activityDialog, setActivityDialog] = useState<LmsActivity | "new" | null>(null);
  const [activityForm, setActivityForm] = useState({ programmeStructureId: "", semesterId: "", subjectId: "", title: "", activityType: "READING", instructions: "", mandatory: true, dueAt: "" });

  const [assignDialog, setAssignDialog] = useState<LmsAssignment | "new" | null>(null);
  const [assignForm, setAssignForm] = useState({ programmeStructureId: "", semesterId: "", subjectId: "", title: "", instructions: "", assignmentType: "INTERNAL_ASSIGNMENT", maxMarks: "20", weightagePct: "30", dueAt: "", allowLateSubmission: false, allowResubmission: true, maxAttempts: "2" });
  const [submitDialog, setSubmitDialog] = useState<LmsAssignment | null>(null);
  const [submitText, setSubmitText] = useState("");
  const [submitFile, setSubmitFile] = useState<File | null>(null);
  const [submissionsDrawer, setSubmissionsDrawer] = useState<{ assignment: LmsAssignment; items: LmsSubmission[] } | null>(null);
  const [gradeDialog, setGradeDialog] = useState<{ submission: LmsSubmission; maxMarks: number } | null>(null);
  const [gradeStatus, setGradeStatus] = useState("GRADED");
  const [gradeScore, setGradeScore] = useState("");
  const [gradeFeedback, setGradeFeedback] = useState("");

  const [supportDialogOpen, setSupportDialogOpen] = useState(false);
  const [supportForm, setSupportForm] = useState({ subjectId: "", category: "ACADEMIC_QUERY", subjectLine: "", description: "", priority: "NORMAL" });
  const [supportThread, setSupportThread] = useState<{ request: LmsSupportRequest; responses: LmsSupportResponse[] } | null>(null);
  const [replyText, setReplyText] = useState("");

  const [accessStatusDialog, setAccessStatusDialog] = useState<LmsStudentAccess | null>(null);
  const [accessStatusForm, setAccessStatusForm] = useState({ accessStatus: "HOLD", holdReason: "" });

  const completedSet = useMemo(
    () => new Set(progressItems.map((p) => `${p.itemType}:${p.itemId}`)),
    [progressItems],
  );

  const subjectLabel = useCallback(
    (subjectId: string | null | undefined) => {
      if (!subjectId) return "General";
      return subjectNames[subjectId] ?? `${subjectId.slice(0, 8)}…`;
    },
    [subjectNames],
  );

  const studentName = useCallback(
    (studentId: string | null | undefined) => {
      if (!studentId) return "—";
      return resolveActor(studentId, "STUDENT")?.name ?? `Student ${studentId.slice(0, 8)}`;
    },
    [resolveActor],
  );

  const studentEmail = useCallback(
    (studentId: string | null | undefined) => {
      if (!studentId) return "";
      return resolveActor(studentId, "STUDENT")?.email ?? "";
    },
    [resolveActor],
  );

  const slmById = useMemo(
    () => Object.fromEntries(slmList.map((s) => [s.id, s])),
    [slmList],
  );

  const approvedSlms = useMemo(
    () => slmList.filter((s) => s.approvalStatus === "APPROVED"),
    [slmList],
  );

  const loadAll = useCallback(async () => {
    if (!isStudent && !activeUniversityId && role !== "PLATFORM_SUPER_ADMIN" && role !== "SUPER_ADMIN") {
      setLoading(false);
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const [dash, notifs] = await Promise.all([
        lmsApi.dashboard(),
        lmsApi.myNotifications().catch(() => ({ content: [] as LmsNotification[] })),
      ]);
      setDashboard(dash);
      setNotifications(notifs.content);

      if (isStudent) {
        if (dash.access?.eligible) {
          const map: Record<string, string> = {};
          for (const s of dash.access.mappedSubjects ?? []) {
            map[s.subjectId] = `${s.subjectName} (${s.subjectCode})`;
          }
          setSubjectNames(map);

          const [slm, disp, cnt, ann, act, asg, subs, prog, subProg, sup] = await Promise.all([
            lmsApi.listSlmStudent(),
            lmsApi.myDispatches(),
            lmsApi.listContentStudent(),
            lmsApi.listAnnouncementsStudent(),
            lmsApi.listActivitiesStudent(),
            lmsApi.listAssignmentsStudent(),
            lmsApi.mySubmissions(),
            lmsApi.myProgress(),
            lmsApi.mySubjectProgress(),
            lmsApi.listSupport(supportFilter || undefined),
          ]);
          setSlmList(slm);
          setDispatches(disp);
          setContentList(cnt);
          setAnnouncements(ann);
          setActivities(act);
          setAssignments(asg);
          setMySubmissions(subs);
          setProgressItems(prog);
          setSubjectProgress(subProg);
          setSupportList(sup.content);
        }
      } else {
        const [slm, disp, cnt, ann, act, asg, sup, structs, mappings, enr] = await Promise.all([
          lmsApi.listSlmStaff(slmFilter || undefined),
          canApprove || canReport ? lmsApi.listDispatches() : Promise.resolve({ content: [] }),
          lmsApi.listContentStaff(),
          lmsApi.listAnnouncementsStaff(),
          lmsApi.listActivitiesStaff(),
          lmsApi.listAssignmentsStaff(),
          lmsApi.listSupport(supportFilter || undefined),
          lmsApi.listStructures().catch(() => [] as AcademicStructureOption[]),
          lmsApi.listSubjectMappings().catch(() => []),
          lmsApi.listEnrolments().catch(() => [] as EnrolmentOption[]),
        ]);
        setSlmList(slm.content);
        setDispatches(disp.content);
        setContentList(cnt.content);
        setAnnouncements(ann.content);
        setActivities(act.content);
        setAssignments(asg.content);
        setSupportList(sup.content);
        setStructures(structs);
        setEnrolments(enr);
        const map: Record<string, string> = {};
        for (const m of mappings) {
          map[m.subjectId] = `${m.subjectName} (${m.effectiveSubjectCode})`;
        }
        setSubjectNames(map);

        if (canReport) {
          const [rep, ev, acc, aud] = await Promise.all([
            lmsApi.reportSummary(),
            lmsApi.internalComponents(),
            lmsApi.listAccess().catch(() => ({ content: [] as LmsStudentAccess[] })),
            lmsApi.listAuditEvents().catch(() => ({ content: [] as LmsAuditEvent[] })),
          ]);
          setReportSummary(rep);
          setInternalComponents(ev);
          setAccessRecords(acc.content);
          setAuditEvents(aud.content);
        }
      }
    } catch (e) {
      const err = e as ApiError;
      setError(err.message || "Unable to load LMS Panel data. Ensure learning-management (port 8085) and api-gateway are running.");
    } finally {
      setLoading(false);
    }
  }, [activeUniversityId, canApprove, canReport, isStudent, role, slmFilter, supportFilter]);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  const runAction = async (fn: () => Promise<void>, successMsg: string) => {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await fn();
      setNotice(successMsg);
      await loadAll();
    } catch (e) {
      setError((e as ApiError).message || "Operation failed");
    } finally {
      setBusy(false);
    }
  };

  const exportInternalComponentsCsv = () => {
    const header = ["Enrolment Code", "Student Name", "Student Email", "Assignment", "Subject", "Type", "Internal Score", "Max Marks", "Weightage %", "Graded At"];
    const rows = internalComponents.map((e) => [
      e.enrolmentCode, studentName(e.studentId), studentEmail(e.studentId),
      e.assignmentTitle, subjectLabel(e.subjectId), e.assignmentType,
      e.internalScore, e.maxMarks, e.weightagePct, e.gradedAt,
    ]);
    const csv = [header, ...rows].map((r) => r.map(csvCell).join(",")).join("\n");
    const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = "lms-internal-components.csv";
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
  };

  if (loading) {
    return (
      <Stack spacing={2} sx={{ alignItems: "center", py: 8 }}>
        <CircularProgress size={32} aria-label="Loading LMS Panel" />
        <Typography color="text.secondary">Loading IIMT University LMS Panel…</Typography>
      </Stack>
    );
  }

  const accessBlocked = isStudent && dashboard?.access && !dashboard.access.eligible;

  return (
    <Stack spacing={3}>
      {/* Header */}
      <Stack direction={{ xs: "column", sm: "row" }} spacing={2} sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
        <Box>
          <Stack direction="row" spacing={1} sx={{ alignItems: "center", mb: 0.5, flexWrap: "wrap" }}>
            <Chip size="small" label="MODULE 2 · SECTION B" sx={{ bgcolor: "#FEF2F2", color: "#991B1B", fontWeight: 800, fontSize: "0.66rem" }} />
            <Chip size="small" label="LMS PANEL" sx={{ bgcolor: "#111827", color: "#F4A22E", fontWeight: 800, fontSize: "0.66rem" }} />
          </Stack>
          <Typography variant="h4" component="h1">Learning Management System</Typography>
          <Typography variant="body2" color="text.secondary">
            Approved Self-Learning Material (SLM), e-content, announcements, learning activities, internal assignments &amp; academic support.
          </Typography>
        </Box>
        <Stack direction="row" spacing={1} sx={{ flexShrink: 0, alignItems: "center" }}>
          <Badge badgeContent={dashboard?.unreadNotificationsCount ?? 0} color="error">
            <Button variant="outlined" sx={{ whiteSpace: "nowrap" }} onClick={() => setNotifOpen(true)}>Notifications</Button>
          </Badge>
          <Button variant="outlined" sx={{ whiteSpace: "nowrap" }} onClick={() => void loadAll()} disabled={busy}>Refresh LMS</Button>
        </Stack>
      </Stack>

      {error && <Alert severity="error" role="alert" onClose={() => setError(null)}>{error}</Alert>}
      {notice && <Alert severity="success" role="status" onClose={() => setNotice(null)}>{notice}</Alert>}

      {/* Student Enrolment Access Gate Banner */}
      {accessBlocked && dashboard?.access && (
        <Alert severity="warning" variant="outlined">
          <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
            LMS Access Locked — Academic Enrolment Verification Required
          </Typography>
          <Typography variant="body2">{dashboard.access.reason}</Typography>
          <Typography variant="caption" color="text.secondary" sx={{ display: "block", mt: 0.5 }}>
            Admission completion alone does not grant unrestricted LMS access. Enrolment status: <strong>{dashboard.access.enrolmentStatus}</strong> · Access status: <strong>{dashboard.access.accessStatus}</strong>
          </Typography>
        </Alert>
      )}

      {/* KPI Strip */}
      {dashboard && (
        <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: { xs: "repeat(2, 1fr)", md: "repeat(4, 1fr)" } }}>
          <Card><CardContent>
            <Typography variant="overline" color="text.secondary">Approved SLM</Typography>
            <Typography variant="h4">{dashboard.approvedSlmCount}</Typography>
          </CardContent></Card>
          <Card><CardContent>
            <Typography variant="overline" color="text.secondary">Published E-Content</Typography>
            <Typography variant="h4">{dashboard.publishedContentCount}</Typography>
          </CardContent></Card>
          <Card><CardContent>
            <Typography variant="overline" color="text.secondary">{isStudent ? "Study Progress" : "Pending SLM Approvals"}</Typography>
            <Typography variant="h4">{isStudent ? `${dashboard.overallProgressPct}%` : dashboard.pendingApprovalsCount}</Typography>
            {isStudent && <LinearProgress variant="determinate" value={dashboard.overallProgressPct} sx={{ mt: 1, height: 6, borderRadius: 3 }} />}
          </CardContent></Card>
          <Card><CardContent>
            <Typography variant="overline" color="text.secondary">{isStudent ? "Open Support Queries" : "Active Activities"}</Typography>
            <Typography variant="h4">{isStudent ? dashboard.openSupportCount : dashboard.activeActivitiesCount}</Typography>
          </CardContent></Card>
        </Box>
      )}

      {/* Per-Subject Progress Breakdown for Students */}
      {isStudent && !accessBlocked && subjectProgress.length > 0 && (
        <Paper variant="outlined" sx={{ p: 2.5, borderRadius: 3 }}>
          <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 1.5 }}>My Subject-Wise Learning Progress</Typography>
          <Box sx={{ display: "grid", gap: 1.5, gridTemplateColumns: { xs: "1fr", sm: "repeat(2, 1fr)", lg: "repeat(3, 1fr)" } }}>
            {subjectProgress.map((sp) => (
              <Box key={sp.subjectId} sx={{ p: 1.5, border: 1, borderColor: "divider", borderRadius: 2 }}>
                <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", gap: 1 }}>
                  <Typography variant="body2" sx={{ fontWeight: 700 }} noWrap>{subjectLabel(sp.subjectId)}</Typography>
                  <Typography variant="caption" sx={{ fontWeight: 700, color: "#C8102E" }}>{sp.progressPct}%</Typography>
                </Stack>
                <LinearProgress variant="determinate" value={sp.progressPct} sx={{ mt: 1, height: 6, borderRadius: 3 }} />
                <Typography variant="caption" color="text.secondary" sx={{ display: "block", mt: 0.5 }}>
                  {sp.completedItems} of {sp.totalItems} items completed
                </Typography>
              </Box>
            ))}
          </Box>
        </Paper>
      )}

      {/* Main LMS Tabs */}
      {!accessBlocked && (
        <Paper variant="outlined" sx={{ borderRadius: 3, overflow: "hidden" }}>
          <Tabs
            value={tab}
            onChange={(_, v) => setTab(v)}
            variant="scrollable"
            scrollButtons="auto"
            sx={{ px: 2, borderBottom: 1, borderColor: "divider", bgcolor: "#FAF8F7" }}
          >
            <Tab label="Study Material (SLM)" />
            <Tab label="E-Content & Resources" />
            <Tab label="Announcements" />
            <Tab label="Activities & Assignments" />
            <Tab label="Academic Support" />
            {canReport && <Tab label="Access & Provisioning" />}
            {canReport && <Tab label="Reports & Audit" />}
          </Tabs>

          <Box sx={{ p: { xs: 2, sm: 3 } }}>
            {/* TAB 0: SLM + Dispatches */}
            {tab === 0 && (
              <Stack spacing={3}>
                <Stack direction={{ xs: "column", sm: "row" }} sx={{ justifyContent: "space-between", alignItems: { sm: "center" }, gap: 1.5 }}>
                  <Box>
                    <Typography variant="h6">Approved Self-Learning Material (SLM)</Typography>
                    <Typography variant="body2" color="text.secondary">
                      Approval-gated: creators cannot self-approve, and only APPROVED SLM is visible or dispatchable to students.
                    </Typography>
                  </Box>
                  <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap", flexShrink: 0 }}>
                    {!isStudent && (
                      <TextField select size="small" label="Status" value={slmFilter} onChange={(e) => setSlmFilter(e.target.value)} sx={{ minWidth: 145 }}>
                        <MenuItem value="">All Statuses</MenuItem>
                        {["DRAFT", "SUBMITTED", "UNDER_REVIEW", "APPROVED", "RETURNED_FOR_CORRECTION", "REJECTED"].map((s) => (
                          <MenuItem key={s} value={s}>{s.replaceAll("_", " ")}</MenuItem>
                        ))}
                      </TextField>
                    )}
                    {canApprove && (
                      <Button variant="outlined" sx={{ whiteSpace: "nowrap" }} onClick={() => setDispatchDialogOpen(true)}>+ Dispatch SLM</Button>
                    )}
                    {canAuthor && (
                      <Button variant="contained" sx={{ whiteSpace: "nowrap" }} onClick={() => {
                        setSlmForm({ programmeStructureId: "", semesterId: "", subjectId: "", slmCode: "", title: "", description: "", materialFormat: "DIGITAL", editionLabel: "1.0" });
                        setSlmDialog("new");
                      }}>+ Create SLM Draft</Button>
                    )}
                  </Stack>
                </Stack>

                <TableContainer>
                  <Table size="small">
                    <TableHead>
                      <TableRow>
                        <TableCell>Code</TableCell>
                        <TableCell>Title &amp; Subject</TableCell>
                        <TableCell>Format</TableCell>
                        <TableCell>Status</TableCell>
                        <TableCell>File</TableCell>
                        <TableCell align="right">Actions</TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {slmList.length === 0 ? (
                        <TableRow><TableCell colSpan={6} align="center" sx={{ py: 4, color: "text.secondary" }}>No Self-Learning Material records found.</TableCell></TableRow>
                      ) : slmList.map((slm) => (
                        <TableRow key={slm.id} hover>
                          <TableCell sx={{ fontWeight: 700 }}>{slm.slmCode}</TableCell>
                          <TableCell>
                            <Typography variant="body2" sx={{ fontWeight: 600 }}>{slm.title}</Typography>
                            <Typography variant="caption" color="text.secondary" sx={{ display: "block" }}>
                              {subjectLabel(slm.subjectId)} · Ed. {slm.editionLabel}
                            </Typography>
                            {!isStudent && (
                              <Typography variant="caption" color="text.secondary" sx={{ display: "block" }}>
                                By {resolveActor(slm.createdBy)?.name ?? "—"}
                                {slm.approvedBy ? ` · Approved by ${resolveActor(slm.approvedBy)?.name ?? "—"}` : ""}
                              </Typography>
                            )}
                          </TableCell>
                          <TableCell><Chip size="small" label={slm.materialFormat} variant="outlined" /></TableCell>
                          <TableCell><Chip size="small" color={statusColor(slm.approvalStatus)} label={slm.approvalStatus.replaceAll("_", " ")} /></TableCell>
                          <TableCell>{slm.fileName ?? "—"}</TableCell>
                          <TableCell align="right">
                            <Stack direction="row" spacing={0.5} sx={{ justifyContent: "flex-end", flexWrap: "wrap" }}>
                              {slm.fileName && (
                                <Button size="small" onClick={() => void runAction(() => downloadProtectedFile(`/v1/lms/slm/${slm.id}/download`, slm.fileName!), "Download started")}>Download</Button>
                              )}
                              {isStudent && (
                                <Button size="small" color="success" disabled={completedSet.has(`SLM:${slm.id}`) || busy}
                                  onClick={() => void runAction(async () => {
                                    await lmsApi.markComplete({ programmeStructureId: slm.programmeStructureId, semesterId: slm.semesterId, subjectId: slm.subjectId, itemType: "SLM", itemId: slm.id });
                                  }, "SLM marked completed")}>
                                  {completedSet.has(`SLM:${slm.id}`) ? "Completed ✓" : "Mark Done"}
                                </Button>
                              )}
                              {canAuthor && ["DRAFT", "RETURNED_FOR_CORRECTION", "REJECTED"].includes(slm.approvalStatus) && (
                                <>
                                  <Button size="small" onClick={() => {
                                    setSlmForm({
                                      programmeStructureId: slm.programmeStructureId,
                                      semesterId: slm.semesterId,
                                      subjectId: slm.subjectId,
                                      slmCode: slm.slmCode,
                                      title: slm.title,
                                      description: slm.description ?? "",
                                      materialFormat: slm.materialFormat,
                                      editionLabel: slm.editionLabel,
                                    });
                                    setSlmDialog(slm);
                                  }}>Edit</Button>
                                  <Button size="small" component="label">
                                    Upload
                                    <input hidden type="file" onChange={(e) => {
                                      const f = e.target.files?.[0];
                                      if (f) void runAction(async () => { await lmsApi.uploadSlmFile(slm.id, f); }, "SLM file uploaded");
                                    }} />
                                  </Button>
                                  <Button size="small" variant="outlined" onClick={() => void runAction(async () => { await lmsApi.submitSlm(slm.id, "Submitted for review"); }, "SLM submitted for approval")}>Submit</Button>
                                </>
                              )}
                              {canApprove && ["SUBMITTED", "UNDER_REVIEW"].includes(slm.approvalStatus) && slm.createdBy !== userId && (
                                <Button size="small" variant="contained" onClick={() => { setReviewDialog(slm); setReviewAction("APPROVE"); setReviewRemarks(""); }}>Review</Button>
                              )}
                              {!isStudent && (
                                <Button size="small" onClick={async () => {
                                  const hist = await lmsApi.slmHistory(slm.id);
                                  setHistoryDrawer({ title: `${slm.slmCode} — ${slm.title}`, status: slm.approvalStatus, items: hist });
                                }}>History</Button>
                              )}
                            </Stack>
                          </TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </TableContainer>

                <Divider />
                <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>SLM Dispatch &amp; Receipt Tracking ({dispatches.length})</Typography>
                <TableContainer>
                  <Table size="small">
                    <TableHead>
                      <TableRow>
                        <TableCell>Enrolment &amp; Student</TableCell>
                        <TableCell>SLM Material</TableCell>
                        <TableCell>Mode &amp; Courier</TableCell>
                        <TableCell>Tracking &amp; Dates</TableCell>
                        <TableCell>Status</TableCell>
                        <TableCell align="right">Action</TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {dispatches.length === 0 ? (
                        <TableRow><TableCell colSpan={6} align="center" sx={{ py: 3, color: "text.secondary" }}>No dispatch records yet.</TableCell></TableRow>
                      ) : dispatches.map((d) => {
                        const mat = slmById[d.slmId];
                        return (
                          <TableRow key={d.id} hover>
                            <TableCell>
                              <Typography variant="body2" sx={{ fontWeight: 700 }}>{d.enrolmentCode}</Typography>
                              <Typography variant="caption" sx={{ display: "block", fontWeight: 600, color: "#18181B" }}>
                                {studentName(d.studentId)}
                              </Typography>
                              {studentEmail(d.studentId) && (
                                <Typography variant="caption" color="text.secondary" sx={{ display: "block" }}>
                                  {studentEmail(d.studentId)}
                                </Typography>
                              )}
                            </TableCell>
                            <TableCell>
                              <Typography variant="body2" sx={{ fontWeight: 600 }}>{mat?.slmCode ?? d.slmId.slice(0, 8)}</Typography>
                              <Typography variant="caption" color="text.secondary" sx={{ display: "block" }}>
                                {mat?.title ?? "—"}
                              </Typography>
                            </TableCell>
                            <TableCell>
                              <Chip size="small" label={d.dispatchMode} variant="outlined" />
                              {d.courierName && (
                                <Typography variant="caption" color="text.secondary" sx={{ display: "block", mt: 0.4 }}>
                                  {d.courierName}
                                </Typography>
                              )}
                            </TableCell>
                            <TableCell>
                              <Typography variant="body2" sx={{ fontWeight: 500 }}>{d.trackingReference ?? "—"}</Typography>
                              <Typography variant="caption" color="text.secondary" sx={{ display: "block" }}>
                                {d.acknowledgedAt
                                  ? `Ack: ${new Date(d.acknowledgedAt).toLocaleDateString()}`
                                  : d.deliveredAt
                                    ? `Del: ${new Date(d.deliveredAt).toLocaleDateString()}`
                                    : d.dispatchedAt
                                      ? `Sent: ${new Date(d.dispatchedAt).toLocaleDateString()}`
                                      : "—"}
                              </Typography>
                            </TableCell>
                            <TableCell><Chip size="small" color={statusColor(d.dispatchStatus)} label={d.dispatchStatus} /></TableCell>
                            <TableCell align="right">
                              <Stack direction="row" spacing={0.5} sx={{ justifyContent: "flex-end", flexWrap: "wrap" }}>
                                <Button size="small" onClick={() => setDispatchDetailsDialog(d)}>Details</Button>
                                {isStudent && d.dispatchStatus !== "ACKNOWLEDGED" && (
                                  <Button size="small" variant="outlined" onClick={() => void runAction(async () => { await lmsApi.acknowledgeDispatch(d.id); }, "SLM receipt acknowledged")}>
                                    Acknowledge
                                  </Button>
                                )}
                                {canApprove && (
                                  <Button size="small" variant="outlined" onClick={() => {
                                    setDispatchStatusDialog(d);
                                    setDispatchStatusForm({
                                      dispatchStatus: d.dispatchStatus === "DISPATCHED" ? "DELIVERED" : d.dispatchStatus,
                                      trackingReference: d.trackingReference ?? "",
                                      courierName: d.courierName ?? "",
                                      remarks: d.remarks ?? "",
                                    });
                                  }}>Update</Button>
                                )}
                              </Stack>
                            </TableCell>
                          </TableRow>
                        );
                      })}
                    </TableBody>
                  </Table>
                </TableContainer>
              </Stack>
            )}

            {/* TAB 1: E-Content */}
            {tab === 1 && (
              <Stack spacing={2.5}>
                <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 1 }}>
                  <Box>
                    <Typography variant="h6">E-Content &amp; Learning Resources</Typography>
                    <Typography variant="body2" color="text.secondary">Unit-wise study materials, presentations, and recorded lecture links with versioning.</Typography>
                  </Box>
                  {canAuthor && (
                    <Button variant="contained" onClick={() => {
                      setContentForm({ programmeStructureId: "", semesterId: "", subjectId: "", unitNumber: "1", unitTitle: "Unit 1", title: "", description: "", resourceType: "PDF", externalUrl: "", changeNote: "" });
                      setContentDialog("new");
                    }}>+ Add Resource</Button>
                  )}
                </Stack>
                {contentList.length === 0 ? (
                  <Alert severity="info">No learning resources available yet.</Alert>
                ) : (
                  <Stack spacing={1.5}>
                    {contentList.map((c) => (
                      <Card key={c.id} variant="outlined">
                        <CardContent>
                          <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
                            <Box>
                              <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap", mb: 0.5 }}>
                                <Chip size="small" label={`Unit ${c.unitNumber}`} />
                                <Chip size="small" variant="outlined" label={c.resourceType} />
                                <Chip size="small" color={statusColor(c.status)} label={c.status} />
                                <Chip size="small" variant="outlined" label={`v${c.versionNumber}`} />
                              </Stack>
                              <Typography variant="subtitle1">{c.title}</Typography>
                              <Typography variant="body2" color="text.secondary">
                                {subjectLabel(c.subjectId)} · {c.unitTitle}{c.description ? ` — ${c.description}` : ""}
                              </Typography>
                            </Box>
                            <Stack direction="row" spacing={0.5} sx={{ flexWrap: "wrap" }}>
                              {c.externalUrl && <Button size="small" variant="outlined" href={c.externalUrl} target="_blank" rel="noopener noreferrer">Open Link ↗</Button>}
                              {c.fileName && <Button size="small" onClick={() => void runAction(() => downloadProtectedFile(`/v1/lms/content/${c.id}/download`, c.fileName!), "Download started")}>Download</Button>}
                              {isStudent && (
                                <Button size="small" color="success" disabled={completedSet.has(`CONTENT:${c.id}`) || busy}
                                  onClick={() => void runAction(async () => {
                                    await lmsApi.markComplete({ programmeStructureId: c.programmeStructureId, semesterId: c.semesterId, subjectId: c.subjectId, itemType: "CONTENT", itemId: c.id });
                                  }, "Resource marked complete")}>
                                  {completedSet.has(`CONTENT:${c.id}`) ? "Completed ✓" : "Mark Complete"}
                                </Button>
                              )}
                              {canAuthor && (
                                <>
                                  <Button size="small" onClick={() => {
                                    setContentForm({
                                      programmeStructureId: c.programmeStructureId, semesterId: c.semesterId, subjectId: c.subjectId,
                                      unitNumber: String(c.unitNumber), unitTitle: c.unitTitle, title: c.title,
                                      description: c.description ?? "", resourceType: c.resourceType, externalUrl: c.externalUrl ?? "", changeNote: "",
                                    });
                                    setContentDialog(c);
                                  }}>Edit</Button>
                                  <Button size="small" onClick={async () => {
                                    const vers = await lmsApi.contentVersions(c.id);
                                    setVersionDrawer({ title: c.title, items: vers });
                                  }}>Versions</Button>
                                  <Button size="small" component="label">
                                    Upload
                                    <input hidden type="file" onChange={(e) => {
                                      const f = e.target.files?.[0];
                                      if (f) void runAction(async () => { await lmsApi.uploadContentFile(c.id, f); }, "Resource file uploaded");
                                    }} />
                                  </Button>
                                  {c.status !== "PUBLISHED" && <Button size="small" variant="contained" onClick={() => void runAction(async () => { await lmsApi.publishContent(c.id); }, "Content published")}>Publish</Button>}
                                  {c.status === "PUBLISHED" && <Button size="small" color="error" onClick={() => void runAction(async () => { await lmsApi.withdrawContent(c.id); }, "Content withdrawn")}>Withdraw</Button>}
                                </>
                              )}
                            </Stack>
                          </Stack>
                        </CardContent>
                      </Card>
                    ))}
                  </Stack>
                )}
              </Stack>
            )}

            {/* TAB 2: Announcements */}
            {tab === 2 && (
              <Stack spacing={2.5}>
                <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 1 }}>
                  <Typography variant="h6">Academic Announcements</Typography>
                  {canAuthor && <Button variant="contained" onClick={() => setAnnDialogOpen(true)}>+ Post Announcement</Button>}
                </Stack>
                {announcements.length === 0 ? (
                  <Alert severity="info">No active announcements.</Alert>
                ) : announcements.map((a) => (
                  <Card key={a.id} variant="outlined">
                    <CardContent>
                      <Stack direction="row" spacing={1} sx={{ alignItems: "center", mb: 0.75, flexWrap: "wrap" }}>
                        {a.pinned && <Chip size="small" color="secondary" label="PINNED" />}
                        <Chip size="small" label={a.scopeType === "SUBJECT" ? subjectLabel(a.subjectId) : a.scopeType} variant="outlined" />
                        <Chip size="small" color={a.priority === "URGENT" ? "error" : "default"} label={a.priority} />
                        <Chip size="small" color={statusColor(a.status)} label={a.status} />
                      </Stack>
                      <Typography variant="subtitle1">{a.title}</Typography>
                      <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5, whiteSpace: "pre-line" }}>{a.body}</Typography>
                      {canAuthor && a.status === "ACTIVE" && (
                        <Button size="small" sx={{ mt: 1 }} onClick={() => void runAction(async () => { await lmsApi.archiveAnnouncement(a.id); }, "Announcement archived")}>Archive</Button>
                      )}
                    </CardContent>
                  </Card>
                ))}
              </Stack>
            )}

            {/* TAB 3: Activities & Assignments */}
            {tab === 3 && (
              <Stack spacing={3}>
                <Alert severity="info" variant="outlined">
                  <strong>Assessment Separation:</strong> LMS assignments and activities are formative/internal components only. Formal CBT examinations, proctoring, and final results remain owned by <strong>Examination Management</strong>.
                </Alert>

                <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 1 }}>
                  <Typography variant="h6">Assignments &amp; Internal Components ({assignments.length})</Typography>
                  {canAuthor && (
                    <Button variant="contained" onClick={() => {
                      setAssignForm({ programmeStructureId: "", semesterId: "", subjectId: "", title: "", instructions: "", assignmentType: "INTERNAL_ASSIGNMENT", maxMarks: "20", weightagePct: "30", dueAt: "", allowLateSubmission: false, allowResubmission: true, maxAttempts: "2" });
                      setAssignDialog("new");
                    }}>+ Create Assignment</Button>
                  )}
                </Stack>

                <TableContainer>
                  <Table size="small">
                    <TableHead>
                      <TableRow>
                        <TableCell>Title &amp; Subject</TableCell>
                        <TableCell>Type</TableCell>
                        <TableCell>Max Marks</TableCell>
                        <TableCell>Status</TableCell>
                        <TableCell align="right">Actions</TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {assignments.length === 0 ? (
                        <TableRow><TableCell colSpan={5} align="center" sx={{ py: 3, color: "text.secondary" }}>No assignments yet.</TableCell></TableRow>
                      ) : assignments.map((a) => {
                        const mySub = mySubmissions.find((s) => s.assignmentId === a.id);
                        return (
                          <TableRow key={a.id} hover>
                            <TableCell>
                              <Typography variant="body2" sx={{ fontWeight: 600 }}>{a.title}</Typography>
                              <Typography variant="caption" color="text.secondary">
                                {subjectLabel(a.subjectId)}
                                {a.dueAt ? ` · Due ${new Date(a.dueAt).toLocaleDateString()}` : ""}
                                {mySub ? ` · Att. #${mySub.attemptNumber} (${mySub.status}${mySub.internalScore != null ? `: ${mySub.internalScore}/${a.maxMarks}` : ""})` : ""}
                              </Typography>
                            </TableCell>
                            <TableCell>{a.assignmentType.replaceAll("_", " ")}</TableCell>
                            <TableCell>{a.maxMarks} ({a.weightagePct}%)</TableCell>
                            <TableCell><Chip size="small" color={statusColor(a.status)} label={a.status} /></TableCell>
                            <TableCell align="right">
                              <Stack direction="row" spacing={0.5} sx={{ justifyContent: "flex-end", flexWrap: "wrap" }}>
                                {a.attachmentFileName && (
                                  <Button size="small" onClick={() => void runAction(() => downloadProtectedFile(`/v1/lms/assignments/${a.id}/download`, a.attachmentFileName!), "Downloading brief")}>Brief</Button>
                                )}
                                {isStudent && a.status === "PUBLISHED" && (
                                  <Button size="small" variant="contained" onClick={() => { setSubmitDialog(a); setSubmitText(""); setSubmitFile(null); }}>
                                    {mySub ? "Resubmit" : "Submit"}
                                  </Button>
                                )}
                                {canAuthor && (
                                  <>
                                    <Button size="small" onClick={() => {
                                      setAssignForm({
                                        programmeStructureId: a.programmeStructureId, semesterId: a.semesterId, subjectId: a.subjectId,
                                        title: a.title, instructions: a.instructions, assignmentType: a.assignmentType,
                                        maxMarks: String(a.maxMarks), weightagePct: String(a.weightagePct),
                                        dueAt: a.dueAt ? a.dueAt.slice(0, 16) : "",
                                        allowLateSubmission: a.allowLateSubmission, allowResubmission: a.allowResubmission, maxAttempts: String(a.maxAttempts),
                                      });
                                      setAssignDialog(a);
                                    }}>Edit</Button>
                                    <Button size="small" component="label">
                                      Attach
                                      <input hidden type="file" onChange={(e) => {
                                        const f = e.target.files?.[0];
                                        if (f) void runAction(async () => { await lmsApi.uploadAssignmentFile(a.id, f); }, "Assignment brief attached");
                                      }} />
                                    </Button>
                                    {a.status === "DRAFT" && <Button size="small" variant="outlined" onClick={() => void runAction(async () => { await lmsApi.publishAssignment(a.id); }, "Assignment published")}>Publish</Button>}
                                    {a.status === "PUBLISHED" && <Button size="small" color="warning" onClick={() => void runAction(async () => { await lmsApi.closeAssignment(a.id); }, "Assignment closed")}>Close</Button>}
                                  </>
                                )}
                                {canReview && (
                                  <Button size="small" onClick={async () => {
                                    const res = await lmsApi.listSubmissionsForAssignment(a.id);
                                    setSubmissionsDrawer({ assignment: a, items: res.content });
                                  }}>Submissions</Button>
                                )}
                              </Stack>
                            </TableCell>
                          </TableRow>
                        );
                      })}
                    </TableBody>
                  </Table>
                </TableContainer>

                <Divider />
                <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 1 }}>
                  <Typography variant="h6">Prescribed Learning Activities ({activities.length})</Typography>
                  {canAuthor && (
                    <Button variant="outlined" onClick={() => {
                      setActivityForm({ programmeStructureId: "", semesterId: "", subjectId: "", title: "", activityType: "READING", instructions: "", mandatory: true, dueAt: "" });
                      setActivityDialog("new");
                    }}>+ Create Activity</Button>
                  )}
                </Stack>
                {activities.length === 0 ? (
                  <Typography variant="body2" color="text.secondary">No prescribed learning activities assigned yet.</Typography>
                ) : (
                  <Stack spacing={1.25}>
                    {activities.map((act) => (
                      <Card key={act.id} variant="outlined">
                        <CardContent>
                          <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", gap: 1, flexWrap: "wrap" }}>
                            <Box>
                              <Stack direction="row" spacing={1} sx={{ mb: 0.5, flexWrap: "wrap" }}>
                                <Chip size="small" label={act.activityType.replaceAll("_", " ")} variant="outlined" />
                                {act.mandatory && <Chip size="small" color="primary" label="Mandatory" />}
                                <Chip size="small" color={statusColor(act.status)} label={act.status} />
                              </Stack>
                              <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>{act.title}</Typography>
                              <Typography variant="caption" color="text.secondary">{subjectLabel(act.subjectId)}{act.dueAt ? ` · Due ${new Date(act.dueAt).toLocaleDateString()}` : ""}</Typography>
                              <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>{act.instructions}</Typography>
                            </Box>
                            <Stack direction="row" spacing={0.5}>
                              {isStudent && (
                                <Button size="small" color="success" disabled={completedSet.has(`ACTIVITY:${act.id}`) || busy}
                                  onClick={() => void runAction(async () => {
                                    await lmsApi.markComplete({ programmeStructureId: act.programmeStructureId, semesterId: act.semesterId, subjectId: act.subjectId, itemType: "ACTIVITY", itemId: act.id });
                                  }, "Activity completed")}>
                                  {completedSet.has(`ACTIVITY:${act.id}`) ? "Completed ✓" : "Mark Complete"}
                                </Button>
                              )}
                              {canAuthor && act.status !== "ARCHIVED" && (
                                <>
                                  <Button size="small" onClick={() => {
                                    setActivityForm({
                                      programmeStructureId: act.programmeStructureId, semesterId: act.semesterId, subjectId: act.subjectId,
                                      title: act.title, activityType: act.activityType, instructions: act.instructions,
                                      mandatory: act.mandatory, dueAt: act.dueAt ? act.dueAt.slice(0, 16) : "",
                                    });
                                    setActivityDialog(act);
                                  }}>Edit</Button>
                                  <Button size="small" color="error" onClick={() => void runAction(async () => { await lmsApi.archiveActivity(act.id); }, "Activity archived")}>Archive</Button>
                                </>
                              )}
                            </Stack>
                          </Stack>
                        </CardContent>
                      </Card>
                    ))}
                  </Stack>
                )}
              </Stack>
            )}

            {/* TAB 4: Academic Support */}
            {tab === 4 && (
              <Stack spacing={2.5}>
                <Stack direction={{ xs: "column", sm: "row" }} sx={{ justifyContent: "space-between", alignItems: { sm: "center" }, gap: 1 }}>
                  <Typography variant="h6">Academic Support Requests</Typography>
                  <Stack direction="row" spacing={1}>
                    {!isStudent && (
                      <TextField select size="small" label="Status" value={supportFilter} onChange={(e) => setSupportFilter(e.target.value)} sx={{ minWidth: 150 }}>
                        <MenuItem value="">All</MenuItem>
                        {["OPEN", "IN_PROGRESS", "RESOLVED", "REOPENED", "CLOSED"].map((s) => (
                          <MenuItem key={s} value={s}>{s.replaceAll("_", " ")}</MenuItem>
                        ))}
                      </TextField>
                    )}
                    {isStudent && <Button variant="contained" onClick={() => setSupportDialogOpen(true)}>+ Raise Support Query</Button>}
                  </Stack>
                </Stack>
                <TableContainer>
                  <Table size="small">
                    <TableHead>
                      <TableRow>
                        <TableCell>Subject</TableCell>
                        <TableCell>Category</TableCell>
                        <TableCell>Enrolment</TableCell>
                        <TableCell>Priority</TableCell>
                        <TableCell>Status</TableCell>
                        <TableCell align="right">Action</TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {supportList.length === 0 ? (
                        <TableRow><TableCell colSpan={6} align="center" sx={{ py: 3, color: "text.secondary" }}>No support requests found.</TableCell></TableRow>
                      ) : supportList.map((r) => (
                        <TableRow key={r.id} hover>
                          <TableCell>
                            <Typography variant="body2" sx={{ fontWeight: 600 }}>{r.subjectLine}</Typography>
                            <Typography variant="caption" color="text.secondary">{subjectLabel(r.subjectId)}</Typography>
                          </TableCell>
                          <TableCell>{r.category.replaceAll("_", " ")}</TableCell>
                          <TableCell>
                            <Typography variant="body2" sx={{ fontWeight: 700 }}>{r.enrolmentCode}</Typography>
                            <Typography variant="caption" color="text.secondary">{studentName(r.studentId)}</Typography>
                          </TableCell>
                          <TableCell>{r.priority}</TableCell>
                          <TableCell><Chip size="small" color={statusColor(r.status)} label={r.status} /></TableCell>
                          <TableCell align="right">
                            <Button size="small" onClick={async () => {
                              const responses = await lmsApi.supportResponses(r.id);
                              setSupportThread({ request: r, responses });
                              setReplyText("");
                            }}>View Thread</Button>
                          </TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </TableContainer>
              </Stack>
            )}

            {/* TAB 5: Student LMS Access & Provisioning (Doc 1 Steps 10–11) */}
            {tab === 5 && canReport && (
              <Stack spacing={3}>
                <Box>
                  <Typography variant="h6">Student LMS Access &amp; Provisioning</Typography>
                  <Typography variant="body2" color="text.secondary">
                    Consumes authoritative enrolments from Examination Management (`student_enrolments`). Activate LMS access or apply academic/financial holds without duplicating the enrolment master.
                  </Typography>
                </Box>
                <TableContainer>
                  <Table size="small">
                    <TableHead>
                      <TableRow>
                        <TableCell>Enrolment Code</TableCell>
                        <TableCell>Programme / Semester</TableCell>
                        <TableCell>Enrolment Status</TableCell>
                        <TableCell>LMS Access Status</TableCell>
                        <TableCell align="right">Actions</TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {enrolments.length === 0 ? (
                        <TableRow><TableCell colSpan={5} align="center" sx={{ py: 3, color: "text.secondary" }}>No enrolled students found.</TableCell></TableRow>
                      ) : enrolments.map((enr) => {
                        const existing = accessRecords.find((a) => a.enrolmentId === enr.id);
                        return (
                          <TableRow key={enr.id} hover>
                            <TableCell>
                              <Typography variant="body2" sx={{ fontWeight: 700 }}>{enr.enrolmentCode}</Typography>
                              <Typography variant="caption" sx={{ display: "block", fontWeight: 600 }}>{studentName(enr.studentId)}</Typography>
                              {studentEmail(enr.studentId) && (
                                <Typography variant="caption" color="text.secondary" sx={{ display: "block" }}>{studentEmail(enr.studentId)}</Typography>
                              )}
                            </TableCell>
                            <TableCell>{enr.programmeName} · {enr.currentSemesterName}</TableCell>
                            <TableCell><Chip size="small" color={statusColor(enr.enrolmentStatus)} label={enr.enrolmentStatus} /></TableCell>
                            <TableCell>
                              <Chip size="small" color={statusColor(existing?.accessStatus ?? (enr.enrolmentStatus === "ACTIVE" ? "ACTIVE" : "HOLD"))}
                                label={existing?.accessStatus ?? (enr.enrolmentStatus === "ACTIVE" ? "AUTO-ACTIVE" : "PENDING")} />
                              {existing?.holdReason && <Typography variant="caption" color="text.secondary" sx={{ display: "block" }}>{existing.holdReason}</Typography>}
                            </TableCell>
                            <TableCell align="right">
                              {canApprove && (
                                <Stack direction="row" spacing={0.5} sx={{ justifyContent: "flex-end" }}>
                                  <Button size="small" variant="outlined" onClick={() => void runAction(async () => {
                                    await lmsApi.syncAccess({
                                      studentId: enr.studentId,
                                      enrolmentId: enr.id,
                                      enrolmentCode: enr.enrolmentCode,
                                      programmeStructureId: enr.programmeStructureId,
                                      semesterId: enr.currentSemesterId,
                                    });
                                  }, `LMS access activated for ${enr.enrolmentCode}`)}>
                                    {existing ? "Sync / Reactivate" : "Activate"}
                                  </Button>
                                  {existing && (
                                    <Button size="small" color="warning" onClick={() => {
                                      setAccessStatusDialog(existing);
                                      setAccessStatusForm({ accessStatus: existing.accessStatus === "ACTIVE" ? "HOLD" : "ACTIVE", holdReason: existing.holdReason ?? "" });
                                    }}>Set Status</Button>
                                  )}
                                </Stack>
                              )}
                            </TableCell>
                          </TableRow>
                        );
                      })}
                    </TableBody>
                  </Table>
                </TableContainer>
              </Stack>
            )}

            {/* TAB 6: Reports, Internal Component Evidence & Audit Log */}
            {tab === 6 && canReport && reportSummary && (
              <Stack spacing={3}>
                <Box sx={{ p: { xs: 2.25, sm: 2.75 }, borderRadius: 3, background: "linear-gradient(135deg, #09090B 0%, #2B0D14 55%, #7F1D1D 100%)", color: "#FFFFFF", boxShadow: "0 12px 28px rgba(24,24,27,0.16)" }}>
                  <Typography variant="overline" sx={{ color: "#FDE68A", fontWeight: 700, letterSpacing: ".08em" }}>
                    Analytics &amp; Compliance
                  </Typography>
                  <Typography variant="h5" sx={{ fontWeight: 800, color: "#FFFFFF" }}>
                    University LMS Summary Report
                  </Typography>
                  <Typography variant="body2" sx={{ color: "rgba(255,255,255,0.8)", mt: 0.5 }}>
                    Live counts across student access, approved SLM dispatch, internal grading, and learning completions.
                  </Typography>
                </Box>
                <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: { xs: "repeat(2, 1fr)", md: "repeat(4, 1fr)" } }}>
                  {[
                    { label: "Active LMS Access", val: reportSummary.activeStudentAccessCount, accent: "#15803D", bg: "#F0FDF4" },
                    { label: "Hold / Suspended", val: reportSummary.holdOrSuspendedAccessCount, accent: reportSummary.holdOrSuspendedAccessCount > 0 ? "#B91C1C" : "#64748B", bg: reportSummary.holdOrSuspendedAccessCount > 0 ? "#FEF2F2" : "#F8FAFC" },
                    { label: "Approved SLM", val: reportSummary.approvedSlmCount, accent: "#C8102E", bg: "#FEF2F2" },
                    { label: "SLM Dispatched", val: reportSummary.dispatchedSlmCount, accent: "#1D4ED8", bg: "#EFF6FF" },
                    { label: "SLM Acknowledged", val: reportSummary.acknowledgedSlmCount, accent: "#0F766E", bg: "#F0FDFA" },
                    { label: "Graded Submissions", val: reportSummary.gradedSubmissionsCount, accent: "#15803D", bg: "#F0FDF4" },
                    { label: "Pending Grading", val: reportSummary.pendingSubmissionsCount, accent: "#D97706", bg: "#FFFBEB" },
                    { label: "Completed Items", val: reportSummary.totalCompletedLearningItems, accent: "#7C3AED", bg: "#F5F3FF" },
                  ].map((item) => (
                    <Card
                      key={item.label}
                      variant="outlined"
                      sx={{
                        borderRadius: 2.5,
                        borderTop: `3px solid ${item.accent}`,
                        bgcolor: item.bg,
                        boxShadow: "0 4px 12px rgba(15,23,42,0.04)",
                      }}
                    >
                      <CardContent sx={{ py: 2, "&:last-child": { pb: 2 } }}>
                        <Typography variant="caption" sx={{ color: "#475569", fontWeight: 700, textTransform: "uppercase", letterSpacing: ".04em", display: "block" }}>
                          {item.label}
                        </Typography>
                        <Typography variant="h4" sx={{ fontWeight: 800, color: "#09090B", mt: 0.5, fontVariantNumeric: "tabular-nums" }}>
                          {item.val}
                        </Typography>
                      </CardContent>
                    </Card>
                  ))}
                </Box>

                <Divider />
                <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 1 }}>
                  <Box>
                    <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>Approved Internal Component Evidence (Award Sheet Consolidation)</Typography>
                    <Typography variant="body2" color="text.secondary">Read-only export consumed by Examination Management (`GET /api/v1/lms/reports/internal-components`).</Typography>
                  </Box>
                  <Button variant="outlined" disabled={internalComponents.length === 0} onClick={exportInternalComponentsCsv}>Export CSV</Button>
                </Stack>
                <TableContainer>
                  <Table size="small">
                    <TableHead>
                      <TableRow>
                        <TableCell>Enrolment</TableCell>
                        <TableCell>Assignment</TableCell>
                        <TableCell>Subject</TableCell>
                        <TableCell>Internal Score</TableCell>
                        <TableCell>Weightage</TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {internalComponents.length === 0 ? (
                        <TableRow><TableCell colSpan={5} align="center" sx={{ py: 3, color: "text.secondary" }}>No graded internal component evidence yet.</TableCell></TableRow>
                      ) : internalComponents.map((e) => (
                        <TableRow key={e.submissionId}>
                          <TableCell>
                            <Typography variant="body2" sx={{ fontWeight: 700 }}>{e.enrolmentCode}</Typography>
                            <Typography variant="caption" color="text.secondary">{studentName(e.studentId)}</Typography>
                          </TableCell>
                          <TableCell>{e.assignmentTitle}</TableCell>
                          <TableCell>{subjectLabel(e.subjectId)}</TableCell>
                          <TableCell sx={{ fontWeight: 700 }}>{e.internalScore} / {e.maxMarks}</TableCell>
                          <TableCell>{e.weightagePct}%</TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </TableContainer>

                <Divider />
                <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>Append-Only LMS Audit Log (Latest {auditEvents.length})</Typography>
                <TableContainer>
                  <Table size="small">
                    <TableHead>
                      <TableRow>
                        <TableCell>When</TableCell>
                        <TableCell>Action</TableCell>
                        <TableCell>Entity</TableCell>
                        <TableCell>Role</TableCell>
                        <TableCell>Details</TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {auditEvents.length === 0 ? (
                        <TableRow><TableCell colSpan={5} align="center" sx={{ py: 3, color: "text.secondary" }}>No audit events recorded yet.</TableCell></TableRow>
                      ) : auditEvents.slice(0, 20).map((ev) => (
                        <TableRow key={ev.id}>
                          <TableCell>{new Date(ev.occurredAt).toLocaleString()}</TableCell>
                          <TableCell sx={{ fontWeight: 600 }}>{ev.action}</TableCell>
                          <TableCell>{ev.entityType}</TableCell>
                          <TableCell>
                            <Typography variant="body2" sx={{ fontWeight: 600 }}>{resolveActor(ev.actorId, ev.actorRole)?.name ?? "—"}</Typography>
                            <Typography variant="caption" color="text.secondary">{ev.actorRole}</Typography>
                          </TableCell>
                          <TableCell>{ev.details ?? "—"}</TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </TableContainer>
              </Stack>
            )}
          </Box>
        </Paper>
      )}

      {/* Notifications Drawer */}
      <Drawer anchor="right" open={notifOpen} onClose={() => setNotifOpen(false)}>
        <Box sx={{ width: { xs: 320, sm: 400 }, p: 3 }}>
          <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", mb: 2 }}>
            <Typography variant="h6">LMS Notifications</Typography>
            <Button size="small" onClick={() => void runAction(async () => { await lmsApi.markAllNotificationsRead(); }, "All notifications marked read")}>Mark All Read</Button>
          </Stack>
          <Divider sx={{ mb: 2 }} />
          <Stack spacing={1.25}>
            {notifications.length === 0 ? (
              <Typography variant="body2" color="text.secondary">No notifications yet.</Typography>
            ) : notifications.map((n) => (
              <Box key={n.id} sx={{ p: 1.5, border: 1, borderColor: n.readFlag ? "divider" : "#FCA5A5", borderRadius: 2, bgcolor: n.readFlag ? "transparent" : "#FEF2F2" }}>
                <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>{n.title}</Typography>
                <Typography variant="body2" color="text.secondary" sx={{ mt: 0.25 }}>{n.message}</Typography>
                <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", mt: 0.75 }}>
                  <Typography variant="caption" color="text.secondary">{new Date(n.createdAt).toLocaleString()}</Typography>
                  {!n.readFlag && (
                    <Button size="small" onClick={() => void runAction(async () => { await lmsApi.markNotificationRead(n.id); }, "Marked read")}>Mark Read</Button>
                  )}
                </Stack>
              </Box>
            ))}
          </Stack>
        </Box>
      </Drawer>

      {/* SLM Create/Edit Dialog */}
      <Dialog open={slmDialog !== null} onClose={() => setSlmDialog(null)} fullWidth maxWidth="sm">
        <DialogTitle>{slmDialog === "new" ? "Create Self-Learning Material (SLM)" : `Edit SLM: ${slmDialog?.slmCode}`}</DialogTitle>
        <DialogContent>
          <Stack spacing={1.5} sx={{ mt: 1 }}>
            {slmDialog === "new" && (
              <>
                <SmartCodeAutocomplete
                  label="SLM Code"
                  placeholder="e.g. SLM-CS101-V1"
                  value={slmForm.slmCode}
                  maxLength={64}
                  required
                  options={slmList.map((s) => ({ id: s.id, code: s.slmCode, name: s.title }))}
                  onChange={(nextCode) => setSlmForm({ ...slmForm, slmCode: nextCode })}
                />
                <AcademicSubjectPicker
                  structures={structures}
                  programmeStructureId={slmForm.programmeStructureId}
                  semesterId={slmForm.semesterId}
                  subjectId={slmForm.subjectId}
                  onChange={(next) => setSlmForm({ ...slmForm, ...next })}
                />
              </>
            )}
            <TextField label="Title" value={slmForm.title} onChange={(e) => setSlmForm({ ...slmForm, title: e.target.value })} required fullWidth />
            <TextField label="Description" value={slmForm.description} onChange={(e) => setSlmForm({ ...slmForm, description: e.target.value })} multiline rows={2} fullWidth />
            <Stack direction="row" spacing={1.5}>
              <TextField select label="Format" value={slmForm.materialFormat} onChange={(e) => setSlmForm({ ...slmForm, materialFormat: e.target.value })} fullWidth>
                <MenuItem value="DIGITAL">DIGITAL</MenuItem>
                <MenuItem value="PRINT">PRINT</MenuItem>
                <MenuItem value="HYBRID">HYBRID</MenuItem>
              </TextField>
              <TextField label="Edition" value={slmForm.editionLabel} onChange={(e) => setSlmForm({ ...slmForm, editionLabel: e.target.value })} fullWidth />
            </Stack>
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setSlmDialog(null)}>Cancel</Button>
          <Button variant="contained" disabled={busy} onClick={() => void runAction(async () => {
            if (slmDialog === "new") await lmsApi.createSlm(slmForm);
            else if (slmDialog) await lmsApi.updateSlm(slmDialog.id, { title: slmForm.title, description: slmForm.description, materialFormat: slmForm.materialFormat, editionLabel: slmForm.editionLabel });
            setSlmDialog(null);
          }, slmDialog === "new" ? "SLM draft created" : "SLM updated")}>Save</Button>
        </DialogActions>
      </Dialog>

      {/* SLM Review Dialog */}
      <Dialog open={!!reviewDialog} onClose={() => setReviewDialog(null)} fullWidth maxWidth="xs">
        <DialogTitle>Review SLM: {reviewDialog?.slmCode}</DialogTitle>
        <DialogContent>
          <Stack spacing={1.5} sx={{ mt: 1 }}>
            <TextField select label="Decision" value={reviewAction} onChange={(e) => setReviewAction(e.target.value)}>
              <MenuItem value="APPROVE">Approve (Make available &amp; dispatchable)</MenuItem>
              <MenuItem value="START_REVIEW">Mark Under Review</MenuItem>
              <MenuItem value="RETURN_FOR_CORRECTION">Return for Correction</MenuItem>
              <MenuItem value="REJECT">Reject</MenuItem>
            </TextField>
            <TextField label="Remarks" value={reviewRemarks} onChange={(e) => setReviewRemarks(e.target.value)} multiline rows={3} fullWidth />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setReviewDialog(null)}>Cancel</Button>
          <Button variant="contained" disabled={busy} onClick={() => void runAction(async () => {
            if (reviewDialog) await lmsApi.reviewSlm(reviewDialog.id, reviewAction, reviewRemarks);
            setReviewDialog(null);
          }, "SLM review recorded")}>Confirm</Button>
        </DialogActions>
      </Dialog>

      {/* SLM Dispatch Dialog */}
      <Dialog open={dispatchDialogOpen} onClose={() => setDispatchDialogOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>Dispatch Approved SLM</DialogTitle>
        <DialogContent>
          <Stack spacing={1.5} sx={{ mt: 1 }}>
            <TextField select label="Approved SLM" value={dispatchForm.slmId} onChange={(e) => setDispatchForm({ ...dispatchForm, slmId: e.target.value })} required fullWidth>
              {approvedSlms.length === 0 && <MenuItem value="" disabled>No approved SLM available</MenuItem>}
              {approvedSlms.map((s) => <MenuItem key={s.id} value={s.id}>{s.slmCode} — {s.title}</MenuItem>)}
            </TextField>
            <TextField select label="Enrolled Student" value={dispatchForm.enrolmentId} onChange={(e) => setDispatchForm({ ...dispatchForm, enrolmentId: e.target.value })} required fullWidth>
              {enrolments.map((enr) => (
                <MenuItem key={enr.id} value={enr.id}>
                  {enr.enrolmentCode} — {studentName(enr.studentId)} ({enr.programmeName}, {enr.currentSemesterName})
                </MenuItem>
              ))}
            </TextField>
            <TextField select label="Dispatch Mode" value={dispatchForm.dispatchMode} onChange={(e) => setDispatchForm({ ...dispatchForm, dispatchMode: e.target.value })} fullWidth>
              {["DIGITAL", "COURIER", "POST", "HANDOVER"].map((m) => <MenuItem key={m} value={m}>{m}</MenuItem>)}
            </TextField>
            {dispatchForm.dispatchMode !== "DIGITAL" && (
              <>
                <TextField label="Courier / Service Name" value={dispatchForm.courierName} onChange={(e) => setDispatchForm({ ...dispatchForm, courierName: e.target.value })} fullWidth />
                <TextField label="Tracking Reference" value={dispatchForm.trackingReference} onChange={(e) => setDispatchForm({ ...dispatchForm, trackingReference: e.target.value })} fullWidth />
                <TextField label="Dispatch Address" value={dispatchForm.dispatchAddress} onChange={(e) => setDispatchForm({ ...dispatchForm, dispatchAddress: e.target.value })} multiline rows={2} fullWidth />
              </>
            )}
            <TextField label="Remarks" value={dispatchForm.remarks} onChange={(e) => setDispatchForm({ ...dispatchForm, remarks: e.target.value })} fullWidth />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setDispatchDialogOpen(false)}>Cancel</Button>
          <Button variant="contained" disabled={busy || !dispatchForm.slmId || !dispatchForm.enrolmentId} onClick={() => void runAction(async () => {
            const enr = enrolments.find((x) => x.id === dispatchForm.enrolmentId);
            if (!enr) return;
            await lmsApi.createDispatch({
              slmId: dispatchForm.slmId,
              studentId: enr.studentId,
              enrolmentId: enr.id,
              enrolmentCode: enr.enrolmentCode,
              dispatchMode: dispatchForm.dispatchMode,
              trackingReference: dispatchForm.trackingReference || null,
              courierName: dispatchForm.courierName || null,
              dispatchAddress: dispatchForm.dispatchAddress || null,
              remarks: dispatchForm.remarks || null,
            });
            setDispatchDialogOpen(false);
          }, "SLM dispatched")}>Dispatch</Button>
        </DialogActions>
      </Dialog>

      {/* Dispatch Status Update Dialog */}
      <Dialog open={!!dispatchStatusDialog} onClose={() => setDispatchStatusDialog(null)} fullWidth maxWidth="xs">
        <DialogTitle>Update Dispatch Status</DialogTitle>
        <DialogContent>
          <Stack spacing={1.5} sx={{ mt: 1 }}>
            <TextField select label="Status" value={dispatchStatusForm.dispatchStatus} onChange={(e) => setDispatchStatusForm({ ...dispatchStatusForm, dispatchStatus: e.target.value })}>
              {["PENDING", "DISPATCHED", "DELIVERED", "RETURNED"].map((s) => <MenuItem key={s} value={s}>{s}</MenuItem>)}
            </TextField>
            <TextField label="Courier / Service Name" value={dispatchStatusForm.courierName} onChange={(e) => setDispatchStatusForm({ ...dispatchStatusForm, courierName: e.target.value })} fullWidth />
            <TextField label="Tracking Reference" value={dispatchStatusForm.trackingReference} onChange={(e) => setDispatchStatusForm({ ...dispatchStatusForm, trackingReference: e.target.value })} fullWidth />
            <TextField label="Remarks" value={dispatchStatusForm.remarks} onChange={(e) => setDispatchStatusForm({ ...dispatchStatusForm, remarks: e.target.value })} fullWidth />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setDispatchStatusDialog(null)}>Cancel</Button>
          <Button variant="contained" disabled={busy} onClick={() => void runAction(async () => {
            if (dispatchStatusDialog) await lmsApi.updateDispatchStatus(dispatchStatusDialog.id, dispatchStatusForm.dispatchStatus, dispatchStatusForm.trackingReference, dispatchStatusForm.courierName, dispatchStatusForm.remarks);
            setDispatchStatusDialog(null);
          }, "Dispatch status updated")}>Save</Button>
        </DialogActions>
      </Dialog>

      {/* Dispatch Details Dialog (Full Verification View) */}
      <Dialog open={!!dispatchDetailsDialog} onClose={() => setDispatchDetailsDialog(null)} fullWidth maxWidth="sm">
        <DialogTitle>SLM Dispatch Details</DialogTitle>
        <DialogContent>
          {dispatchDetailsDialog && (() => {
            const d = dispatchDetailsDialog;
            const mat = slmById[d.slmId];
            return (
              <Stack spacing={1.25} sx={{ mt: 1 }}>
                <Chip size="small" sx={{ width: "fit-content" }} color={statusColor(d.dispatchStatus)} label={d.dispatchStatus} />
                <Box sx={{ p: 1.5, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                  <Typography variant="caption" color="text.secondary">Student &amp; Enrolment</Typography>
                  <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                    {studentName(d.studentId)} ({d.enrolmentCode})
                  </Typography>
                  {studentEmail(d.studentId) && <Typography variant="caption" color="text.secondary">{studentEmail(d.studentId)}</Typography>}
                </Box>
                <Box sx={{ p: 1.5, border: 1, borderColor: "divider", borderRadius: 2 }}>
                  <Typography variant="caption" color="text.secondary">Study Material (SLM)</Typography>
                  <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>{mat?.slmCode ?? d.slmId} — {mat?.title ?? "—"}</Typography>
                  {mat && <Typography variant="caption" color="text.secondary">{subjectLabel(mat.subjectId)} · {mat.materialFormat}</Typography>}
                </Box>
                <Box sx={{ display: "grid", gap: 1.25, gridTemplateColumns: "1fr 1fr" }}>
                  <Box><Typography variant="caption" color="text.secondary">Dispatch Mode</Typography><Typography variant="body2" sx={{ fontWeight: 600 }}>{d.dispatchMode}</Typography></Box>
                  <Box><Typography variant="caption" color="text.secondary">Courier / Carrier</Typography><Typography variant="body2" sx={{ fontWeight: 600 }}>{d.courierName ?? "—"}</Typography></Box>
                  <Box><Typography variant="caption" color="text.secondary">Tracking Reference</Typography><Typography variant="body2" sx={{ fontWeight: 600 }}>{d.trackingReference ?? "—"}</Typography></Box>
                  <Box><Typography variant="caption" color="text.secondary">Dispatched On</Typography><Typography variant="body2">{d.dispatchedAt ? new Date(d.dispatchedAt).toLocaleString() : "—"}</Typography></Box>
                  <Box><Typography variant="caption" color="text.secondary">Delivered On</Typography><Typography variant="body2">{d.deliveredAt ? new Date(d.deliveredAt).toLocaleString() : "—"}</Typography></Box>
                  <Box><Typography variant="caption" color="text.secondary">Acknowledged On</Typography><Typography variant="body2">{d.acknowledgedAt ? new Date(d.acknowledgedAt).toLocaleString() : "—"}</Typography></Box>
                </Box>
                {d.dispatchAddress && (
                  <Box><Typography variant="caption" color="text.secondary">Dispatch Address</Typography><Typography variant="body2">{d.dispatchAddress}</Typography></Box>
                )}
                {d.remarks && (
                  <Box><Typography variant="caption" color="text.secondary">Remarks</Typography><Typography variant="body2">{d.remarks}</Typography></Box>
                )}
              </Stack>
            );
          })()}
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setDispatchDetailsDialog(null)}>Close</Button>
        </DialogActions>
      </Dialog>

      {/* Content Create/Edit Dialog */}
      <Dialog open={contentDialog !== null} onClose={() => setContentDialog(null)} fullWidth maxWidth="sm">
        <DialogTitle>{contentDialog === "new" ? "Add E-Content / Learning Resource" : `Edit Resource (v${contentDialog?.versionNumber})`}</DialogTitle>
        <DialogContent>
          <Stack spacing={1.5} sx={{ mt: 1 }}>
            {contentDialog === "new" && (
              <AcademicSubjectPicker
                structures={structures}
                programmeStructureId={contentForm.programmeStructureId}
                semesterId={contentForm.semesterId}
                subjectId={contentForm.subjectId}
                onChange={(next) => setContentForm({ ...contentForm, ...next })}
              />
            )}
            <Stack direction="row" spacing={1.5}>
              <TextField label="Unit Number" type="number" value={contentForm.unitNumber} onChange={(e) => setContentForm({ ...contentForm, unitNumber: e.target.value })} sx={{ width: 130 }} />
              <TextField label="Unit Title" value={contentForm.unitTitle} onChange={(e) => setContentForm({ ...contentForm, unitTitle: e.target.value })} fullWidth />
            </Stack>
            <TextField label="Resource Title" value={contentForm.title} onChange={(e) => setContentForm({ ...contentForm, title: e.target.value })} required fullWidth />
            {contentDialog === "new" && (
              <TextField select label="Resource Type" value={contentForm.resourceType} onChange={(e) => setContentForm({ ...contentForm, resourceType: e.target.value })}>
                {["PDF", "DOCUMENT", "PRESENTATION", "VIDEO_LINK", "RECORDED_LECTURE", "STUDY_NOTE", "REFERENCE_LINK"].map((t) => <MenuItem key={t} value={t}>{t}</MenuItem>)}
              </TextField>
            )}
            <TextField label="HTTPS Resource / Video URL (optional)" value={contentForm.externalUrl} onChange={(e) => setContentForm({ ...contentForm, externalUrl: e.target.value })} fullWidth />
            <TextField label="Description" value={contentForm.description} onChange={(e) => setContentForm({ ...contentForm, description: e.target.value })} multiline rows={2} fullWidth />
            {contentDialog !== "new" && (
              <TextField label="Version Change Note" value={contentForm.changeNote} onChange={(e) => setContentForm({ ...contentForm, changeNote: e.target.value })} fullWidth />
            )}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setContentDialog(null)}>Cancel</Button>
          <Button variant="contained" disabled={busy} onClick={() => void runAction(async () => {
            if (contentDialog === "new") await lmsApi.createContent({ ...contentForm, unitNumber: Number(contentForm.unitNumber) || 1 });
            else if (contentDialog) await lmsApi.updateContent(contentDialog.id, { unitNumber: Number(contentForm.unitNumber) || 1, unitTitle: contentForm.unitTitle, title: contentForm.title, description: contentForm.description, externalUrl: contentForm.externalUrl, changeNote: contentForm.changeNote });
            setContentDialog(null);
          }, contentDialog === "new" ? "Learning content created" : "Content updated (new version saved)")}>Save</Button>
        </DialogActions>
      </Dialog>

      {/* Announcement Create Dialog (with Scope Targeting) */}
      <Dialog open={annDialogOpen} onClose={() => setAnnDialogOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>Post Academic Announcement</DialogTitle>
        <DialogContent>
          <Stack spacing={1.5} sx={{ mt: 1 }}>
            <TextField select label="Target Scope" value={annForm.scopeType} onChange={(e) => setAnnForm({ ...annForm, scopeType: e.target.value, programmeStructureId: "", semesterId: "", subjectId: "" })}>
              <MenuItem value="UNIVERSITY">University-Wide</MenuItem>
              <MenuItem value="PROGRAMME">Specific Programme Structure</MenuItem>
              <MenuItem value="SUBJECT">Specific Subject</MenuItem>
            </TextField>
            {annForm.scopeType !== "UNIVERSITY" && (
              <AcademicSubjectPicker
                structures={structures}
                programmeStructureId={annForm.programmeStructureId}
                semesterId={annForm.semesterId}
                subjectId={annForm.subjectId}
                requireSubject={annForm.scopeType === "SUBJECT"}
                hideSemester={annForm.scopeType === "PROGRAMME"}
                onChange={(next) => setAnnForm({ ...annForm, ...next })}
              />
            )}
            <TextField label="Title" value={annForm.title} onChange={(e) => setAnnForm({ ...annForm, title: e.target.value })} required fullWidth />
            <TextField label="Message" value={annForm.body} onChange={(e) => setAnnForm({ ...annForm, body: e.target.value })} required multiline rows={3} fullWidth />
            <Stack direction="row" spacing={1.5} sx={{ alignItems: "center" }}>
              <TextField select label="Priority" value={annForm.priority} onChange={(e) => setAnnForm({ ...annForm, priority: e.target.value })} fullWidth>
                <MenuItem value="NORMAL">NORMAL</MenuItem>
                <MenuItem value="IMPORTANT">IMPORTANT</MenuItem>
                <MenuItem value="URGENT">URGENT</MenuItem>
              </TextField>
              <TextField label="Expires At" type="datetime-local" value={annForm.expiresAt} onChange={(e) => setAnnForm({ ...annForm, expiresAt: e.target.value })} slotProps={{ inputLabel: { shrink: true } }} fullWidth />
            </Stack>
            <FormControlLabel control={<Switch checked={annForm.pinned} onChange={(e) => setAnnForm({ ...annForm, pinned: e.target.checked })} />} label="Pin announcement at top" />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setAnnDialogOpen(false)}>Cancel</Button>
          <Button variant="contained" disabled={busy} onClick={() => void runAction(async () => {
            await lmsApi.createAnnouncement({
              scopeType: annForm.scopeType,
              programmeStructureId: annForm.programmeStructureId || null,
              semesterId: annForm.semesterId || null,
              subjectId: annForm.subjectId || null,
              title: annForm.title,
              body: annForm.body,
              priority: annForm.priority,
              pinned: annForm.pinned,
              expiresAt: annForm.expiresAt ? new Date(annForm.expiresAt).toISOString() : null,
            });
            setAnnDialogOpen(false);
          }, "Announcement published")}>Post</Button>
        </DialogActions>
      </Dialog>

      {/* Activity Create/Edit Dialog */}
      <Dialog open={activityDialog !== null} onClose={() => setActivityDialog(null)} fullWidth maxWidth="sm">
        <DialogTitle>{activityDialog === "new" ? "Create Prescribed Learning Activity" : "Edit Learning Activity"}</DialogTitle>
        <DialogContent>
          <Stack spacing={1.5} sx={{ mt: 1 }}>
            {activityDialog === "new" && (
              <AcademicSubjectPicker
                structures={structures}
                programmeStructureId={activityForm.programmeStructureId}
                semesterId={activityForm.semesterId}
                subjectId={activityForm.subjectId}
                onChange={(next) => setActivityForm({ ...activityForm, ...next })}
              />
            )}
            <TextField label="Title" value={activityForm.title} onChange={(e) => setActivityForm({ ...activityForm, title: e.target.value })} required fullWidth />
            <TextField select label="Activity Type" value={activityForm.activityType} onChange={(e) => setActivityForm({ ...activityForm, activityType: e.target.value })}>
              {["READING", "CASE_STUDY", "DISCUSSION_TASK", "SELF_ASSESSMENT", "PRACTICE_EXERCISE"].map((t) => <MenuItem key={t} value={t}>{t.replaceAll("_", " ")}</MenuItem>)}
            </TextField>
            <TextField label="Instructions" value={activityForm.instructions} onChange={(e) => setActivityForm({ ...activityForm, instructions: e.target.value })} required multiline rows={3} fullWidth />
            <TextField label="Due Date" type="datetime-local" value={activityForm.dueAt} onChange={(e) => setActivityForm({ ...activityForm, dueAt: e.target.value })} slotProps={{ inputLabel: { shrink: true } }} fullWidth />
            <FormControlLabel control={<Switch checked={activityForm.mandatory} onChange={(e) => setActivityForm({ ...activityForm, mandatory: e.target.checked })} />} label="Mandatory activity" />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setActivityDialog(null)}>Cancel</Button>
          <Button variant="contained" disabled={busy} onClick={() => void runAction(async () => {
            const payload = { ...activityForm, dueAt: activityForm.dueAt ? new Date(activityForm.dueAt).toISOString() : null };
            if (activityDialog === "new") await lmsApi.createActivity(payload);
            else if (activityDialog) await lmsApi.updateActivity(activityDialog.id, payload);
            setActivityDialog(null);
          }, activityDialog === "new" ? "Activity published" : "Activity updated")}>Save</Button>
        </DialogActions>
      </Dialog>

      {/* Assignment Create/Edit Dialog */}
      <Dialog open={assignDialog !== null} onClose={() => setAssignDialog(null)} fullWidth maxWidth="sm">
        <DialogTitle>{assignDialog === "new" ? "Create Assignment / Internal Component" : "Edit Assignment"}</DialogTitle>
        <DialogContent>
          <Stack spacing={1.5} sx={{ mt: 1 }}>
            {assignDialog === "new" && (
              <AcademicSubjectPicker
                structures={structures}
                programmeStructureId={assignForm.programmeStructureId}
                semesterId={assignForm.semesterId}
                subjectId={assignForm.subjectId}
                onChange={(next) => setAssignForm({ ...assignForm, ...next })}
              />
            )}
            <TextField label="Title" value={assignForm.title} onChange={(e) => setAssignForm({ ...assignForm, title: e.target.value })} required fullWidth />
            <TextField select label="Assignment Type" value={assignForm.assignmentType} onChange={(e) => setAssignForm({ ...assignForm, assignmentType: e.target.value })}>
              {["INTERNAL_ASSIGNMENT", "PROJECT_COMPONENT", "TERM_PAPER", "FORMATIVE_TASK"].map((t) => <MenuItem key={t} value={t}>{t.replaceAll("_", " ")}</MenuItem>)}
            </TextField>
            <TextField label="Instructions" value={assignForm.instructions} onChange={(e) => setAssignForm({ ...assignForm, instructions: e.target.value })} required multiline rows={3} fullWidth />
            <Stack direction="row" spacing={1.5}>
              <TextField label="Max Marks" type="number" value={assignForm.maxMarks} onChange={(e) => setAssignForm({ ...assignForm, maxMarks: e.target.value })} fullWidth />
              <TextField label="Weightage %" type="number" value={assignForm.weightagePct} onChange={(e) => setAssignForm({ ...assignForm, weightagePct: e.target.value })} fullWidth />
              <TextField label="Max Attempts" type="number" value={assignForm.maxAttempts} onChange={(e) => setAssignForm({ ...assignForm, maxAttempts: e.target.value })} fullWidth />
            </Stack>
            <TextField label="Due Date" type="datetime-local" value={assignForm.dueAt} onChange={(e) => setAssignForm({ ...assignForm, dueAt: e.target.value })} slotProps={{ inputLabel: { shrink: true } }} fullWidth />
            <Stack direction="row" spacing={2}>
              <FormControlLabel control={<Switch checked={assignForm.allowLateSubmission} onChange={(e) => setAssignForm({ ...assignForm, allowLateSubmission: e.target.checked })} />} label="Allow late" />
              <FormControlLabel control={<Switch checked={assignForm.allowResubmission} onChange={(e) => setAssignForm({ ...assignForm, allowResubmission: e.target.checked })} />} label="Allow resubmission" />
            </Stack>
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setAssignDialog(null)}>Cancel</Button>
          <Button variant="contained" disabled={busy} onClick={() => void runAction(async () => {
            const payload = {
              ...assignForm,
              maxMarks: Number(assignForm.maxMarks),
              weightagePct: Number(assignForm.weightagePct),
              maxAttempts: Number(assignForm.maxAttempts) || 2,
              dueAt: assignForm.dueAt ? new Date(assignForm.dueAt).toISOString() : null,
            };
            if (assignDialog === "new") await lmsApi.createAssignment(payload);
            else if (assignDialog) await lmsApi.updateAssignment(assignDialog.id, payload);
            setAssignDialog(null);
          }, assignDialog === "new" ? "Assignment draft created" : "Assignment updated")}>Save</Button>
        </DialogActions>
      </Dialog>

      {/* Student Assignment Submit Dialog */}
      <Dialog open={!!submitDialog} onClose={() => setSubmitDialog(null)} fullWidth maxWidth="sm">
        <DialogTitle>Submit: {submitDialog?.title}</DialogTitle>
        <DialogContent>
          <Stack spacing={1.5} sx={{ mt: 1 }}>
            <Typography variant="body2" color="text.secondary">{submitDialog?.instructions}</Typography>
            <TextField label="Response / Answer Notes" value={submitText} onChange={(e) => setSubmitText(e.target.value)} multiline rows={4} fullWidth />
            <Button component="label" variant="outlined">
              {submitFile ? `Attached: ${submitFile.name}` : "Attach PDF / DOCX / Image"}
              <input hidden type="file" onChange={(e) => setSubmitFile(e.target.files?.[0] ?? null)} />
            </Button>
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setSubmitDialog(null)}>Cancel</Button>
          <Button variant="contained" disabled={busy} onClick={() => void runAction(async () => {
            if (submitDialog) await lmsApi.submitAssignment(submitDialog.id, submitText, submitFile);
            setSubmitDialog(null);
          }, "Assignment submitted successfully")}>Submit</Button>
        </DialogActions>
      </Dialog>

      {/* Support Create Dialog */}
      <Dialog open={supportDialogOpen} onClose={() => setSupportDialogOpen(false)} fullWidth maxWidth="sm">
        <DialogTitle>Raise Academic Support Query</DialogTitle>
        <DialogContent>
          <Stack spacing={1.5} sx={{ mt: 1 }}>
            <TextField select label="Category" value={supportForm.category} onChange={(e) => setSupportForm({ ...supportForm, category: e.target.value })}>
              {["ACADEMIC_QUERY", "SLM_ISSUE", "CONTENT_ACCESS", "ASSIGNMENT_HELP", "TECHNICAL"].map((c) => <MenuItem key={c} value={c}>{c.replaceAll("_", " ")}</MenuItem>)}
            </TextField>
            <TextField select label="Subject (optional)" value={supportForm.subjectId} onChange={(e) => setSupportForm({ ...supportForm, subjectId: e.target.value })}>
              <MenuItem value="">General / All Subjects</MenuItem>
              {(dashboard?.access?.mappedSubjects ?? []).map((s) => <MenuItem key={s.subjectId} value={s.subjectId}>{s.subjectName} ({s.subjectCode})</MenuItem>)}
            </TextField>
            <TextField label="Subject Line" value={supportForm.subjectLine} onChange={(e) => setSupportForm({ ...supportForm, subjectLine: e.target.value })} required fullWidth />
            <TextField label="Description" value={supportForm.description} onChange={(e) => setSupportForm({ ...supportForm, description: e.target.value })} required multiline rows={3} fullWidth />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setSupportDialogOpen(false)}>Cancel</Button>
          <Button variant="contained" disabled={busy} onClick={() => void runAction(async () => {
            await lmsApi.createSupport({ ...supportForm, subjectId: supportForm.subjectId || null });
            setSupportDialogOpen(false);
          }, "Support query submitted")}>Submit Query</Button>
        </DialogActions>
      </Dialog>

      {/* Access Hold / Status Dialog */}
      <Dialog open={!!accessStatusDialog} onClose={() => setAccessStatusDialog(null)} fullWidth maxWidth="xs">
        <DialogTitle>LMS Access Status: {accessStatusDialog?.enrolmentCode}</DialogTitle>
        <DialogContent>
          <Stack spacing={1.5} sx={{ mt: 1 }}>
            <TextField select label="Access Status" value={accessStatusForm.accessStatus} onChange={(e) => setAccessStatusForm({ ...accessStatusForm, accessStatus: e.target.value })}>
              {["ACTIVE", "HOLD", "SUSPENDED", "EXPIRED", "COMPLETED"].map((s) => <MenuItem key={s} value={s}>{s}</MenuItem>)}
            </TextField>
            <TextField label="Reason / Remarks" value={accessStatusForm.holdReason} onChange={(e) => setAccessStatusForm({ ...accessStatusForm, holdReason: e.target.value })} multiline rows={2} fullWidth />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setAccessStatusDialog(null)}>Cancel</Button>
          <Button variant="contained" disabled={busy} onClick={() => void runAction(async () => {
            if (accessStatusDialog) await lmsApi.updateAccessStatus(accessStatusDialog.id, accessStatusForm.accessStatus, accessStatusForm.holdReason);
            setAccessStatusDialog(null);
          }, "LMS access status updated")}>Update</Button>
        </DialogActions>
      </Dialog>

      {/* Approval History Drawer */}
      <Drawer anchor="right" open={!!historyDrawer} onClose={() => setHistoryDrawer(null)}>
        <Box sx={{ width: { xs: 320, sm: 420 }, p: 3 }}>
          <Typography variant="h6">Approval History</Typography>
          <Typography variant="body2" color="text.secondary">{historyDrawer?.title}</Typography>
          {historyDrawer && <Chip size="small" sx={{ mt: 1, mb: 2 }} color={statusColor(historyDrawer.status)} label={`Current: ${historyDrawer.status}`} />}
          <Divider sx={{ mb: 2 }} />
          <Stack spacing={1.5}>
            {(historyDrawer?.items ?? []).map((h) => (
              <Box key={h.id} sx={{ p: 1.5, border: 1, borderColor: "divider", borderRadius: 2 }}>
                <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>{h.action} → {h.toStatus}</Typography>
                <Typography variant="caption" color="text.secondary">
                  {resolveActor(h.actorId, h.actorRole)?.name ?? "—"} ({h.actorRole}) · {new Date(h.occurredAt).toLocaleString()}
                </Typography>
                {h.remarks && <Typography variant="body2" sx={{ mt: 0.5 }}>{h.remarks}</Typography>}
              </Box>
            ))}
          </Stack>
        </Box>
      </Drawer>

      {/* Content Version History Drawer */}
      <Drawer anchor="right" open={!!versionDrawer} onClose={() => setVersionDrawer(null)}>
        <Box sx={{ width: { xs: 320, sm: 420 }, p: 3 }}>
          <Typography variant="h6">Version History</Typography>
          <Typography variant="body2" color="text.secondary">{versionDrawer?.title}</Typography>
          <Divider sx={{ my: 2 }} />
          <Stack spacing={1.25}>
            {(versionDrawer?.items ?? []).map((v) => (
              <Box key={v.id} sx={{ p: 1.5, border: 1, borderColor: "divider", borderRadius: 2 }}>
                <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>v{v.versionNumber} — {v.title}</Typography>
                <Typography variant="caption" color="text.secondary">{new Date(v.createdAt).toLocaleString()}</Typography>
                {v.changeNote && <Typography variant="body2" sx={{ mt: 0.5 }}>{v.changeNote}</Typography>}
                {v.fileName && <Typography variant="caption" color="text.secondary" sx={{ display: "block", mt: 0.5 }}>File: {v.fileName}</Typography>}
              </Box>
            ))}
          </Stack>
        </Box>
      </Drawer>

      {/* Submissions Drawer */}
      <Drawer anchor="right" open={!!submissionsDrawer} onClose={() => setSubmissionsDrawer(null)}>
        <Box sx={{ width: { xs: 340, sm: 500 }, p: 3 }}>
          <Typography variant="h6">Submissions — {submissionsDrawer?.assignment.title}</Typography>
          <Typography variant="caption" color="text.secondary">Max Marks: {submissionsDrawer?.assignment.maxMarks}</Typography>
          <Divider sx={{ my: 2 }} />
          <Stack spacing={1.5}>
            {(submissionsDrawer?.items ?? []).map((sub) => (
              <Box key={sub.id} sx={{ p: 1.5, border: 1, borderColor: "divider", borderRadius: 2 }}>
                <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", gap: 1 }}>
                  <Box>
                    <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>{studentName(sub.studentId)} ({sub.enrolmentCode})</Typography>
                    <Typography variant="caption" color="text.secondary">
                      Attempt #{sub.attemptNumber} · {new Date(sub.submittedAt).toLocaleString()}
                      {sub.lateSubmission ? " · LATE" : ""}
                    </Typography>
                  </Box>
                  <Chip size="small" color={statusColor(sub.status)} label={sub.status} />
                </Stack>
                {sub.submissionText && <Typography variant="body2" sx={{ mt: 0.5 }}>{sub.submissionText}</Typography>}
                <Stack direction="row" spacing={1} sx={{ mt: 1 }}>
                  {sub.fileName && (
                    <Button size="small" onClick={() => void runAction(() => downloadProtectedFile(`/v1/lms/submissions/${sub.id}/download`, sub.fileName!), "Downloading attachment")}>Download</Button>
                  )}
                  <Button size="small" variant="outlined" onClick={() => {
                    setGradeDialog({ submission: sub, maxMarks: submissionsDrawer!.assignment.maxMarks });
                    setGradeStatus("GRADED");
                    setGradeScore(sub.internalScore == null ? "" : String(sub.internalScore));
                    setGradeFeedback(sub.feedback ?? "");
                  }}>Review / Grade</Button>
                </Stack>
              </Box>
            ))}
          </Stack>
        </Box>
      </Drawer>

      {/* Review / Grade Submission Dialog */}
      <Dialog open={!!gradeDialog} onClose={() => setGradeDialog(null)} fullWidth maxWidth="xs">
        <DialogTitle>Review Internal Component</DialogTitle>
        <DialogContent>
          <Stack spacing={1.5} sx={{ mt: 1 }}>
            <TextField select label="Outcome" value={gradeStatus} onChange={(e) => setGradeStatus(e.target.value)}>
              <MenuItem value="GRADED">Graded (Final internal score)</MenuItem>
              <MenuItem value="UNDER_REVIEW">Mark Under Review</MenuItem>
              <MenuItem value="RETURNED_FOR_RESUBMIT">Return for Resubmission</MenuItem>
            </TextField>
            {gradeStatus === "GRADED" && (
              <TextField label={`Score (0 - ${gradeDialog?.maxMarks})`} type="number" value={gradeScore} onChange={(e) => setGradeScore(e.target.value)} fullWidth />
            )}
            <TextField label="Feedback" value={gradeFeedback} onChange={(e) => setGradeFeedback(e.target.value)} multiline rows={3} fullWidth />
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setGradeDialog(null)}>Cancel</Button>
          <Button variant="contained" disabled={busy} onClick={() => void runAction(async () => {
            if (gradeDialog) {
              await lmsApi.reviewSubmission(
                gradeDialog.submission.id,
                gradeStatus,
                gradeStatus === "GRADED" ? Number(gradeScore) : null,
                gradeFeedback,
              );
            }
            setGradeDialog(null);
            setSubmissionsDrawer(null);
          }, "Submission review saved")}>Save</Button>
        </DialogActions>
      </Dialog>

      {/* Support Thread Drawer */}
      <Drawer anchor="right" open={!!supportThread} onClose={() => setSupportThread(null)}>
        <Box sx={{ width: { xs: 340, sm: 460 }, p: 3 }}>
          <Typography variant="h6">{supportThread?.request.subjectLine}</Typography>
          {supportThread && (
            <Typography variant="caption" color="text.secondary" sx={{ display: "block", mt: 0.25 }}>
              Raised by {studentName(supportThread.request.studentId)} ({supportThread.request.enrolmentCode})
            </Typography>
          )}
          {supportThread && <Chip size="small" color={statusColor(supportThread.request.status)} label={supportThread.request.status} sx={{ mt: 0.75 }} />}
          <Typography variant="body2" sx={{ mt: 1.5 }}>{supportThread?.request.description}</Typography>
          <Divider sx={{ my: 2 }} />
          <Stack spacing={1.25} sx={{ mb: 2 }}>
            {(supportThread?.responses ?? []).map((resp) => (
              <Box key={resp.id} sx={{ p: 1.5, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                <Typography variant="caption" color="text.secondary">
                  {resolveActor(resp.authorId, resp.authorRole)?.name ?? "—"} ({resp.authorRole}) · {new Date(resp.createdAt).toLocaleString()}
                </Typography>
                <Typography variant="body2" sx={{ mt: 0.5 }}>{resp.message}</Typography>
              </Box>
            ))}
          </Stack>
          <Stack spacing={1}>
            <TextField label="Reply" value={replyText} onChange={(e) => setReplyText(e.target.value)} multiline rows={2} fullWidth />
            <Stack direction="row" spacing={1} sx={{ flexWrap: "wrap" }}>
              <Button variant="contained" disabled={busy || !replyText.trim()} onClick={() => void runAction(async () => {
                if (!supportThread) return;
                await lmsApi.addSupportResponse(supportThread.request.id, replyText);
                const refreshed = await lmsApi.supportResponses(supportThread.request.id);
                setSupportThread({ ...supportThread, responses: refreshed });
                setReplyText("");
              }, "Reply posted")}>Send Reply</Button>
              {canAuthor && supportThread && supportThread.request.status !== "RESOLVED" && (
                <Button variant="outlined" color="success" onClick={() => void runAction(async () => {
                  await lmsApi.updateSupportStatus(supportThread.request.id, "RESOLVED", "Resolved via LMS Panel");
                  setSupportThread(null);
                }, "Marked resolved")}>Mark Resolved</Button>
              )}
              {isStudent && supportThread && supportThread.request.status === "RESOLVED" && (
                <>
                  <Button variant="outlined" color="warning" onClick={() => void runAction(async () => {
                    await lmsApi.updateSupportStatus(supportThread.request.id, "REOPENED", "Reopened by student");
                    setSupportThread(null);
                  }, "Query reopened")}>Reopen</Button>
                  <Button variant="outlined" color="success" onClick={() => void runAction(async () => {
                    await lmsApi.updateSupportStatus(supportThread.request.id, "CLOSED", "Confirmed resolved by student");
                    setSupportThread(null);
                  }, "Query closed")}>Close</Button>
                </>
              )}
            </Stack>
          </Stack>
        </Box>
      </Drawer>
    </Stack>
  );
}
