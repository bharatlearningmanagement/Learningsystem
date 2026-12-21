import { useCallback, useEffect, useRef, useState } from "react";
import {
  Alert, Box, Button, Checkbox, Chip, CircularProgress, Container, FormControlLabel,
  MenuItem, Stack, TextField, Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useAuthStore } from "../../shared/authStore";

type Difficulty = "EASY" | "MEDIUM" | "HARD";
type QuestionType = "SINGLE_CHOICE" | "MULTIPLE_CHOICE";
type Status = "DRAFT" | "PUBLISHED";
type Question = {
  questionVersionId: string; questionId: string; subjectId: string; subjectName: string | null; difficulty: Difficulty;
  questionType: QuestionType; text: string; status: Status;
};
type Option = { text: string; correct: boolean };
type Version = Omit<Question, "questionVersionId"> & {
  versionId: string; versionNumber: number; options: (Option & { id: string })[];
};
type Form = { subjectName: string; difficulty: Difficulty; questionType: QuestionType; text: string; options: Option[] };

const emptyForm = (): Form => ({
  subjectName: "", difficulty: "MEDIUM", questionType: "SINGLE_CHOICE", text: "",
  options: [{ text: "", correct: false }, { text: "", correct: false }],
});
const pageSize = 20;
const sectionSx = {
  p: { xs: 2, sm: 3 }, bgcolor: "background.paper", border: 1,
  borderColor: "divider", borderRadius: 3, boxShadow: "0 4px 18px rgba(30,41,59,.045)",
};

export default function QuestionBankPage() {
  const role = useAuthStore((state) => state.role);
  const admin = role === "ADMIN" || role === "SUPER_ADMIN";
  const [status, setStatus] = useState<Status>("PUBLISHED");
  const [page, setPage] = useState(0);
  const [items, setItems] = useState<Question[]>([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  const [form, setForm] = useState<Form>(emptyForm);
  const [revisionOf, setRevisionOf] = useState<Version | null>(null);
  const [selected, setSelected] = useState<Version | null>(null);
  const [subjectFilter, setSubjectFilter] = useState("");
  const [subject, setSubject] = useState("");
  const [difficulty, setDifficulty] = useState("");
  const [type, setType] = useState("");
  const loadSequence = useRef(0);

  const load = useCallback(async () => {
    const request = ++loadSequence.current;
    setLoading(true);
    setError("");
    try {
      const { data } = await api.get<Question[]>("/v1/question-bank/versions", {
        params: { status, page, size: pageSize, subjectName: subject || undefined,
          difficulty: difficulty || undefined, questionType: type || undefined },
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
  }, [status, page, subject, difficulty, type]);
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
    setForm({ subjectName: version.subjectName ?? "", difficulty: version.difficulty, questionType: version.questionType,
      text: version.text, options: version.options.map(({ text, correct }) => ({ text, correct })) });
    setSelected(null); setSuccess(""); setError("");
    document.getElementById("question-editor")?.scrollIntoView({ behavior: "smooth" });
  };
  const save = async () => {
    const correct = form.options.filter((option) => option.correct).length;
    if (!form.subjectName.trim()) { setError("Enter a subject name."); return; }
    if (!form.text.trim()) { setError("Enter the question."); return; }
    if (form.options.some((option) => !option.text.trim())) { setError("Enter text for every option."); return; }
    if (correct === 0 || (form.questionType === "SINGLE_CHOICE" && correct !== 1)) {
      setError(form.questionType === "SINGLE_CHOICE" ? "Select one correct option." : "Select at least one correct option.");
      return;
    }
    setBusy(true); setError(""); setSuccess("");
    try {
      const path = revisionOf ? `/v1/question-bank/questions/${revisionOf.questionId}/versions`
        : "/v1/question-bank/questions";
      const { data } = await api.post<Version>(path, { ...form, subjectName: form.subjectName.trim() });
      setSelected(data); setRevisionOf(null); setForm(emptyForm());
      setSuccess(`Draft version ${data.versionNumber} saved.`);
      if (status === "DRAFT" && page === 0) await load();
      else { setPage(0); setStatus("DRAFT"); }
    } catch (reason) {
      setError((reason as ApiError).message || "Question could not be saved.");
    } finally { setBusy(false); }
  };
  const publish = async () => {
    if (!selected || !window.confirm(`Publish version ${selected.versionNumber}? Published versions cannot be changed.`)) return;
    setBusy(true); setError(""); setSuccess("");
    try {
      const { data } = await api.post<Version>(`/v1/question-bank/versions/${selected.versionId}/publish`);
      setSelected(data); setSuccess("Question version published.");
      await load();
    } catch (reason) {
      setError((reason as ApiError).message || "Question could not be published.");
    } finally { setBusy(false); }
  };

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Stack spacing={3}>
        <Box sx={{ p: { xs: 2.5, sm: 3.5 }, borderRadius: 4, border: "1px solid #D9E6F1",
          background: "linear-gradient(112deg, #E6F0F9, #F2F7FC 58%, #E6F4F1)" }}>
          <Typography variant="overline" sx={{ color: "secondary.dark", fontWeight: 700, letterSpacing: ".08em" }}>Content workspace</Typography>
          <Typography variant="h4" component="h1">Question Bank</Typography>
          <Typography color="text.secondary" sx={{ mt: 0.75 }}>Create choice questions and manage their versions.</Typography>
        </Box>
        <Alert severity="info">When no external Question Bank is configured, published local choice questions support candidate delivery and exact-match grading. The separate department paper approval workflow is not yet available.</Alert>
        {error && <Alert severity="error">{error}</Alert>}
        {success && <Alert severity="success">{success}</Alert>}
        <Box component="section" aria-labelledby="questions-heading" sx={sectionSx}>
          <Typography id="questions-heading" variant="h6">Question versions</Typography>
          <Stack direction={{ xs: "column", md: "row" }} spacing={1} sx={{ my: 2 }}>
            <TextField select label="Status" value={status} onChange={(e) => { setStatus(e.target.value as Status); setPage(0); }} sx={{ minWidth: 140 }}>
              <MenuItem value="PUBLISHED">Published</MenuItem><MenuItem value="DRAFT">Draft</MenuItem>
            </TextField>
            <TextField label="Subject name" value={subjectFilter} onChange={(e) => setSubjectFilter(e.target.value)} />
            <Button onClick={() => {
              const value = subjectFilter.trim();
              setPage(0); setSubject(value); setError("");
            }}>Apply subject</Button>
            <TextField select label="Difficulty" value={difficulty} onChange={(e) => { setPage(0); setDifficulty(e.target.value); }} sx={{ minWidth: 140 }}>
              <MenuItem value="">All</MenuItem>{["EASY", "MEDIUM", "HARD"].map((item) => <MenuItem key={item} value={item}>{item}</MenuItem>)}
            </TextField>
            <TextField select label="Type" value={type} onChange={(e) => { setPage(0); setType(e.target.value); }} sx={{ minWidth: 160 }}>
              <MenuItem value="">All</MenuItem><MenuItem value="SINGLE_CHOICE">Single choice</MenuItem><MenuItem value="MULTIPLE_CHOICE">Multiple choice</MenuItem>
            </TextField>
          </Stack>
          {loading ? <CircularProgress aria-label="Loading questions" /> : items.length === 0
            ? <Typography>No question versions match these filters.</Typography>
            : <Stack spacing={1}>{items.map((item) => (
              <Box key={item.questionVersionId} sx={{ border: 1, borderColor: "divider", borderRadius: 2, p: 2, bgcolor: "#F8FAFC", overflowWrap: "anywhere" }}>
                <Stack direction={{ xs: "column", sm: "row" }} spacing={1} sx={{ alignItems: { sm: "center" } }}>
                  <Box sx={{ flexGrow: 1 }}><Typography>{item.text}</Typography>
                    <Typography variant="body2" color="text.secondary">{item.difficulty} · {item.questionType.replaceAll("_", " ")} · Subject {item.subjectName ?? `not named (${item.subjectId})`}</Typography></Box>
                  <Chip label={item.status} size="small" /><Button disabled={busy} onClick={() => void openVersion(item.questionVersionId)}>View</Button>
                </Stack>
              </Box>))}</Stack>}
          <Stack direction="row" spacing={1} sx={{ mt: 2 }}>
            <Button disabled={loading || page === 0} onClick={() => setPage(page - 1)}>Previous</Button>
            <Typography sx={{ alignSelf: "center" }}>Page {page + 1}</Typography>
            <Button disabled={loading || items.length < pageSize} onClick={() => setPage(page + 1)}>Next</Button>
          </Stack>
        </Box>
        {selected && <Box component="section" aria-label="Selected question version" sx={{ ...sectionSx, overflowWrap: "anywhere" }}>
          <Typography variant="h6">Version {selected.versionNumber} · {selected.status}</Typography>
          <Typography>{selected.text}</Typography>
          <Typography variant="body2">Question ID: {selected.questionId} · Version ID: {selected.versionId}</Typography>
          {selected.options.map((option) => <Typography key={option.id}> {option.correct ? "✓ " : "○ "}{option.text}</Typography>)}
          <Stack direction="row" sx={{ mt: 1, flexWrap: "wrap", gap: 1 }}>
            <Button disabled={busy} onClick={() => revise(selected)}>Create new version</Button>
            {admin && selected.status === "DRAFT" && <Button disabled={busy} variant="contained" onClick={() => void publish()}>Publish</Button>}
            <Button onClick={() => setSelected(null)}>Close</Button>
          </Stack>
        </Box>}
        <Box id="question-editor" component="section" aria-labelledby="editor-heading" sx={{ ...sectionSx, scrollMarginTop: 16, overflowWrap: "anywhere" }}>
          <Stack spacing={2}>
            <Typography id="editor-heading" variant="h6">{revisionOf ? `New version of ${revisionOf.questionId}` : "Create question"}</Typography>
            <TextField label="Subject name" required value={form.subjectName} onChange={(e) => setForm({ ...form, subjectName: e.target.value })} slotProps={{ htmlInput: { maxLength: 150 } }} helperText={revisionOf && !revisionOf.subjectName ? "This older question has no subject name; enter one for the new version." : "Use the same subject name to group related questions."} />
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField select fullWidth label="Difficulty" value={form.difficulty} onChange={(e) => setForm({ ...form, difficulty: e.target.value as Difficulty })}>
                {["EASY", "MEDIUM", "HARD"].map((item) => <MenuItem key={item} value={item}>{item}</MenuItem>)}</TextField>
              <TextField select fullWidth label="Question type" value={form.questionType} onChange={(e) => setForm({ ...form, questionType: e.target.value as QuestionType, options: form.options.map((option) => ({ ...option, correct: false })) })}>
                <MenuItem value="SINGLE_CHOICE">Single choice</MenuItem><MenuItem value="MULTIPLE_CHOICE">Multiple choice</MenuItem></TextField>
            </Stack>
            <TextField label="Question" required multiline minRows={2} value={form.text} onChange={(e) => setForm({ ...form, text: e.target.value })} slotProps={{ htmlInput: { maxLength: 20000 } }} />
            {form.options.map((option, index) => <Stack key={index} direction={{ xs: "column", sm: "row" }} spacing={1}>
              <TextField fullWidth required label={`Option ${index + 1}`} value={option.text} slotProps={{ htmlInput: { maxLength: 4000 } }}
                onChange={(e) => setForm({ ...form, options: form.options.map((item, i) => i === index ? { ...item, text: e.target.value } : item) })} />
              <FormControlLabel label="Correct" control={<Checkbox checked={option.correct} onChange={(e) =>
                setForm({ ...form, options: form.options.map((item, i) => i === index ? { ...item, correct: e.target.checked }
                  : form.questionType === "SINGLE_CHOICE" && e.target.checked ? { ...item, correct: false } : item) })} />} />
              <Button disabled={form.options.length <= 2} onClick={() => setForm({ ...form, options: form.options.filter((_, i) => i !== index) })}>Remove</Button>
            </Stack>)}
            <Stack direction="row" sx={{ flexWrap: "wrap", gap: 1 }}>
              <Button disabled={form.options.length >= 20} onClick={() => setForm({ ...form, options: [...form.options, { text: "", correct: false }] })}>Add option</Button>
              <Button disabled={busy} variant="contained" onClick={() => void save()}>Save draft</Button>
              {revisionOf && <Button onClick={() => { setRevisionOf(null); setForm(emptyForm()); }}>Cancel revision</Button>}
            </Stack>
          </Stack>
        </Box>
      </Stack>
    </Container>
  );
}
