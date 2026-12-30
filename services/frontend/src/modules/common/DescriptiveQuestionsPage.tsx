import { useCallback, useEffect, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Chip,
  Container,
  MenuItem,
  Paper,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useTenantStore } from "../../shared/tenantStore";
import PageGuideCard from "./PageGuideCard";

type Subject = { id: string; subjectCode: string; subjectName: string; status: string };
type Mapping = { id: string; subjectName: string; effectiveSubjectCode: string; semesterName: string; status: string };
type CreatedQuestion = {
  questionId: string;
  versionId: string;
  questionCode: string | null;
  questionType: string;
  difficulty: string;
  questionText: string;
  maximumMarks: number | null;
  status: string;
};
type PageRes<T> = { content: T[] };

const QUESTION_TYPES = [
  "DESCRIPTIVE",
  "SHORT_ANSWER",
  "LONG_ANSWER",
  "NUMERICAL",
  "FILE_UPLOAD",
  "TRUE_FALSE",
  "MCQ",
  "MULTIPLE_SELECT",
];

const sectionSx = {
  py: { xs: 2.5, sm: 3.5 },
  px: { xs: 2.5, sm: 4 },
  bgcolor: "background.paper",
  border: 1,
  borderColor: "divider",
  borderRadius: 3,
  boxShadow: "0 4px 18px rgba(30,41,59,.045)",
};

export default function DescriptiveQuestionsPage() {
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const [subjects, setSubjects] = useState<Subject[]>([]);
  const [mappings, setMappings] = useState<Mapping[]>([]);
  const [created, setCreated] = useState<CreatedQuestion[]>([]);

  const [subjectId, setSubjectId] = useState("");
  const [mappingId, setMappingId] = useState("");
  const [questionCode, setQuestionCode] = useState("");
  const [questionType, setQuestionType] = useState("DESCRIPTIVE");
  const [difficulty, setDifficulty] = useState("MEDIUM");
  const [maximumMarks, setMaximumMarks] = useState("10");
  const [questionText, setQuestionText] = useState("");
  const [expectedAnswer, setExpectedAnswer] = useState("");
  const [evaluationGuidelines, setEvaluationGuidelines] = useState("");

  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const loadMasters = useCallback(async () => {
    setError("");
    try {
      const [subRes, mapRes] = await Promise.all([
        api.get<PageRes<Subject>>("/v1/academic/subjects", {
          params: { page: 0, size: 100, universityId: activeUniversityId || undefined },
        }),
        api.get<PageRes<Mapping>>("/v1/academic/programme-subject-mappings", { params: { page: 0, size: 100 } }),
      ]);
      setSubjects(subRes.data.content.filter((s) => s.status === "ACTIVE"));
      setMappings(mapRes.data.content.filter((m) => m.status === "ACTIVE"));
    } catch (reason) {
      setError((reason as ApiError).message || "Academic subjects could not be loaded.");
    }
  }, [activeUniversityId]);

  useEffect(() => {
    void loadMasters();
  }, [loadMasters]);

  const submit = async () => {
    if (!subjectId || !questionText.trim()) {
      setError("Select a subject and enter question text.");
      return;
    }
    setBusy(true); setError(""); setSuccess("");
    try {
      const { data } = await api.post<CreatedQuestion>("/v1/academic/question-versions/descriptive", {
        subjectId,
        programmeSubjectMappingId: mappingId || null,
        questionCode: questionCode.trim() || null,
        questionType,
        difficulty,
        questionText: questionText.trim(),
        maximumMarks: maximumMarks.trim() ? Number(maximumMarks) : null,
        expectedAnswer: expectedAnswer.trim() || null,
        evaluationGuidelines: evaluationGuidelines.trim() || null,
      });
      setCreated((prev) => [data, ...prev]);
      setQuestionCode("");
      setQuestionText("");
      setExpectedAnswer("");
      setEvaluationGuidelines("");
      setSuccess("Draft question created.");
    } catch (reason) {
      setError((reason as ApiError).message || "Question could not be created.");
    } finally { setBusy(false); }
  };

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Stack spacing={3}>
        <Box sx={{
          py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 4, border: "none",
          background: "linear-gradient(135deg, #18181B 0%, #450A0A 55%, #991B1B 100%)", color: "#FFFFFF", boxShadow: "0 10px 28px rgba(24,24,27,.16)",
        }}>
          <Typography variant="overline" sx={{ color: "#FDE68A", fontWeight: 700, letterSpacing: ".08em" }}>
            Academic Master Data · Phase 7
          </Typography>
          <Typography variant="h4" component="h1" sx={{ fontWeight: 800, color: "#FFFFFF" }}>Descriptive & Multi-Format Questions</Typography>
          <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
            Author subjective, descriptive, numerical, and file-upload questions linked to approved Programme-Subject Mappings with evaluation rubrics.
          </Typography>
        </Box>

        <PageGuideCard
          title="How Descriptive & Multi-Format Questions Work"
          purpose="Author subjective, descriptive, numerical, and file-upload questions linked to approved subjects and programme-subject mappings with evaluation rubrics."
          rules="Draft questions remain editable until published. Once published, content and maximum marks are locked for examinations."
          approvers="Exam Controller or University Admin. Question authors cannot approve or publish their own drafts."
        />
        {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
        {success && <Alert severity="success" onClose={() => setSuccess("")}>{success}</Alert>}

        <Paper sx={sectionSx}>
          <Stack spacing={2}>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
              <TextField select fullWidth label="Subject" value={subjectId}
                onChange={(e) => setSubjectId(e.target.value)}>
                {subjects.map((s) => (
                  <MenuItem key={s.id} value={s.id}>{s.subjectName} ({s.subjectCode})</MenuItem>
                ))}
              </TextField>
              <TextField select fullWidth label="Programme-Subject Mapping (optional)" value={mappingId}
                onChange={(e) => setMappingId(e.target.value)}>
                <MenuItem value="">None</MenuItem>
                {mappings.map((m) => (
                  <MenuItem key={m.id} value={m.id}>{m.semesterName} · {m.subjectName} ({m.effectiveSubjectCode})</MenuItem>
                ))}
              </TextField>
            </Stack>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
              <TextField label="Question code" value={questionCode} onChange={(e) => setQuestionCode(e.target.value)} />
              <TextField select fullWidth label="Question type" value={questionType}
                onChange={(e) => setQuestionType(e.target.value)}>
                {QUESTION_TYPES.map((t) => <MenuItem key={t} value={t}>{t}</MenuItem>)}
              </TextField>
              <TextField select label="Difficulty" value={difficulty} sx={{ minWidth: 140 }}
                onChange={(e) => setDifficulty(e.target.value)}>
                <MenuItem value="EASY">EASY</MenuItem>
                <MenuItem value="MEDIUM">MEDIUM</MenuItem>
                <MenuItem value="HARD">HARD</MenuItem>
              </TextField>
              <TextField type="number" label="Max marks" value={maximumMarks} sx={{ width: 130 }}
                onChange={(e) => setMaximumMarks(e.target.value)} />
            </Stack>
            <TextField fullWidth multiline minRows={3} label="Question text" value={questionText}
              onChange={(e) => setQuestionText(e.target.value)} />
            <TextField fullWidth multiline minRows={2} label="Expected answer / model solution (optional)" value={expectedAnswer}
              onChange={(e) => setExpectedAnswer(e.target.value)} />
            <TextField fullWidth multiline minRows={2} label="Evaluation guidelines / rubric (optional)" value={evaluationGuidelines}
              onChange={(e) => setEvaluationGuidelines(e.target.value)} />
            <Box>
              <Button variant="contained" disabled={busy} onClick={() => void submit()}>
                Create draft question
              </Button>
            </Box>
          </Stack>
        </Paper>

        {created.length > 0 && (
          <Paper sx={sectionSx}>
            <Typography variant="h6" sx={{ mb: 1.5 }}>Created in this session</Typography>
            <Stack spacing={1.25}>
              {created.map((q) => (
                <Box key={q.versionId} sx={{ p: 1.5, border: 1, borderColor: "divider", borderRadius: 2 }}>
                  <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap", mb: 0.5 }}>
                    <Chip size="small" label={q.questionType} variant="outlined" />
                    <Chip size="small" label={q.difficulty} />
                    {q.maximumMarks != null && <Chip size="small" label={`${q.maximumMarks} marks`} />}
                    <Chip size="small" color="warning" label={q.status} />
                  </Stack>
                  <Typography variant="body2">{q.questionText}</Typography>
                  <Typography variant="caption" color="text.secondary">Version ID: {q.versionId}</Typography>
                </Box>
              ))}
            </Stack>
          </Paper>
        )}
      </Stack>
    </Container>
  );
}