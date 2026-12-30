import { useCallback, useEffect, useRef, useState } from "react";
import {
  Alert, Box, Button, Checkbox, Chip, CircularProgress, Container, FormControlLabel,
  MenuItem, Radio, Stack, Step, StepLabel, Stepper, TextField, Tooltip, Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useAuthStore } from "../../shared/authStore";
import { canApproveExams } from "../../shared/roles";
import { useTenantStore } from "../../shared/tenantStore";
import PaginationBar from "./PaginationBar";
import PageGuideCard from "./PageGuideCard";
import ApprovalActionDialog from "./ApprovalActionDialog";
import { UnifiedFilterToolbar } from "../../shared/query/UnifiedFilterToolbar";
import { useUnifiedQuery } from "../../shared/query/useUnifiedQuery";

type Difficulty = "EASY" | "MEDIUM" | "HARD";
type QuestionType =
  | "SINGLE_CHOICE"
  | "MULTIPLE_CHOICE"
  | "MCQ"
  | "MULTIPLE_SELECT"
  | "TRUE_FALSE"
  | "SHORT_ANSWER"
  | "LONG_ANSWER"
  | "DESCRIPTIVE"
  | "NUMERICAL"
  | "FILE_UPLOAD";

const QUESTION_TYPE_OPTIONS: { value: QuestionType; label: string; isChoice: boolean }[] = [
  { value: "SINGLE_CHOICE", label: "Single Choice", isChoice: true },
  { value: "MULTIPLE_CHOICE", label: "Multiple Choice", isChoice: true },
  { value: "MCQ", label: "MCQ", isChoice: false },
  { value: "MULTIPLE_SELECT", label: "Multiple Select", isChoice: false },
  { value: "TRUE_FALSE", label: "True / False", isChoice: false },
  { value: "SHORT_ANSWER", label: "Short Answer", isChoice: false },
  { value: "LONG_ANSWER", label: "Long Answer", isChoice: false },
  { value: "DESCRIPTIVE", label: "Descriptive", isChoice: false },
  { value: "NUMERICAL", label: "Numerical", isChoice: false },
  { value: "FILE_UPLOAD", label: "File Upload", isChoice: false },
];

const isChoiceType = (qt: QuestionType) =>
  qt === "SINGLE_CHOICE" ||
  qt === "MULTIPLE_CHOICE" ||
  qt === "MCQ" ||
  qt === "MULTIPLE_SELECT" ||
  qt === "TRUE_FALSE";

const isSingleCorrectType = (qt: QuestionType) =>
  qt === "SINGLE_CHOICE" || qt === "TRUE_FALSE";

type Status = "DRAFT" | "PUBLISHED";
type Question = {
  questionVersionId: string; questionId: string; subjectId: string; subjectName: string | null; difficulty: Difficulty;
  questionType: QuestionType; text: string; status: Status;
};
type Option = { text: string; correct: boolean };
type Version = Omit<Question, "questionVersionId"> & {
  versionId: string; versionNumber: number; options: (Option & { id: string })[];
};
type Form = {
  subjectName: string;
  difficulty: Difficulty;
  questionType: QuestionType;
  text: string;
  options: Option[];
  maximumMarks: string;
  expectedAnswer: string;
  evaluationGuidelines: string;
};

type UniversityOpt = { id: string; code: string; name: string; status: string };
type OfferingOpt = { id: string; universityId: string; programmeName: string; specialisationName: string | null; departmentName: string; status: string };
type SessionOpt = { id: string; universityId: string; sessionCode: string; status: string };
type StructureOpt = { id: string; programmeOfferingId: string; structureVersion: number; totalDurationYears: number; status: string };
type SemesterOpt = { id: string; academicYearNumber: number; semesterNumber: number; semesterName: string };
type SubjectOpt = { id: string; universityId: string; subjectCode: string; subjectName: string; status: string };
type PageRes<T> = { content: T[] };

const QUESTION_BANK_STEPS = [
  { label: "Academic Context", tip: "Select Programme, Session, Structure, Year/Semester and Course." },
  { label: "Question Type & Marks", tip: "Choose difficulty, question type (MCQ, Descriptive, etc.) and marks." },
  { label: "Author Content", tip: "Write question text, options or expected answer and evaluation guidelines." },
  { label: "Save Draft Version", tip: "Save the question as an editable draft version for review." },
  { label: "Publish Version", tip: "Publish to lock an immutable version for Blueprints and Papers." },
];

const emptyForm = (): Form => ({
  subjectName: "", difficulty: "MEDIUM", questionType: "SINGLE_CHOICE", text: "",
  options: [{ text: "", correct: false }, { text: "", correct: false }],
  maximumMarks: "5", expectedAnswer: "", evaluationGuidelines: "",
});

const sectionSx = {
  py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, bgcolor: "background.paper", border: 1,
  borderColor: "divider", borderRadius: 3, boxShadow: "0 4px 18px rgba(30,41,59,.045)",
};

export default function QuestionBankPage() {
  const role = useAuthStore((state) => state.role);
  const activeUniversityId = useTenantStore((state) => state.activeUniversityId);
  const activeUniversityName = useTenantStore((state) => state.activeUniversityName);
  const admin = canApproveExams(role);

  const [status, setStatus] = useState<Status>("PUBLISHED");
  const [, setItems] = useState<Question[]>([]);
  const [, setLoading] = useState(false);

  const uq = useUnifiedQuery<Record<string, any>>({
    pageKey: "question-bank-versions",
    moduleKey: "question-bank",
    resourceKey: "question-bank-versions",
    endpointBase: "/v1/question-bank/versions",
    exportJobBase: "/v1/exports/jobs",
    initialPageSize: 10,
  });
  const [busy, setBusy] = useState(false);
  const [publishDialogOpen, setPublishDialogOpen] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  const [form, setForm] = useState<Form>(emptyForm);
  const [revisionOf, setRevisionOf] = useState<Version | null>(null);
  const [selected, setSelected] = useState<Version | null>(null);
  const [subject] = useState("");
  const [difficulty] = useState("");
  const [type] = useState("");
  const loadSequence = useRef(0);

  // Academic master cascading dropdown state
  const [universities, setUniversities] = useState<UniversityOpt[]>([]);
  const [offerings, setOfferings] = useState<OfferingOpt[]>([]);
  const [sessions, setSessions] = useState<SessionOpt[]>([]);
  const [structures, setStructures] = useState<StructureOpt[]>([]);
  const [semesters, setSemesters] = useState<SemesterOpt[]>([]);
  const [subjects, setSubjects] = useState<SubjectOpt[]>([]);

  const [uniId, setUniId] = useState(activeUniversityId ?? "");
  const [offeringId, setOfferingId] = useState("");
  const [sessionId, setSessionId] = useState("");
  const [structureId, setStructureId] = useState("");
  const [semesterId, setSemesterId] = useState("");
  const [selectedSubjectId, setSelectedSubjectId] = useState("");

  useEffect(() => {
    if (activeUniversityId) {
      setUniId(activeUniversityId);
      setOfferingId("");
      setSessionId("");
      setStructureId("");
      setSemesterId("");
      setSelectedSubjectId("");
    }
  }, [activeUniversityId]);

  useEffect(() => {
    Promise.all([
      api.get<PageRes<UniversityOpt>>("/v1/academic/universities", { params: { page: 0, size: 100 } }).catch(() => ({ data: { content: [] } })),
      api.get<PageRes<OfferingOpt>>("/v1/academic/programme-offerings", { params: { page: 0, size: 100 } }).catch(() => ({ data: { content: [] } })),
      api.get<PageRes<SessionOpt>>("/v1/academic/sessions", { params: { page: 0, size: 100 } }).catch(() => ({ data: { content: [] } })),
      api.get<PageRes<StructureOpt>>("/v1/academic/structures", { params: { page: 0, size: 100 } }).catch(() => ({ data: { content: [] } })),
      api.get<PageRes<SubjectOpt>>("/v1/academic/subjects", { params: { page: 0, size: 100 } }).catch(() => ({ data: { content: [] } })),
    ]).then(([uRes, oRes, sRes, stRes, subRes]) => {
      const activeUnis = uRes.data.content.filter((u) => u.status === "ACTIVE");
      setUniversities(activeUnis);
      setUniId((prev) => prev || activeUniversityId || activeUnis[0]?.id || "");
      setOfferings(oRes.data.content.filter((o) => o.status === "ACTIVE"));
      setSessions(sRes.data.content.filter((s) => s.status === "ACTIVE"));
      setStructures(stRes.data.content.filter((s) => s.status === "ACTIVE"));
      setSubjects(subRes.data.content.filter((s) => s.status === "ACTIVE"));
    });
  }, [activeUniversityId]);

  useEffect(() => {
    if (!structureId) {
      setSemesters([]);
      setSemesterId("");
      return;
    }
    api.get<SemesterOpt[]>(`/v1/academic/structures/${structureId}/semesters`)
      .then((res) => setSemesters(res.data))
      .catch(() => setSemesters([]));
  }, [structureId]);

  const load = useCallback(async () => {
    const request = ++loadSequence.current;
    setLoading(true);
    setError("");
    try {
      const { data } = await api.get<Question[]>("/v1/question-bank/versions", {
        params: {
          status, page: 0, size: 100,
          subjectName: subject || undefined,
          difficulty: difficulty || undefined,
          questionType: type || undefined,
        },
      });
      if (request === loadSequence.current) setItems(data);
    } catch (reason) {
      if (request === loadSequence.current) {
        setItems([]);
        setError((reason as ApiError).message || "Questions could not be loaded.");
      }
    } finally {
      if (request === loadSequence.current) setLoading(false);
    }
  }, [status, subject, difficulty, type, activeUniversityId]);

  useEffect(() => {
    void load();
    return () => { loadSequence.current++; };
  }, [load]);

  const openVersion = async (id: string) => {
    setBusy(true); setError("");
    try {
      const { data } = await api.get<Version>(`/v1/question-bank/versions/${id}`);
      setSelected(data);
    } catch (reason) {
      setError((reason as ApiError).message || "Question could not be loaded.");
    } finally { setBusy(false); }
  };

  const revise = (version: Version) => {
    setRevisionOf(version);
    setForm({
      subjectName: version.subjectName ?? "", difficulty: version.difficulty, questionType: version.questionType,
      text: version.text, options: version.options.map(({ text, correct }) => ({ text, correct })),
      maximumMarks: "5", expectedAnswer: "", evaluationGuidelines: "",
    });
    setSelected(null); setSuccess(""); setError("");
    document.getElementById("question-editor")?.scrollIntoView({ behavior: "smooth" });
  };

  const save = async () => {
    if (!form.text.trim()) { setError("Enter the question."); return; }

    if (!isChoiceType(form.questionType)) {
      if (!selectedSubjectId) {
        setError("Select a Course / Subject from the dropdown for descriptive/extended question types.");
        return;
      }
      setBusy(true); setError(""); setSuccess("");
      try {
        await api.post("/v1/academic/question-versions/descriptive", {
          subjectId: selectedSubjectId,
          questionType: form.questionType,
          difficulty: form.difficulty,
          questionText: form.text.trim(),
          maximumMarks: Number(form.maximumMarks) > 0 ? Number(form.maximumMarks) : 5,
          expectedAnswer: form.expectedAnswer.trim() || null,
          evaluationGuidelines: form.evaluationGuidelines.trim() || null,
        });
        setRevisionOf(null); setForm(emptyForm());
        setSuccess(`Draft ${form.questionType.replaceAll("_", " ")} question saved.`);
        if (status === "DRAFT" && uq.page === 0) await Promise.all([load(), uq.refresh()]);
        else { uq.setPage(0); setStatus("DRAFT"); void uq.refresh(); }
      } catch (reason) {
        setError((reason as ApiError).message || "Question could not be saved.");
      } finally { setBusy(false); }
      return;
    }

    const correct = form.options.filter((option) => option.correct).length;
    if (!form.subjectName.trim()) { setError("Select a course/subject or enter a subject name."); return; }
    if (form.options.some((option) => !option.text.trim())) { setError("Enter text for every option."); return; }
    if (correct === 0 || (isSingleCorrectType(form.questionType) && correct !== 1)) {
      setError(isSingleCorrectType(form.questionType) ? "Select one correct option." : "Select at least one correct option.");
      return;
    }
    const apiChoiceType = isSingleCorrectType(form.questionType) ? "SINGLE_CHOICE" : "MULTIPLE_CHOICE";
    setBusy(true); setError(""); setSuccess("");
    try {
      const path = revisionOf ? `/v1/question-bank/questions/${revisionOf.questionId}/versions`
        : "/v1/question-bank/questions";
      const { data } = await api.post<Version>(path, { ...form, questionType: apiChoiceType, subjectName: form.subjectName.trim() });
      setSelected(data); setRevisionOf(null); setForm(emptyForm());
      setSuccess(`Draft version ${data.versionNumber} saved.`);
      if (status === "DRAFT" && uq.page === 0) await Promise.all([load(), uq.refresh()]);
      else { uq.setPage(0); setStatus("DRAFT"); void uq.refresh(); }
    } catch (reason) {
      setError((reason as ApiError).message || "Question could not be saved.");
    } finally { setBusy(false); }
  };

  const publish = async (comment: string) => {
    if (!selected) return;
    setBusy(true); setError(""); setSuccess("");
    try {
      const { data } = await api.post<Version>(
        `/v1/question-bank/versions/${selected.versionId}/publish`,
        comment ? { comment } : undefined,
      );
      setSelected(data);
      setPublishDialogOpen(false);
      setSuccess(comment ? `Question version published. Comment: "${comment}"` : "Question version published.");
      await load();
    } catch (reason) {
      setError((reason as ApiError).message || "Question could not be published.");
    } finally { setBusy(false); }
  };

  const filteredOfferings = offerings.filter((o) => !uniId || o.universityId === uniId);
  const filteredSessions = sessions.filter((s) => !uniId || s.universityId === uniId);
  const filteredStructures = structures.filter((st) => !offeringId || st.programmeOfferingId === offeringId);
  const filteredSubjects = subjects.filter((sub) => !uniId || sub.universityId === uniId);

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Stack spacing={3}>
        <Box sx={{
          py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 4, border: "none",
          background: "linear-gradient(135deg, #18181B 0%, #450A0A 55%, #991B1B 100%)", color: "#FFFFFF", boxShadow: "0 10px 28px rgba(24,24,27,.16)",
        }}>
          <Typography variant="overline" sx={{ color: "#FDE68A", fontWeight: 700, letterSpacing: ".08em" }}>
            Content workspace
          </Typography>
          <Typography variant="h4" component="h1" sx={{ fontWeight: 800, color: "#FFFFFF" }}>Question Bank</Typography>
          <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
            Create course-linked questions using academic master dropdowns and manage immutable versions.
          </Typography>
        </Box>

        <Box sx={{
          py: { xs: 2.5, sm: 3 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3.5, border: "1px solid #DCE5EE",
          bgcolor: "background.paper", boxShadow: "0 4px 18px rgba(30,41,59,.045)",
        }}>
          <Stack spacing={1.5}>
            <Box>
              <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                <Box sx={{
                  width: 30, height: 30, borderRadius: 2, display: "grid", placeItems: "center",
                  bgcolor: "secondary.light", color: "secondary.dark", fontWeight: 800,
                }}>✦</Box>
                <Typography variant="h6">Create & publish a question in 5 steps</Typography>
              </Stack>
              <Typography variant="body2" color="text.secondary">
                Follow each step below so every question is cleanly mapped to a semester, course, and immutable version.
              </Typography>
            </Box>
            <Stepper alternativeLabel activeStep={-1} sx={{
              overflowX: "auto", px: { xs: 0, sm: 1 },
              "& .MuiStepLabel-label": { typography: "caption", mt: 0.5 },
              "& .MuiStepIcon-root": { color: "#B8C9D9" },
              "& .MuiStepConnector-line": { borderColor: "#DCE5EE" },
            }}>
              {QUESTION_BANK_STEPS.map((step) => (
                <Step key={step.label}>
                  <Tooltip title={step.tip}>
                    <StepLabel>{step.label}</StepLabel>
                  </Tooltip>
                </Step>
              ))}
            </Stepper>
            <PageGuideCard
              title="How Question Bank Works & Who Can Publish / Approve"
              purpose="Create reusable, semester- and course-linked questions across all supported formats (Single Choice, Multiple Choice, MCQ, True/False, Short Answer, Long Answer, Descriptive, Numerical, File Upload)."
              rules="Drafts can be revised freely. Once published, a question version is locked and immutable for use in Blueprints and Question Papers."
              approvers="Exam Controller or University Admin. Question creators cannot approve or publish their own drafts."
            />
          </Stack>
        </Box>

        {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
        {success && <Alert severity="success" onClose={() => setSuccess("")}>{success}</Alert>}

        <Box component="section" aria-labelledby="questions-heading" sx={sectionSx}>
          <Stack spacing={2}>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={1} sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}>
              <Typography id="questions-heading" variant="h6">Question versions ({uq.totalElements})</Typography>
              {uq.rows.length > 0 && (
                <Button
                  size="small"
                  variant="text"
                  onClick={() => uq.toggleSelectAllOnPage(uq.rows.map((r) => String(r.id ?? r.questionVersionId)))}
                >
                  {uq.rows.every((r) => uq.selectedIds.includes(String(r.id ?? r.questionVersionId)))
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
                void load();
              }}
              presets={uq.presets}
              activePresetId={uq.activePresetId}
              onApplyPreset={uq.applyPreset}
              onSavePreset={uq.savePreset}
              onDeletePreset={uq.deletePreset}
              onSetDefaultPreset={uq.setDefaultPreset}
              onExport={uq.runExport}
              placeholder="Search question text, subject, type, difficulty..."
            />

            {uq.loading ? (
              <Box sx={{ py: 3, display: "flex", justifyContent: "center" }}>
                <CircularProgress aria-label="Loading questions" />
              </Box>
            ) : uq.rows.length === 0 ? (
              <Typography color="text.secondary">No question versions match the current search and filter criteria.</Typography>
            ) : (
              <Stack spacing={1.25}>
                {uq.rows.map((item) => {
                  const rowId = String(item.id ?? item.questionVersionId);
                  const text = String(item.questionText ?? item.text ?? "");
                  const qType = String(item.questionType ?? "");
                  const subjectLabel = String(item.subjectName ?? item.subjectId ?? "—");
                  return (
                    <Box key={rowId} sx={{ border: 1, borderColor: uq.selectedIds.includes(rowId) ? "primary.main" : "divider", borderRadius: 2.5, p: 2, bgcolor: "#F8FAFC", overflowWrap: "anywhere" }}>
                      <Stack direction={{ xs: "column", sm: "row" }} spacing={1} sx={{ alignItems: { sm: "center" } }}>
                        <Checkbox
                          size="small"
                          checked={uq.selectedIds.includes(rowId)}
                          onChange={() => uq.toggleSelectId(rowId)}
                          slotProps={{ input: { "aria-label": `Select question ${rowId}` } }}
                        />
                        <Box sx={{ flexGrow: 1 }}>
                          <Typography sx={{ fontWeight: 600 }}>{text}</Typography>
                          <Typography variant="body2" color="text.secondary">
                            {item.difficulty} · {qType.replaceAll("_", " ")} · Subject: {subjectLabel}
                          </Typography>
                        </Box>
                        <Chip label={String(item.status)} size="small" color={item.status === "PUBLISHED" ? "success" : "default"} />
                        <Button size="small" variant="outlined" disabled={busy} onClick={() => void openVersion(rowId)}>
                          View
                        </Button>
                      </Stack>
                    </Box>
                  );
                })}
              </Stack>
            )}

            <PaginationBar
              totalItems={uq.totalElements}
              page={uq.page}
              pageSize={uq.size}
              onPageChange={uq.setPage}
              onPageSizeChange={uq.setSize}
              pageSizeOptions={[10, 20, 50, 100]}
            />
          </Stack>
        </Box>

        {selected && (
          <Box component="section" aria-label="Selected question version" sx={{ ...sectionSx, overflowWrap: "anywhere" }}>
            <Stack spacing={1.25}>
              <Stack direction="row" spacing={1} sx={{ alignItems: "center", justifyContent: "space-between" }}>
                <Typography variant="h6">Version {selected.versionNumber} · {selected.status}</Typography>
                <Chip size="small" label={selected.status} color={selected.status === "PUBLISHED" ? "success" : "default"} />
              </Stack>
              <Typography>{selected.text}</Typography>
              <Typography variant="caption" color="text.secondary">
                Question ID: {selected.questionId} · Version ID: {selected.versionId}
              </Typography>
              {selected.options.map((option) => (
                <Typography key={option.id} sx={{ color: option.correct ? "success.main" : "text.primary", fontWeight: option.correct ? 600 : 400 }}>
                  {option.correct ? "✓ " : "○ "}{option.text}
                </Typography>
              ))}
              <Stack direction="row" sx={{ mt: 1, flexWrap: "wrap", gap: 1 }}>
                <Button variant="outlined" disabled={busy} onClick={() => revise(selected)}>Create new version</Button>
                {admin && selected.status === "DRAFT" && (
                  <Button disabled={busy} variant="contained" color="success" onClick={() => setPublishDialogOpen(true)}>
                    Publish
                  </Button>
                )}
                <Button onClick={() => setSelected(null)}>Close</Button>
              </Stack>
            </Stack>
          </Box>
        )}

        <Box id="question-editor" component="section" aria-labelledby="editor-heading" sx={{ ...sectionSx, scrollMarginTop: 16 }}>
          <Stack spacing={2}>
            <Typography id="editor-heading" variant="h6">
              {revisionOf ? `New version of ${revisionOf.questionId}` : "Create question"}
            </Typography>

            <Box sx={{ display: "flex", alignItems: "center", justifyContent: "space-between", flexWrap: "wrap", gap: 1 }}>
              <Typography variant="subtitle2" color="text.secondary">
                Academic Context (Cascading Dropdowns)
              </Typography>
              {activeUniversityName && (
                <Chip size="small" color="primary" variant="outlined" label={`University: ${activeUniversityName}`} />
              )}
            </Box>
            <Box sx={{ display: "grid", gap: 1.5, gridTemplateColumns: { xs: "1fr", sm: "1fr 1fr", md: "1fr 1fr 1fr" } }}>
              <TextField select size="small" label="Programme & Specialisation" value={offeringId} disabled={!uniId && universities.length > 0}
                onChange={(e) => {
                  setOfferingId(e.target.value);
                  setStructureId(""); setSemesterId("");
                }}>
                {filteredOfferings.map((o) => (
                  <MenuItem key={o.id} value={o.id}>
                    {o.programmeName}{o.specialisationName ? ` — ${o.specialisationName}` : ""} ({o.departmentName})
                  </MenuItem>
                ))}
              </TextField>

              <TextField select size="small" label="Academic Session" value={sessionId} disabled={!uniId}
                onChange={(e) => setSessionId(e.target.value)}>
                {filteredSessions.map((s) => <MenuItem key={s.id} value={s.id}>{s.sessionCode}</MenuItem>)}
              </TextField>

              <TextField select size="small" label="Structure / Duration" value={structureId} disabled={!offeringId}
                onChange={(e) => { setStructureId(e.target.value); setSemesterId(""); }}>
                {filteredStructures.map((st) => (
                  <MenuItem key={st.id} value={st.id}>v{st.structureVersion} ({st.totalDurationYears} yrs)</MenuItem>
                ))}
              </TextField>

              <TextField select size="small" label="Year / Semester" value={semesterId} disabled={!structureId}
                onChange={(e) => setSemesterId(e.target.value)}>
                {semesters.map((sem) => (
                  <MenuItem key={sem.id} value={sem.id}>Year {sem.academicYearNumber} · {sem.semesterName}</MenuItem>
                ))}
              </TextField>

              <TextField select size="small" label="Course / Subject" value={selectedSubjectId} disabled={!uniId}
                onChange={(e) => {
                  const id = e.target.value;
                  setSelectedSubjectId(id);
                  const found = filteredSubjects.find((s) => s.id === id);
                  if (found) setForm((prev) => ({ ...prev, subjectName: found.subjectName }));
                }}>
                {filteredSubjects.map((s) => (
                  <MenuItem key={s.id} value={s.id}>{s.subjectCode} — {s.subjectName}</MenuItem>
                ))}
              </TextField>
            </Box>

            <TextField
              label="Subject name (auto-filled from Course dropdown)"
              required
              value={form.subjectName}
              onChange={(e) => setForm({ ...form, subjectName: e.target.value })}
              slotProps={{ htmlInput: { maxLength: 150 } }}
            />

            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField select fullWidth label="Difficulty" value={form.difficulty}
                onChange={(e) => setForm({ ...form, difficulty: e.target.value as Difficulty })}>
                {["EASY", "MEDIUM", "HARD"].map((item) => <MenuItem key={item} value={item}>{item}</MenuItem>)}
              </TextField>
              <TextField select fullWidth label="Question type" value={form.questionType}
                onChange={(e) => {
                  const nextType = e.target.value as QuestionType;
                  const nextOptions = nextType === "TRUE_FALSE"
                    ? [{ text: "True", correct: true }, { text: "False", correct: false }]
                    : form.options.map((option) => ({ ...option, correct: false }));
                  setForm({ ...form, questionType: nextType, options: nextOptions });
                }}>
                {QUESTION_TYPE_OPTIONS.map((opt) => (
                  <MenuItem key={opt.value} value={opt.value}>{opt.label}</MenuItem>
                ))}
              </TextField>
            </Stack>

            <TextField label="Question" required multiline minRows={2} value={form.text}
              onChange={(e) => setForm({ ...form, text: e.target.value })} slotProps={{ htmlInput: { maxLength: 20000 } }} />

            {isChoiceType(form.questionType) ? (
              <>
                <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                  {isSingleCorrectType(form.questionType)
                    ? "Select the single correct answer using the radio button."
                    : "Select one or more correct answers using the checkboxes."}
                </Typography>
                {form.options.map((option, index) => (
                  <Stack key={index} direction={{ xs: "column", sm: "row" }} spacing={1} sx={{ alignItems: { sm: "center" } }}>
                    <TextField fullWidth required label={`Option ${index + 1}`} value={option.text}
                      slotProps={{ htmlInput: { maxLength: 4000 } }}
                      onChange={(e) => setForm({ ...form, options: form.options.map((item, i) => i === index ? { ...item, text: e.target.value } : item) })} />
                    <FormControlLabel
                      label={isSingleCorrectType(form.questionType) ? "Correct" : "Correct"}
                      control={
                        isSingleCorrectType(form.questionType) ? (
                          <Radio
                            checked={option.correct}
                            onChange={() =>
                              setForm({
                                ...form,
                                options: form.options.map((item, i) => ({ ...item, correct: i === index })),
                              })
                            }
                          />
                        ) : (
                          <Checkbox
                            checked={option.correct}
                            onChange={(e) =>
                              setForm({
                                ...form,
                                options: form.options.map((item, i) =>
                                  i === index ? { ...item, correct: e.target.checked } : item
                                ),
                              })
                            }
                          />
                        )
                      }
                    />
                    {form.questionType !== "TRUE_FALSE" && (
                      <Button disabled={form.options.length <= 2}
                        onClick={() => setForm({ ...form, options: form.options.filter((_, i) => i !== index) })}>
                        Remove
                      </Button>
                    )}
                  </Stack>
                ))}
                <Stack direction="row" sx={{ flexWrap: "wrap", gap: 1 }}>
                  {form.questionType !== "TRUE_FALSE" && (
                    <Button variant="outlined" disabled={form.options.length >= 20}
                      onClick={() => setForm({ ...form, options: [...form.options, { text: "", correct: false }] })}>
                      Add option
                    </Button>
                  )}
                  <Button disabled={busy} variant="contained" onClick={() => void save()}>
                    Save {form.questionType.replaceAll("_", " ")} draft
                  </Button>
                  {revisionOf && (
                    <Button onClick={() => { setRevisionOf(null); setForm(emptyForm()); }}>Cancel revision</Button>
                  )}
                </Stack>
              </>
            ) : (
              <Stack spacing={2}>
                <TextField type="number" label="Maximum marks" value={form.maximumMarks}
                  slotProps={{ htmlInput: { min: 0.5, step: 0.5 } }}
                  onChange={(e) => setForm({ ...form, maximumMarks: e.target.value })}
                  sx={{ maxWidth: 220 }} />
                <TextField
                  type={form.questionType === "NUMERICAL" ? "number" : "text"}
                  label={
                    form.questionType === "NUMERICAL"
                      ? "Expected numeric answer"
                      : form.questionType === "FILE_UPLOAD"
                        ? "Allowed file types & size instructions (e.g. PDF, max 10 MB)"
                        : "Expected answer / reference solution"
                  }
                  multiline={form.questionType !== "NUMERICAL"}
                  minRows={form.questionType !== "NUMERICAL" ? 2 : undefined}
                  value={form.expectedAnswer}
                  onChange={(e) => setForm({ ...form, expectedAnswer: e.target.value })}
                />
                <TextField label="Evaluation / marking guidelines" multiline minRows={2}
                  value={form.evaluationGuidelines}
                  onChange={(e) => setForm({ ...form, evaluationGuidelines: e.target.value })} />
                <Stack direction="row" sx={{ flexWrap: "wrap", gap: 1 }}>
                  <Button disabled={busy} variant="contained" onClick={() => void save()}>
                    Save {form.questionType.replaceAll("_", " ")} draft
                  </Button>
                  {revisionOf && (
                    <Button onClick={() => { setRevisionOf(null); setForm(emptyForm()); }}>Cancel revision</Button>
                  )}
                </Stack>
              </Stack>
            )}
          </Stack>
        </Box>
      </Stack>
      <ApprovalActionDialog
        open={publishDialogOpen && Boolean(selected)}
        config={selected ? {
          title: `Publish question version v${selected.versionNumber}`,
          description: "Published versions are immutable and become available for Question Papers.",
          confirmLabel: "Publish version",
          confirmColor: "success",
          commentLabel: "Approval / publish comments (optional)",
          requireComment: false,
        } : null}
        busy={busy}
        onClose={() => setPublishDialogOpen(false)}
        onConfirm={(comment) => void publish(comment)}
      />
    </Container>
  );
}