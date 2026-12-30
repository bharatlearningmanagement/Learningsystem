import { useCallback, useEffect, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Checkbox,
  Chip,
  CircularProgress,
  Container,
  LinearProgress,
  MenuItem,
  Paper,
  Stack,
  Step,
  StepLabel,
  Stepper,
  TextField,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useAuthStore } from "../../shared/authStore";
import { useTenantStore } from "../../shared/tenantStore";
import { IIMTU_NAME, iimtuDisplayName } from "../../shared/brandConfig";
import PaginationBar from "./PaginationBar";
import { UnifiedFilterToolbar } from "../../shared/query/UnifiedFilterToolbar";
import { useUnifiedQuery } from "../../shared/query/useUnifiedQuery";

type DashboardSummary = {
  totalApplications: number;
  drafts: number;
  submittedToTeamLeader: number;
  correctionRequested: number;
  forwardedToConsultant: number;
  forwardedToDepartment: number;
  approvedLockedForFee: number;
  rejected: number;
};

type ApplicationSummary = {
  id: string;
  applicationRef: string;
  enrollmentNumber: string | null;
  applicantName: string;
  applicantEmail: string;
  programmeId: string;
  academicSessionId: string;
  currentStep: number;
  status: string;
  lockedForFeePayment: boolean;
  version: number;
  createdAt: string;
};

type ApplicantDetail = {
  id: string;
  fullName: string;
  dateOfBirth: string | null;
  gender: string | null;
  email: string;
  phone: string;
  addressLine: string | null;
  city: string | null;
  state: string | null;
  postalCode: string | null;
  highestQualification: string | null;
  previousInstitution: string | null;
  previousPercentage: number | null;
};

type DocumentRow = {
  id: string;
  documentType: string;
  fileName: string;
  sizeBytes: number;
  verified: boolean;
  uploadedBy?: string;
  uploadedAt: string;
};

type HistoryRow = {
  id: string;
  fromStep: number;
  toStep: number;
  fromStatus: string;
  toStatus: string;
  action: string;
  actorRole: string;
  comments: string | null;
  occurredAt: string;
};

type WorkflowStatus = {
  workflowCode: string;
  workflowVersion: number;
  currentStep: number;
  maxStep: number;
  status: string;
  editable: boolean;
  terminal: boolean;
  lockedForFeePayment: boolean;
  nextPermittedActions: string[];
};

type AuditRow = {
  id: string;
  actorRole: string;
  eventType: string;
  previousState: string | null;
  newState: string | null;
  correlationId: string | null;
  details: string | null;
  occurredAt: string;
};

type ApplicationDetail = {
  application: ApplicationSummary;
  applicant: ApplicantDetail | null;
  documents: DocumentRow[];
  history: HistoryRow[];
};

type ProgrammeOption = { id: string; name: string };
type SessionOption = { id: string; sessionCode: string };

const PDF_STEPS = [
  "1. New Application",
  "2. Student Details",
  "3. Upload Documents",
  "4. Submit to TL",
  "5. Team Leader Review",
  "6. Consultant Review",
  "7. Department Verification",
];

function statusColor(status: string): "default" | "primary" | "warning" | "success" | "error" {
  switch (status) {
    case "DEPT_APPROVED_LOCKED_FOR_FEE": return "success";
    case "DEPT_REJECTED": return "error";
    case "CORRECTION_REQUESTED": return "warning";
    case "SUBMITTED_TO_TL":
    case "FORWARDED_TO_CONSULTANT":
    case "FORWARDED_TO_DEPARTMENT": return "primary";
    default: return "default";
  }
}

export default function AdmissionsPage() {
  const role = useAuthStore((s) => s.role);
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const activeUniversityName = iimtuDisplayName(useTenantStore((s) => s.activeUniversityName));

  const [summary, setSummary] = useState<DashboardSummary | null>(null);
  const [viewMode, setViewMode] = useState<"ALL" | "PENDING">("ALL");
  const [selected, setSelected] = useState<ApplicationDetail | null>(null);
  const [wfStatus, setWfStatus] = useState<WorkflowStatus | null>(null);
  const [auditRows, setAuditRows] = useState<AuditRow[]>([]);
  const [programmes, setProgrammes] = useState<ProgrammeOption[]>([]);
  const [sessions, setSessions] = useState<SessionOption[]>([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  // Step 1 Create Form
  const [fullName, setFullName] = useState("");
  const [email, setEmail] = useState("");
  const [phone, setPhone] = useState("");
  const [programmeId, setProgrammeId] = useState("");
  const [academicSessionId, setAcademicSessionId] = useState("");

  // Step 2 Edit Student Details Form
  const [editForm, setEditForm] = useState({
    fullName: "",
    dateOfBirth: "",
    gender: "",
    email: "",
    phone: "",
    addressLine: "",
    city: "",
    state: "",
    postalCode: "",
    highestQualification: "",
    previousInstitution: "",
    previousPercentage: "",
  });

  // Step 3 Document Upload
  const [docType, setDocType] = useState("MARKSHEET");
  const [docFile, setDocFile] = useState<File | null>(null);

  // Step 5/6/7 Comments
  const [comments, setComments] = useState("");

  const isDept = ["DEPARTMENT", "DEPARTMENT_ADMIN"].includes(role ?? "");
  const isReadOnlyAdmin = ["UNIVERSITY_ADMIN", "MULTI_UNIVERSITY_ADMIN", "PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "ADMIN"].includes(role ?? "");
  const isTL = role === "TEAMLEADER";
  const isConsultant = role === "CONSULTANT";
  const isVendor = role === "VENDOR";
  const isPlatformAdmin = role === "PLATFORM_SUPER_ADMIN" || role === "SUPER_ADMIN";
  const currentUserId = useAuthStore((s) => s.userId);

  const uq = useUnifiedQuery<ApplicationSummary>({
    pageKey: "admissions-applications",
    moduleKey: "admissions",
    resourceKey: "admissions",
    endpointBase: "/v1/admissions",
    extraParams: { pendingOnly: viewMode === "PENDING" },
    initialPageSize: 10,
    enabled: Boolean(activeUniversityId || isPlatformAdmin),
  });

  const populateEditForm = (d: ApplicationDetail) => {
    const a = d.applicant;
    setEditForm({
      fullName: a?.fullName ?? d.application.applicantName ?? "",
      dateOfBirth: a?.dateOfBirth ?? "",
      gender: a?.gender ?? "",
      email: a?.email ?? d.application.applicantEmail ?? "",
      phone: a?.phone ?? "",
      addressLine: a?.addressLine ?? "",
      city: a?.city ?? "",
      state: a?.state ?? "",
      postalCode: a?.postalCode ?? "",
      highestQualification: a?.highestQualification ?? "",
      previousInstitution: a?.previousInstitution ?? "",
      previousPercentage: a?.previousPercentage != null ? String(a.previousPercentage) : "",
    });
  };

  const loadAll = useCallback(async () => {
    if (!activeUniversityId && !isPlatformAdmin) {
      return;
    }
    setLoading(true);
    try {
      const [sRes, pRes, sesRes] = await Promise.allSettled([
        api.get<DashboardSummary>("/v1/admissions/dashboard"),
        api.get<{ content: ProgrammeOption[] }>("/v1/academic/programmes", { params: { page: 0, size: 100 } }),
        api.get<{ content: SessionOption[] }>("/v1/academic/sessions", { params: { page: 0, size: 100 } }),
      ]);
      if (sRes.status === "fulfilled") setSummary(sRes.value.data);
      if (pRes.status === "fulfilled") setProgrammes(pRes.value.data.content ?? []);
      if (sesRes.status === "fulfilled") setSessions(sesRes.value.data.content ?? []);
    } catch (err) {
      setError((err as ApiError).message || "Could not load admission data.");
    } finally {
      setLoading(false);
    }
  }, [activeUniversityId, isPlatformAdmin]);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  const openDetail = async (id: string) => {
    setError("");
    try {
      const [dRes, wRes, aRes] = await Promise.allSettled([
        api.get<ApplicationDetail>(`/v1/admissions/${id}`),
        api.get<WorkflowStatus>(`/v1/admissions/${id}/workflow`),
        api.get<AuditRow[]>(`/v1/admissions/${id}/audit`),
      ]);
      if (dRes.status === "fulfilled") {
        setSelected(dRes.value.data);
        populateEditForm(dRes.value.data);
      } else {
        setError(((dRes.reason as ApiError)?.message) || "Could not load application detail.");
      }
      if (wRes.status === "fulfilled") setWfStatus(wRes.value.data);
      if (aRes.status === "fulfilled") setAuditRows(aRes.value.data);
    } catch (err) {
      setError((err as ApiError).message || "Could not load application detail.");
    }
  };

  const createApplication = async () => {
    if (!fullName.trim() || !email.trim() || !phone.trim() || !programmeId || !academicSessionId) {
      setError("Complete full name, email, phone, programme, and academic session.");
      return;
    }
    setBusy(true); setError(""); setNotice("");
    try {
      const { data } = await api.post<ApplicationDetail>("/v1/admissions", {
        fullName: fullName.trim(),
        email: email.trim(),
        phone: phone.trim(),
        programmeId,
        academicSessionId,
      });
      setFullName(""); setEmail(""); setPhone("");
      setSelected(data);
      populateEditForm(data);
      setNotice(`Application ${data.application.applicationRef} created (Step 1 — DRAFT).`);
      await Promise.all([loadAll(), uq.refresh()]);
      await openDetail(data.application.id);
    } catch (err) {
      setError((err as ApiError).message || "Could not create application.");
    } finally { setBusy(false); }
  };

  const saveStudentDetails = async () => {
    if (!selected) return;
    if (!editForm.fullName.trim() || !editForm.email.trim() || !editForm.phone.trim()) {
      setError("Full name, email, and phone are mandatory.");
      return;
    }
    setBusy(true); setError(""); setNotice("");
    try {
      await api.patch<ApplicationDetail>(`/v1/admissions/${selected.application.id}`, {
        version: selected.application.version,
        fullName: editForm.fullName.trim(),
        dateOfBirth: editForm.dateOfBirth || null,
        gender: editForm.gender || null,
        email: editForm.email.trim(),
        phone: editForm.phone.trim(),
        addressLine: editForm.addressLine || null,
        city: editForm.city || null,
        state: editForm.state || null,
        postalCode: editForm.postalCode || null,
        highestQualification: editForm.highestQualification || null,
        previousInstitution: editForm.previousInstitution || null,
        previousPercentage: editForm.previousPercentage ? Number(editForm.previousPercentage) : null,
      });
      setNotice("Student details saved (Step 2).");
      await openDetail(selected.application.id);
      await Promise.all([loadAll(), uq.refresh()]);
    } catch (err) {
      setError((err as ApiError).message || "Could not update student details.");
    } finally { setBusy(false); }
  };

  const uploadDoc = async () => {
    if (!selected || !docFile) {
      setError("Choose a PDF, JPG, or PNG file to upload.");
      return;
    }
    setBusy(true); setError(""); setNotice("");
    try {
      const formData = new FormData();
      formData.append("documentType", docType);
      formData.append("file", docFile);
      await api.post(`/v1/admissions/${selected.application.id}/documents/upload`, formData, {
        headers: { "Content-Type": "multipart/form-data" },
      });
      setDocFile(null);
      setNotice(`Document "${docFile.name}" uploaded securely.`);
      await openDetail(selected.application.id);
    } catch (err) {
      setError((err as ApiError).message || "Could not upload document.");
    } finally { setBusy(false); }
  };

  const downloadDoc = async (doc: DocumentRow) => {
    if (!selected) return;
    setError("");
    try {
      const res = await api.get(`/v1/admissions/${selected.application.id}/documents/${doc.id}/download`, {
        responseType: "blob",
      });
      const url = window.URL.createObjectURL(res.data as Blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = doc.fileName;
      a.click();
      window.URL.revokeObjectURL(url);
    } catch (err) {
      const blob = (err as { response?: { data?: Blob } }).response?.data;
      if (blob instanceof Blob) {
        try {
          const parsed = JSON.parse(await blob.text()) as { message?: string; detail?: string };
          setError(parsed.message || parsed.detail || "Could not download document.");
          return;
        } catch {
          // fall through to default error message
        }
      }
      setError((err as ApiError).message || "Could not download document.");
    }
  };

  const verifyDoc = async (doc: DocumentRow, nextVerified: boolean) => {
    if (!selected) return;
    setBusy(true); setError(""); setNotice("");
    try {
      await api.post(`/v1/admissions/${selected.application.id}/documents/${doc.id}/verify`, {
        verified: nextVerified,
      });
      setNotice(nextVerified ? `Marked ${doc.fileName} as verified.` : `Removed verification from ${doc.fileName}.`);
      await openDetail(selected.application.id);
    } catch (err) {
      setError((err as ApiError).message || "Could not update document verification.");
    } finally { setBusy(false); }
  };

  const deleteDoc = async (doc: DocumentRow) => {
    if (!selected) return;
    setBusy(true); setError(""); setNotice("");
    try {
      await api.delete(`/v1/admissions/${selected.application.id}/documents/${doc.id}`);
      setNotice(`Removed ${doc.fileName}.`);
      await openDetail(selected.application.id);
    } catch (err) {
      setError((err as ApiError).message || "Could not delete document.");
    } finally { setBusy(false); }
  };

  const submitApp = async () => {
    if (!selected) return;
    setBusy(true); setError(""); setNotice("");
    try {
      await api.post<ApplicationDetail>(`/v1/admissions/${selected.application.id}/submit`, {
        version: selected.application.version,
      });
      setNotice("Application submitted to Team Leader (Step 4).");
      await openDetail(selected.application.id);
      await Promise.all([loadAll(), uq.refresh()]);
    } catch (err) {
      setError((err as ApiError).message || "Could not submit application.");
    } finally { setBusy(false); }
  };

  const runDecision = async (endpoint: string, decision: string) => {
    if (!selected) return;
    setBusy(true); setError(""); setNotice("");
    try {
      const { data } = await api.post<ApplicationDetail>(`/v1/admissions/${selected.application.id}/${endpoint}`, {
        version: selected.application.version,
        decision,
        comments: comments.trim() || null,
      });
      setComments("");
      setNotice(`Decision recorded: ${data.application.status.replaceAll("_", " ")}${data.application.enrollmentNumber ? ` · Enrollment No: ${data.application.enrollmentNumber}` : ""}`);
      await openDetail(data.application.id);
      await Promise.all([loadAll(), uq.refresh()]);
    } catch (err) {
      setError((err as ApiError).message || "Decision failed.");
    } finally { setBusy(false); }
  };

  const canEdit = Boolean(
    selected
    && isVendor
    && (selected.application.status === "DRAFT" || selected.application.status === "CORRECTION_REQUESTED")
  );
  const canUploadDoc = Boolean(
    canEdit
    || (selected && isConsultant && selected.application.status === "FORWARDED_TO_CONSULTANT")
  );

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Stack spacing={3}>
        <Paper
          sx={{
            position: "relative",
            overflow: "hidden",
            py: { xs: 2.5, sm: 3.5 },
            px: { xs: 2.5, sm: 4 },
            borderRadius: 4,
            color: "#FFFFFF",
            background: "linear-gradient(135deg, #18181B 0%, #450A0A 55%, #991B1B 100%)",
            boxShadow: "0 12px 32px rgba(24,24,27,.18)",
          }}
        >
          <Box
            aria-hidden="true"
            className="emums-ambient-glow"
            sx={{
              position: "absolute",
              top: "-80px",
              right: "-60px",
              width: 280,
              height: 280,
              borderRadius: "50%",
              background: "radial-gradient(circle, rgba(200,16,46,0.38) 0%, rgba(244,162,46,0.18) 48%, rgba(200,16,46,0) 72%)",
              pointerEvents: "none",
            }}
          />
          <Typography variant="overline" sx={{ color: "#FDE68A", letterSpacing: 1.4, fontWeight: 700 }}>
            Admission Management · Student Enrollment (Steps 1–7)
          </Typography>
          <Typography variant="h4" component="h1" sx={{ fontWeight: 800, color: "#FFFFFF", mt: 0.5 }}>
            {activeUniversityName || IIMTU_NAME}
          </Typography>
          <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.5 }}>
            Lead creation through Department Verification (Step 7). Steps 8–12 (fee payment &amp; LMS) remain separate.
          </Typography>
        </Paper>

        {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
        {notice && <Alert severity="success" onClose={() => setNotice("")}>{notice}</Alert>}

        {summary && (
          <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: { xs: "repeat(2, 1fr)", md: "repeat(4, 1fr)" } }}>
            {[
              { label: "Total Applications", val: summary.totalApplications },
              { label: "Pending TL (Step 5)", val: summary.submittedToTeamLeader },
              { label: "Pending Dept (Step 7)", val: summary.forwardedToDepartment },
              { label: "Approved & Locked", val: summary.approvedLockedForFee },
            ].map((k) => (
              <Card key={k.label} variant="outlined" sx={{ borderRadius: 3 }}>
                <CardContent>
                  <Typography variant="overline" color="text.secondary">{k.label}</Typography>
                  <Typography variant="h4" sx={{ fontWeight: 800 }}>{k.val}</Typography>
                </CardContent>
              </Card>
            ))}
          </Box>
        )}

        <Paper variant="outlined" sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3 }}>
          <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 2 }}>
            Admission Workflow (PDF Steps 1–7)
          </Typography>
          <Stepper activeStep={selected ? Math.max(0, selected.application.currentStep - 1) : 0} alternativeLabel>
            {PDF_STEPS.map((label) => (
              <Step key={label}><StepLabel>{label}</StepLabel></Step>
            ))}
          </Stepper>
        </Paper>

        {isVendor && (
          <Paper variant="outlined" sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3 }}>
            <Stack direction="row" spacing={1} sx={{ alignItems: "center", justifyContent: "space-between", mb: 2 }}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>Step 1 — Create New Application</Typography>
            </Stack>
            <Stack spacing={2}>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                <TextField fullWidth label="Student Full Name" value={fullName} onChange={(e) => setFullName(e.target.value)} />
                {(() => {
                  const emailNorm = email.trim().toLowerCase();
                  const existingApp = emailNorm.includes("@")
                    ? uq.rows.find((a) => (a.applicantEmail ?? "").trim().toLowerCase() === emailNorm)
                    : undefined;
                  return (
                    <TextField
                      fullWidth
                      type="email"
                      label="Email"
                      value={email}
                      onChange={(e) => setEmail(e.target.value)}
                      error={Boolean(existingApp)}
                      helperText={
                        existingApp
                          ? `Existing application found: ${existingApp.applicationRef} (${existingApp.applicantName})`
                          : undefined
                      }
                    />
                  );
                })()}
                <TextField fullWidth label="Phone" value={phone} onChange={(e) => setPhone(e.target.value)} />
              </Stack>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                <TextField select fullWidth label="Programme" value={programmeId} onChange={(e) => setProgrammeId(e.target.value)}>
                  {programmes.map((p) => <MenuItem key={p.id} value={p.id}>{p.name}</MenuItem>)}
                </TextField>
                <TextField select fullWidth label="Academic Session" value={academicSessionId} onChange={(e) => setAcademicSessionId(e.target.value)}>
                  {sessions.map((s) => <MenuItem key={s.id} value={s.id}>{s.sessionCode}</MenuItem>)}
                </TextField>
                <Button variant="contained" disabled={busy} onClick={() => void createApplication()} sx={{ flexShrink: 0, px: 3 }}>
                  Create Draft
                </Button>
              </Stack>
            </Stack>
          </Paper>
        )}
        {isReadOnlyAdmin && (
          <Alert severity="info" variant="outlined">
            Read-only oversight view: workflow actions (Steps 1–7) are strictly restricted to Vendor, Team Leader, Consultant, and Department roles.
          </Alert>
        )}

        {selected && (
          <Paper variant="outlined" sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3 }}>
            <Stack spacing={2.5}>
              <Box
                sx={{
                  p: { xs: 2.25, sm: 2.75 },
                  borderRadius: 3,
                  background: "linear-gradient(135deg, #09090B 0%, #2B0D14 55%, #7F1D1D 100%)",
                  color: "#FFFFFF",
                  boxShadow: "0 12px 28px rgba(24,24,27,0.16)",
                }}
              >
                <Stack direction={{ xs: "column", sm: "row" }} spacing={2} sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}>
                  <Box sx={{ minWidth: 0 }}>
                    <Stack direction="row" spacing={0.75} sx={{ flexWrap: "wrap", mb: 0.75 }}>
                      <Chip
                        size="small"
                        label={selected.application.applicationRef}
                        sx={{ bgcolor: "rgba(255,255,255,0.16)", color: "#FFFFFF", fontWeight: 800, fontFamily: "ui-monospace, monospace" }}
                      />
                      <Chip
                        size="small"
                        color={statusColor(selected.application.status)}
                        label={selected.application.status.replaceAll("_", " ")}
                        sx={{ fontWeight: 800 }}
                      />
                      {selected.application.enrollmentNumber && (
                        <Chip
                          size="small"
                          label={`Enrol: ${selected.application.enrollmentNumber}`}
                          sx={{ bgcolor: "rgba(244,162,46,0.22)", color: "#FDE68A", fontWeight: 700, fontFamily: "ui-monospace, monospace" }}
                        />
                      )}
                      {wfStatus && (
                        <Chip
                          size="small"
                          label={`Workflow v${wfStatus.workflowVersion}`}
                          sx={{ bgcolor: "rgba(255,255,255,0.12)", color: "#FFFFFF", fontWeight: 600 }}
                        />
                      )}
                    </Stack>
                    <Typography variant="h5" sx={{ fontWeight: 800, color: "#FFFFFF" }}>
                      {selected.application.applicantName}
                    </Typography>
                    <Typography variant="body2" sx={{ color: "rgba(255,255,255,0.82)" }}>
                      {selected.application.applicantEmail}
                    </Typography>
                  </Box>
                  <Box sx={{ minWidth: { sm: 180 }, p: 1.5, borderRadius: 2.5, bgcolor: "rgba(0,0,0,0.32)", border: "1px solid rgba(255,255,255,0.14)" }}>
                    <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "baseline", mb: 0.75 }}>
                      <Typography variant="caption" sx={{ color: "rgba(255,255,255,0.75)", fontWeight: 600 }}>
                        Step {selected.application.currentStep} of 7
                      </Typography>
                      <Typography variant="caption" sx={{ color: "#FDE68A", fontWeight: 800 }}>
                        {Math.round((Math.min(selected.application.currentStep, 7) / 7) * 100)}%
                      </Typography>
                    </Stack>
                    <LinearProgress
                      variant="determinate"
                      value={Math.min(100, Math.round((selected.application.currentStep / 7) * 100))}
                      sx={{
                        height: 6,
                        borderRadius: 999,
                        bgcolor: "rgba(255,255,255,0.16)",
                        "& .MuiLinearProgress-bar": {
                          borderRadius: 999,
                          background: "linear-gradient(90deg, #EF2E24 0%, #F4A22E 100%)",
                        },
                      }}
                    />
                  </Box>
                </Stack>
              </Box>

              {wfStatus && wfStatus.nextPermittedActions.length > 0 && (
                <Stack direction="row" spacing={1} useFlexGap sx={{ alignItems: "center", flexWrap: "wrap" }}>
                  <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 700 }}>Permitted Next Actions:</Typography>
                  {wfStatus.nextPermittedActions.map((act) => (
                    <Chip key={act} size="small" variant="outlined" color="primary" label={act.replaceAll("_", " ")} />
                  ))}
                </Stack>
              )}

              {canEdit && (
                <Box sx={{ p: 2, border: 1, borderColor: "divider", borderRadius: 2 }}>
                  <Typography variant="subtitle2" sx={{ mb: 1.5, fontWeight: 700 }}>
                    Step 2 — Fill / Update Student Details
                  </Typography>
                  <Stack spacing={1.5}>
                    <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                      <TextField size="small" fullWidth label="Full Name" value={editForm.fullName}
                        onChange={(e) => setEditForm({ ...editForm, fullName: e.target.value })} />
                      <TextField size="small" fullWidth type="date" label="Date of Birth" slotProps={{ inputLabel: { shrink: true } }}
                        value={editForm.dateOfBirth} onChange={(e) => setEditForm({ ...editForm, dateOfBirth: e.target.value })} />
                      <TextField size="small" select fullWidth label="Gender" value={editForm.gender}
                        onChange={(e) => setEditForm({ ...editForm, gender: e.target.value })}>
                        {["", "MALE", "FEMALE", "OTHER"].map((g) => <MenuItem key={g || "NONE"} value={g}>{g || "Select"}</MenuItem>)}
                      </TextField>
                    </Stack>
                    <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                      <TextField size="small" fullWidth label="Email" value={editForm.email}
                        onChange={(e) => setEditForm({ ...editForm, email: e.target.value })} />
                      <TextField size="small" fullWidth label="Phone" value={editForm.phone}
                        onChange={(e) => setEditForm({ ...editForm, phone: e.target.value })} />
                      <TextField size="small" fullWidth label="Address" value={editForm.addressLine}
                        onChange={(e) => setEditForm({ ...editForm, addressLine: e.target.value })} />
                    </Stack>
                    <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                      <TextField size="small" fullWidth label="City" value={editForm.city}
                        onChange={(e) => setEditForm({ ...editForm, city: e.target.value })} />
                      <TextField size="small" fullWidth label="State" value={editForm.state}
                        onChange={(e) => setEditForm({ ...editForm, state: e.target.value })} />
                      <TextField size="small" fullWidth label="Postal Code" value={editForm.postalCode}
                        onChange={(e) => setEditForm({ ...editForm, postalCode: e.target.value })} />
                    </Stack>
                    <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                      <TextField size="small" fullWidth label="Highest Qualification" value={editForm.highestQualification}
                        onChange={(e) => setEditForm({ ...editForm, highestQualification: e.target.value })} />
                      <TextField size="small" fullWidth label="Previous Institution" value={editForm.previousInstitution}
                        onChange={(e) => setEditForm({ ...editForm, previousInstitution: e.target.value })} />
                      <TextField size="small" fullWidth type="number" label="Percentage" slotProps={{ htmlInput: { min: 0, max: 100, step: 0.01 } }}
                        value={editForm.previousPercentage} onChange={(e) => setEditForm({ ...editForm, previousPercentage: e.target.value })} />
                    </Stack>
                    <Box>
                      <Button size="small" variant="outlined" disabled={busy} onClick={() => void saveStudentDetails()}>
                        Save Student Details (Step 2)
                      </Button>
                    </Box>
                  </Stack>
                </Box>
              )}

              {canUploadDoc && (
                <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "center" } }}>
                  <TextField select size="small" label="Doc Type" value={docType} onChange={(e) => setDocType(e.target.value)} sx={{ minWidth: 160 }}>
                    {["PHOTO", "ID_PROOF", "MARKSHEET", "CERTIFICATE"].map((t) => <MenuItem key={t} value={t}>{t}</MenuItem>)}
                  </TextField>
                  <Button variant="outlined" component="label" disabled={busy}>
                    {docFile ? docFile.name : "Choose PDF / JPG / PNG"}
                    <input
                      type="file"
                      hidden
                      accept=".pdf,.jpg,.jpeg,.png"
                      onChange={(e) => setDocFile(e.target.files?.[0] ?? null)}
                    />
                  </Button>
                  <Button variant="outlined" disabled={busy || !docFile} onClick={() => void uploadDoc()}>
                    Upload Doc
                  </Button>
                  {canEdit && (
                    <Button variant="contained" disabled={busy} onClick={() => void submitApp()}>Submit (Step 4)</Button>
                  )}
                </Stack>
              )}

              {selected.application.status === "SUBMITTED_TO_TL" && isTL && (
                <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                  <TextField fullWidth label="Team Leader comments (required for correction)" value={comments} onChange={(e) => setComments(e.target.value)} />
                  <Button variant="outlined" color="warning" disabled={busy} onClick={() => void runDecision("team-leader-review", "CORRECTION")}>Request Correction</Button>
                  <Button variant="contained" disabled={busy} onClick={() => void runDecision("team-leader-review", "FORWARD")}>Forward to Consultant</Button>
                </Stack>
              )}

              {selected.application.status === "FORWARDED_TO_CONSULTANT" && isConsultant && (
                <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                  <TextField fullWidth label="Consultant comments" value={comments} onChange={(e) => setComments(e.target.value)} />
                  <Button variant="outlined" color="warning" disabled={busy} onClick={() => void runDecision("consultant-review", "CORRECTION")}>Request Correction</Button>
                  <Button variant="contained" disabled={busy} onClick={() => void runDecision("consultant-review", "FORWARD")}>Forward to Department</Button>
                </Stack>
              )}

              {selected.application.status === "FORWARDED_TO_DEPARTMENT" && isDept && (
                <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                  <TextField fullWidth label="Department verification remarks / rejection reason" value={comments} onChange={(e) => setComments(e.target.value)} />
                  <Button variant="outlined" color="error" disabled={busy} onClick={() => void runDecision("department-verification", "REJECT")}>Reject</Button>
                  <Button variant="contained" color="success" disabled={busy} onClick={() => void runDecision("department-verification", "APPROVE")}>Approve &amp; Lock for Fee</Button>
                </Stack>
              )}

              <Typography variant="subtitle2">Documents ({selected.documents.length})</Typography>
              {selected.documents.length === 0 ? (
                <Typography variant="body2" color="text.secondary">No documents uploaded yet.</Typography>
              ) : (
                <Stack spacing={1}>
                  {selected.documents.map((d) => {
                    const isTerminal = wfStatus?.terminal ?? false;
                    const canVerifyDoc = !isTerminal && (isTL || isConsultant || isDept) && (!currentUserId || d.uploadedBy !== currentUserId);
                    const canDeleteDoc = !d.verified && (
                      canEdit || (isConsultant && selected.application.status === "FORWARDED_TO_CONSULTANT" && currentUserId != null && d.uploadedBy === currentUserId)
                    );
                    return (
                      <Stack key={d.id} direction={{ xs: "column", sm: "row" }} spacing={1}
                        sx={{ alignItems: { sm: "center" }, justifyContent: "space-between", p: 1.25, border: 1, borderColor: "divider", borderRadius: 2 }}>
                        <Stack direction="row" spacing={1} useFlexGap sx={{ alignItems: "center", flexWrap: "wrap" }}>
                          <Chip size="small" label={d.documentType} variant="outlined" />
                          <Typography variant="body2" sx={{ fontWeight: 600 }}>{d.fileName}</Typography>
                          <Chip size="small" color={d.verified ? "success" : "default"} label={d.verified ? "Verified ✓" : "Pending"} />
                        </Stack>
                        <Stack direction="row" spacing={1}>
                          <Button size="small" variant="outlined" onClick={() => void downloadDoc(d)}>Download</Button>
                          {canVerifyDoc && (
                            <Button size="small" color={d.verified ? "warning" : "success"} variant="outlined" disabled={busy}
                              onClick={() => void verifyDoc(d, !d.verified)}>
                              {d.verified ? "Unverify" : "Verify"}
                            </Button>
                          )}
                          {canDeleteDoc && (
                            <Button size="small" color="error" variant="outlined" disabled={busy} onClick={() => void deleteDoc(d)}>
                              Remove
                            </Button>
                          )}
                        </Stack>
                      </Stack>
                    );
                  })}
                </Stack>
              )}

              <Typography variant="subtitle2">Approval History ({selected.history.length})</Typography>
              <Stack spacing={0.5}>
                {selected.history.map((h) => (
                  <Typography key={h.id} variant="body2" color="text.secondary">
                    {new Date(h.occurredAt).toLocaleString()} · Step {h.fromStep}→{h.toStep} · <strong>{h.action}</strong> ({h.actorRole}){h.comments ? ` — ${h.comments}` : ""}
                  </Typography>
                ))}
              </Stack>

              {auditRows.length > 0 && (
                <Box component="details">
                  <Box component="summary" sx={{ cursor: "pointer", fontWeight: 700, fontSize: "0.875rem" }}>
                    Audit Trail ({auditRows.length})
                  </Box>
                  <Stack spacing={0.5} sx={{ mt: 1 }}>
                    {auditRows.map((a) => (
                      <Typography key={a.id} variant="caption" color="text.secondary">
                        {new Date(a.occurredAt).toLocaleString()} · <strong>{a.eventType}</strong> ({a.actorRole})
                        {a.previousState || a.newState ? ` · ${a.previousState ?? "—"} → ${a.newState ?? "—"}` : ""}
                        {a.details ? ` · ${a.details}` : ""}
                      </Typography>
                    ))}
                  </Stack>
                </Box>
              )}
            </Stack>
          </Paper>
        )}

        <Paper variant="outlined" sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3 }}>
          <Stack spacing={2}>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}
              sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                {viewMode === "PENDING" ? "Pending My Verification" : "All Applications"} ({uq.totalElements})
              </Typography>
              {uq.rows.length > 0 && (
                <Button
                  size="small"
                  variant="text"
                  onClick={() => uq.toggleSelectAllOnPage(uq.rows.map((a) => a.id))}
                >
                  {uq.rows.every((a) => uq.selectedIds.includes(a.id))
                    ? "Unselect page"
                    : "Select page"}
                </Button>
              )}
            </Stack>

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
                void loadAll();
              }}
              presets={uq.presets}
              activePresetId={uq.activePresetId}
              onApplyPreset={uq.applyPreset}
              onSavePreset={uq.savePreset}
              onDeletePreset={uq.deletePreset}
              onSetDefaultPreset={uq.setDefaultPreset}
              onExport={uq.runExport}
              placeholder="Search name, application ref, email, enrollment no..."
              leadingActions={
                <Stack direction="row" spacing={0.75}>
                  <Button
                    size="small"
                    variant={viewMode === "ALL" ? "contained" : "outlined"}
                    onClick={() => {
                      setViewMode("ALL");
                      uq.setPage(0);
                    }}
                  >
                    All
                  </Button>
                  <Button
                    size="small"
                    variant={viewMode === "PENDING" ? "contained" : "outlined"}
                    onClick={() => {
                      setViewMode("PENDING");
                      uq.setPage(0);
                    }}
                  >
                    Pending My Action
                  </Button>
                </Stack>
              }
            />

            {loading || uq.loading ? (
              <Box sx={{ py: 3, display: "flex", justifyContent: "center" }}>
                <CircularProgress size={24} />
              </Box>
            ) : uq.rows.length === 0 ? (
              <Alert severity="info">
                {viewMode === "PENDING"
                  ? "No applications are currently waiting for your verification action."
                  : "No admission applications match the current search and filter criteria."}
              </Alert>
            ) : (
              <>
                <Stack spacing={1.25}>
                  {uq.rows.map((app) => (
                    <Box key={app.id} sx={{ p: 1.75, border: 1, borderColor: uq.selectedIds.includes(app.id) ? "primary.main" : "divider", borderRadius: 2 }}>
                      <Stack direction={{ xs: "column", sm: "row" }} spacing={1} sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}>
                        <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                          <Checkbox
                            size="small"
                            checked={uq.selectedIds.includes(app.id)}
                            onChange={() => uq.toggleSelectId(app.id)}
                            slotProps={{ input: { "aria-label": `Select ${app.applicationRef}` } }}
                          />
                          <Box>
                            <Stack direction="row" spacing={1} useFlexGap sx={{ alignItems: "center", flexWrap: "wrap" }}>
                              <Typography sx={{ fontWeight: 700 }}>{app.applicantName} · {app.applicationRef}</Typography>
                              <Chip size="small" color={statusColor(app.status)} label={app.status.replaceAll("_", " ")} />
                              {app.enrollmentNumber && <Chip size="small" color="success" variant="outlined" label={app.enrollmentNumber} />}
                            </Stack>
                            <Typography variant="body2" color="text.secondary">
                              {app.applicantEmail} · Step {app.currentStep}/7{app.lockedForFeePayment ? " · Locked for Fee Payment" : ""}
                            </Typography>
                          </Box>
                        </Stack>
                        <Button size="small" variant="outlined" onClick={() => void openDetail(app.id)}>Open</Button>
                      </Stack>
                    </Box>
                  ))}
                </Stack>
                <PaginationBar
                  totalItems={uq.totalElements}
                  page={uq.page}
                  pageSize={uq.size}
                  onPageChange={uq.setPage}
                  onPageSizeChange={uq.setSize}
                  pageSizeOptions={[10, 20, 50, 100]}
                />
              </>
            )}
          </Stack>
        </Paper>
      </Stack>
    </Container>
  );
}
