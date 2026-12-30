import { useEffect, useState } from "react";
import {
  Alert, Box, Button, Chip, CircularProgress, Divider, Pagination, Paper, Stack, Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";

type Attempt = {
  attemptId: string;
  candidateId: string;
  paperSnapshotId: string;
  attemptNumber: number;
  gradingStatus: "NOT_STARTED" | "PENDING" | "COMPLETE";
  score: number | null;
  maximumScore: number;
  outcome: "PASS" | "FAIL" | null;
  submittedAt: string;
};
type Question = {
  sectionId: string;
  sectionName: string;
  questionVersionId: string;
  sequence: number;
  marks: number;
  content: unknown;
  options: unknown;
  answer: string | null;
};
type Review = { attempt: Attempt; questions: Question[] };
type AttemptPage = { content: Attempt[]; totalPages?: number; page?: { totalPages: number } };
type Props = {
  exam: { id: string; name: string; status: string; resultsPublishedAt: string | null };
  onClose: () => void;
  onPublished: () => void;
};

function display(value: unknown): string {
  if (typeof value === "string" || typeof value === "number") return String(value);
  if (value && typeof value === "object" && !Array.isArray(value)) {
    const fields = value as Record<string, unknown>;
    const field = fields.text ?? fields.label ?? fields.content ?? fields.value ?? fields.prompt;
    if (field !== undefined) return display(field);
  }
  return value == null ? "" : JSON.stringify(value);
}

function answerText(question: Question): string {
  if (!question.answer) return "Not answered";
  let selected = [question.answer];
  try {
    const parsed: unknown = JSON.parse(question.answer);
    if (Array.isArray(parsed) && parsed.every((value) => typeof value === "string")) selected = parsed;
  } catch {
    // Single-choice and text answers need not be JSON.
  }
  if (!Array.isArray(question.options)) return question.answer;
  const labels = selected.map((value) => {
    const option = (question.options as unknown[]).find((item) => {
      if (item && typeof item === "object") {
        const fields = item as Record<string, unknown>;
        return String(fields.value ?? fields.id ?? fields.optionId ?? fields.code ?? "") === value;
      }
      return String(item) === value;
    });
    return option === undefined ? value : display(option);
  });
  return labels.length ? labels.join(", ") : "Not answered";
}

export default function ExamResultsDialog({ exam, onClose, onPublished }: Props) {
  const [page, setPage] = useState(0);
  const [pages, setPages] = useState(0);
  const [attempts, setAttempts] = useState<Attempt[]>([]);
  const [review, setReview] = useState<Review | null>(null);
  const [loading, setLoading] = useState(true);
  const [publishing, setPublishing] = useState(false);
  const [confirmPublish, setConfirmPublish] = useState(false);
  const [published, setPublished] = useState(Boolean(exam.resultsPublishedAt));
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    api.get<AttemptPage>(`/v1/exams/${exam.id}/submitted-attempts`, { params: { page, size: 20 } })
      .then(({ data }) => {
        if (!active) return;
        setAttempts(data.content);
        setPages(data.page?.totalPages ?? data.totalPages ?? 0);
      })
      .catch((reason: unknown) => {
        if (active) setError((reason as Partial<ApiError>).message || "Submitted attempts could not be loaded.");
      })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [exam.id, page]);

  async function openReview(attemptId: string) {
    setLoading(true);
    setError("");
    setReview(null);
    try {
      const { data } = await api.get<Review>(`/v1/exams/${exam.id}/submitted-attempts/${attemptId}`);
      setReview(data);
    } catch (reason) {
      setError((reason as Partial<ApiError>).message || "This submission could not be loaded.");
    } finally {
      setLoading(false);
    }
  }

  async function publishResults() {
    setPublishing(true);
    setConfirmPublish(false);
    setError("");
    try {
      await api.post(`/v1/exams/${exam.id}/results/publish`);
      setPublished(true);
      onPublished();
    } catch (reason) {
      setError((reason as Partial<ApiError>).message || "Results could not be published.");
    } finally {
      setPublishing(false);
    }
  }

  return (
    <Paper variant="outlined" sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, my: 2, borderRadius: 3 }}>
      <Typography variant="h6" sx={{ fontWeight: 700, mb: 2 }}>Submitted tests and results — {exam.name}</Typography>
      <Stack spacing={2}>
          <Alert severity={published ? "success" : "info"}>
            {published ? "Results have been published." : exam.status !== "CLOSED"
              ? "Close the examination before publishing results. Closing stops candidates starting new attempts."
              : "Results can be published after all active attempts are finished and submitted attempts are graded."}
            {" "}Candidate visibility follows the exam's result visibility setting.
          </Alert>
          {error && <Alert severity="error">{error}</Alert>}
          {loading && <Box role="status"><CircularProgress size={24} /> Loading submissions…</Box>}
          {!loading && attempts.length === 0 && <Typography>No submitted attempts.</Typography>}
          {attempts.map((attempt) => (
            <Box key={attempt.attemptId} sx={{ p: 2, border: 1, borderColor: "divider", borderRadius: 2 }}>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1} sx={{ alignItems: { sm: "center" } }}>
                <Box sx={{ flexGrow: 1, minWidth: 0 }}>
                  <Typography sx={{ overflowWrap: "anywhere" }}>Candidate: {attempt.candidateId}</Typography>
                  <Typography variant="body2" color="text.secondary">
                    Attempt {attempt.attemptNumber} · Submitted {new Date(attempt.submittedAt).toLocaleString()}
                    {" · "}{attempt.score === null ? "Grading pending" : `${attempt.score} / ${attempt.maximumScore}`}
                  </Typography>
                </Box>
                {attempt.outcome && <Chip label={attempt.outcome} color={attempt.outcome === "PASS" ? "success" : "error"} />}
                <Button onClick={() => void openReview(attempt.attemptId)} disabled={loading}>Review answers</Button>
              </Stack>
            </Box>
          ))}
          {pages > 1 && <Pagination count={pages} page={page + 1} disabled={loading} onChange={(_, value) => {
            setReview(null);
            setLoading(true);
            setError("");
            setPage(value - 1);
          }} />}
          {review && (
            <Box>
              <Divider sx={{ mb: 2 }} />
              <Typography variant="h6">Submission review</Typography>
              <Typography variant="body2" color="text.secondary" sx={{ overflowWrap: "anywhere" }}>
                Candidate {review.attempt.candidateId} · Paper version {review.attempt.paperSnapshotId}
              </Typography>
              <Stack spacing={1.5} sx={{ mt: 2 }}>
                {review.questions.map((question) => (
                  <Box key={question.questionVersionId} sx={{ p: 2, bgcolor: "action.hover", borderRadius: 2 }}>
                    <Typography variant="subtitle2">
                      {question.sectionName} · Question {question.sequence} · {question.marks} marks
                    </Typography>
                    <Typography sx={{ whiteSpace: "pre-wrap", overflowWrap: "anywhere" }}>
                      {display(question.content)}
                    </Typography>
                    <Typography variant="body2" sx={{ mt: 1, whiteSpace: "pre-wrap", overflowWrap: "anywhere" }}>
                      <strong>Submitted answer:</strong> {answerText(question)}
                    </Typography>
                  </Box>
                ))}
              </Stack>
            </Box>
          )}
      </Stack>
      {confirmPublish && (
        <Alert severity="warning" sx={{ mt: 2 }} action={
          <Stack direction="row" spacing={1}>
            <Button size="small" onClick={() => setConfirmPublish(false)}>Cancel</Button>
            <Button size="small" color="warning" variant="contained" onClick={() => void publishResults()}>Confirm Publish</Button>
          </Stack>
        }>
          Publish results for &ldquo;{exam.name}&rdquo;? This cannot be undone.
        </Alert>
      )}
      <Box sx={{ display: "flex", justifyContent: "flex-end", gap: 1.5, mt: 2 }}>
        <Button onClick={onClose}>Close</Button>
        <Button variant="contained" onClick={() => setConfirmPublish(true)}
          disabled={exam.status !== "CLOSED" || published || publishing || confirmPublish}>
          {publishing ? "Publishing…" : published ? "Results published" : "Publish results"}
        </Button>
      </Box>
    </Paper>
  );
}
