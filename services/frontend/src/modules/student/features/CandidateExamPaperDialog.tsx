import { useEffect, useRef, useState, type ReactNode } from "react";
import {
  Alert,
  Box,
  Button,
  CircularProgress,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Divider,
  Stack,
  Radio,
  RadioGroup,
  FormControlLabel,
  TextField,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../../shared/api";

type CandidateQuestion = {
  questionVersionId: string;
  sequence: number;
  questionType: string | null;
  content: unknown;
  options: unknown;
  marks: number;
  negativeMarks: number;
};

type CandidatePaper = {
  examId: string;
  snapshotId: string;
  version: number;
  sections: {
    sectionId: string;
    name: string;
    description: string | null;
    sequence: number;
    durationMinutes: number | null;
    negativeMarking: boolean;
    questions: CandidateQuestion[];
  }[];
};

type CandidateAttempt = {
  attemptId: string;
  status: "IN_PROGRESS" | "SUBMITTED" | "EXPIRED";
  gradingStatus: "NOT_STARTED" | "PENDING" | "COMPLETE";
  answers: Record<string, unknown>;
  score: number | null;
  maximumScore: number;
  deadlineAt: string;
};

type Props = { examId: string; examName: string; open: boolean; onClose: () => void };

function messageFrom(reason: unknown): string {
  const error = reason as Partial<ApiError>;
  return error.message || "The question paper could not be loaded.";
}

function renderValue(value: unknown, keyPrefix: string): ReactNode {
  if (typeof value === "string" || typeof value === "number") {
    return <Typography component="span" sx={{ whiteSpace: "pre-wrap", overflowWrap: "anywhere" }}>{value}</Typography>;
  }
  if (Array.isArray(value)) {
    return (
      <Stack spacing={0.75}>
        {value.map((item, index) => (
          <Box key={`${keyPrefix}-${index}`}>{renderValue(item, `${keyPrefix}-${index}`)}</Box>
        ))}
      </Stack>
    );
  }
  if (value && typeof value === "object") {
    const entries = Object.entries(value as Record<string, unknown>);
    const displayValue = entries.find(([key]) =>
      ["text", "label", "content", "value", "questiontext", "prompt", "optiontext"]
        .includes(key.toLowerCase()));
    if (displayValue) return renderValue(displayValue[1], `${keyPrefix}-${displayValue[0]}`);
    const visibleEntries = entries.filter(([key]) =>
      !["id", "uuid", "key", "type", "sequence", "order"].includes(key.toLowerCase()));
    return (
      <Stack spacing={0.5}>
        {visibleEntries.map(([key, item]) => (
          <Box key={`${keyPrefix}-${key}`}>{renderValue(item, `${keyPrefix}-${key}`)}</Box>
        ))}
      </Stack>
    );
  }
  return null;
}

export default function CandidateExamPaperDialog({ examId, examName, open, onClose }: Props) {
  const [paper, setPaper] = useState<CandidatePaper | null>(null);
  const [attempt, setAttempt] = useState<CandidateAttempt | null>(null);
  const [answers, setAnswers] = useState<Record<string, string>>({});
  const [submitting, setSubmitting] = useState(false);
  const pendingAnswerSaves = useRef(new Map<string, Promise<void>>());
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    if (!open) return;
    let active = true;
    setLoading(true);
    setError("");
    setPaper(null);
    setAttempt(null);
    setAnswers({});
    api.post<CandidateAttempt>(`/v1/candidate/exams/${examId}/attempts`)
      .then(({ data }) => {
        if (!active) return;
        setAttempt(data);
        const savedAnswers = Object.fromEntries(
          Object.entries(data.answers ?? {}).map(([questionId, answer]) => [
            questionId,
            typeof answer === "string" ? answer : JSON.stringify(answer),
          ]),
        );
        setAnswers(savedAnswers);
        return api.get<CandidatePaper>(`/v1/candidate/exams/${examId}/paper`);
      })
      .then((response) => {
        if (active && response) setPaper(response.data);
      })
      .catch((reason: unknown) => {
        if (active) setError(messageFrom(reason));
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [examId, open]);

  async function saveAnswer(questionVersionId: string, value: string) {
    if (!attempt || attempt.status !== "IN_PROGRESS") return;
    setAnswers((current) => ({ ...current, [questionVersionId]: value }));
    const previous = pendingAnswerSaves.current.get(questionVersionId) ?? Promise.resolve();
    const request = previous.catch(() => undefined).then(async () => {
      const { data } = await api.put<CandidateAttempt>(
        `/v1/candidate/exams/attempts/${attempt.attemptId}/answers/${questionVersionId}`,
        { answer: value },
      );
      setAttempt(data);
    });
    pendingAnswerSaves.current.set(questionVersionId, request);
    try {
      await request;
    } catch (reason) {
      setError(messageFrom(reason));
    } finally {
      if (pendingAnswerSaves.current.get(questionVersionId) === request) {
        pendingAnswerSaves.current.delete(questionVersionId);
      }
    }
  }

  async function submitAttempt() {
    if (!attempt || submitting) return;
    setSubmitting(true);
    setError("");
    try {
      await Promise.all(pendingAnswerSaves.current.values());
      for (const [questionVersionId, answer] of Object.entries(answers)) {
        await api.put(
          `/v1/candidate/exams/attempts/${attempt.attemptId}/answers/${questionVersionId}`,
          { answer },
        );
      }
      const { data } = await api.post<CandidateAttempt>(
        `/v1/candidate/exams/attempts/${attempt.attemptId}/submit`,
      );
      setAttempt(data);
    } catch (reason) {
      setError(messageFrom(reason));
    } finally {
      setSubmitting(false);
    }
  }

  function optionValue(option: unknown): string {
    if (typeof option === "string" || typeof option === "number") return String(option);
    if (option && typeof option === "object") {
      const fields = option as Record<string, unknown>;
      const value = fields.value ?? fields.id ?? fields.optionId ?? fields.code;
      if (typeof value === "string" || typeof value === "number") return String(value);
    }
    return JSON.stringify(option) ?? String(option);
  }

  return (
    <Dialog open={open} onClose={onClose} fullWidth maxWidth="md">
      <DialogTitle>{examName} — Question paper</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ mt: 1 }}>
          {loading && (
            <Box role="status" sx={{ py: 4, display: "flex", justifyContent: "center" }}>
              <CircularProgress />
            </Box>
          )}
          {error && <Alert severity="error">{error}</Alert>}
          {paper && (
            <>
              <Alert severity="info">
                Paper version {paper.version}. Answers are saved to your active attempt. Correct answers are not included.
              </Alert>
              {attempt && (
                <Alert severity={attempt.status === "IN_PROGRESS" ? "info" : "success"}>
                  {attempt.status === "IN_PROGRESS"
                    ? `Attempt ${attempt.attemptId.slice(0, 8)} · deadline ${new Date(attempt.deadlineAt).toLocaleString()}`
                    : `Attempt ${attempt.status.toLowerCase().replace("_", " ")}${attempt.score === null ? "" : ` · score ${attempt.score}/${attempt.maximumScore}`}`}
                </Alert>
              )}
              {paper.sections.map((section) => (
                <Box key={section.sectionId}>
                  <Typography variant="h6">
                    {section.sequence}. {section.name}
                    {section.durationMinutes ? ` · ${section.durationMinutes} min` : ""}
                  </Typography>
                  {section.description && (
                    <Typography color="text.secondary">{section.description}</Typography>
                  )}
                  <Stack spacing={1.5} sx={{ mt: 1.5 }}>
                    {section.questions.map((question) => (
                      <Box key={question.questionVersionId}
                        sx={{ border: 1, borderColor: "divider", borderRadius: 2, p: 2 }}>
                        <Stack spacing={1}>
                          <Typography variant="subtitle1">
                            Question {question.sequence}
                            {question.questionType ? ` · ${question.questionType.replaceAll("_", " ")}` : ""}
                            {" · "}{question.marks} marks
                            {section.negativeMarking && question.negativeMarks > 0
                              ? ` · −${question.negativeMarks} for an incorrect answer` : ""}
                          </Typography>
                          <Box>{renderValue(question.content, question.questionVersionId)}</Box>
                          {Array.isArray(question.options) && (
                            <>
                              <Divider />
                              <RadioGroup
                                aria-label={`Options for question ${question.sequence}`}
                                value={answers[question.questionVersionId] ?? ""}
                                onChange={(event) => void saveAnswer(question.questionVersionId, event.target.value)}
                              >
                                {question.options.map((option, index) => (
                                  <FormControlLabel
                                    key={`${question.questionVersionId}-option-${index}`}
                                    value={optionValue(option)}
                                    disabled={attempt?.status !== "IN_PROGRESS" || submitting}
                                    control={<Radio />}
                                    label={
                                      <Box sx={{ display: "flex", gap: 1 }}>
                                        <Typography color="text.secondary">{String.fromCharCode(65 + index)}.</Typography>
                                        <Box>{renderValue(option, `${question.questionVersionId}-option-${index}`)}</Box>
                                      </Box>
                                    }
                                  />
                                ))}
                              </RadioGroup>
                            </>
                          )}
                          {!Array.isArray(question.options) && (
                            <TextField
                              label="Your answer"
                              multiline
                              minRows={2}
                              fullWidth
                              value={answers[question.questionVersionId] ?? ""}
                              disabled={attempt?.status !== "IN_PROGRESS" || submitting}
                              onChange={(event) =>
                                setAnswers((current) => ({
                                  ...current,
                                  [question.questionVersionId]: event.target.value,
                                }))
                              }
                              onBlur={(event) => void saveAnswer(question.questionVersionId, event.target.value)}
                            />
                          )}
                        </Stack>
                      </Box>
                    ))}
                    {section.questions.length === 0 && (
                      <Alert severity="warning">No questions are available in this section.</Alert>
                    )}
                  </Stack>
                  <Divider sx={{ mt: 2 }} />
                </Box>
              ))}
            </>
          )}
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Close</Button>
        {attempt?.status === "IN_PROGRESS" && (
          <Button
            variant="contained"
            onClick={() => void submitAttempt()}
            disabled={loading || submitting}
          >
            Submit examination
          </Button>
        )}
      </DialogActions>
    </Dialog>
  );
}
