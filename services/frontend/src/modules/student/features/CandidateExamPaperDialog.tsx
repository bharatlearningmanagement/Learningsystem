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
  Checkbox,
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
  outcome: "PASS" | "FAIL" | null;
  deadlineAt: string;
};

type Props = {
  examId: string;
  examName: string;
  webcamRequired: boolean;
  open: boolean;
  onClose: () => void;
};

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

function selectedOptions(value: string | undefined): string[] {
  if (!value) return [];
  try {
    const parsed: unknown = JSON.parse(value);
    return Array.isArray(parsed) && parsed.every((item) => typeof item === "string") ? parsed : [];
  } catch {
    return [];
  }
}

export default function CandidateExamPaperDialog({ examId, examName, webcamRequired, open, onClose }: Props) {
  const [paper, setPaper] = useState<CandidatePaper | null>(null);
  const [attempt, setAttempt] = useState<CandidateAttempt | null>(null);
  const [answers, setAnswers] = useState<Record<string, string>>({});
  const [submitting, setSubmitting] = useState(false);
  const pendingAnswerSaves = useRef(new Map<string, Promise<void>>());
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [cameraError, setCameraError] = useState("");
  const [cameraReady, setCameraReady] = useState(false);
  const [cameraLoading, setCameraLoading] = useState(false);
  const [started, setStarted] = useState(false);
  const camera = useRef<MediaStream | null>(null);
  const video = useRef<HTMLVideoElement | null>(null);
  const mounted = useRef(false);
  const attemptRef = useRef<CandidateAttempt | null>(null);

  function reportCameraLoss(attemptId: string) {
    void api.post(`/v1/candidate/exams/attempts/${attemptId}/proctor-events`, {
      eventType: "WEBCAM_UNAVAILABLE", occurredAt: new Date().toISOString(),
      metadata: { deviceState: "disconnected" },
    }).catch(() => {
      if (mounted.current) setCameraError("Camera disconnected and the proctor alert could not be sent. Re-enable it and contact your administrator.");
    });
  }

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
      camera.current?.getTracks().forEach((track) => track.stop());
      camera.current = null;
    };
  }, []);

  useEffect(() => {
    if (video.current) video.current.srcObject = camera.current;
  }, [cameraReady]);

  async function enableCamera() {
    if (!navigator.mediaDevices?.getUserMedia) {
      setCameraError("Camera access requires a supported browser and a secure connection (HTTPS or localhost).");
      return;
    }
    setCameraLoading(true);
    setCameraError("");
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: true, audio: false });
      if (!mounted.current) {
        stream.getTracks().forEach((track) => track.stop());
        return;
      }
      const track = stream.getVideoTracks()[0];
      if (!track || track.readyState !== "live") {
        stream.getTracks().forEach((item) => item.stop());
        throw new Error("The camera is not available. Check your device and try again.");
      }
      camera.current?.getTracks().forEach((item) => item.stop());
      camera.current = stream;
      track.addEventListener("ended", () => {
        if (!mounted.current || camera.current !== stream) return;
        camera.current = null;
        setCameraReady(false);
        setCameraError("Camera disconnected. Re-enable it to continue answering; your exam timer continues.");
        const activeAttempt = attemptRef.current;
        if (activeAttempt?.status === "IN_PROGRESS") {
          reportCameraLoss(activeAttempt.attemptId);
        }
      });
      setCameraReady(true);
    } catch (reason) {
      const failure = reason as { name?: string; message?: string };
      setCameraError(failure.name === "NotAllowedError"
        ? "Camera permission was denied. Allow camera access in your browser and try again."
        : failure.name === "NotFoundError"
          ? "No camera was found. Connect a camera and try again."
          : failure.message || "Camera could not be enabled. Check your browser permissions and device.");
    } finally {
      if (mounted.current) setCameraLoading(false);
    }
  }

  async function startExam() {
    if (loading) return;
    if (webcamRequired && (!camera.current || !cameraReady
      || camera.current.getVideoTracks()[0]?.readyState !== "live")) {
      setCameraError("Enable your camera before starting this examination.");
      return;
    }
    setLoading(true);
    setError("");
    try {
      const { data } = await api.post<CandidateAttempt>(`/v1/candidate/exams/${examId}/attempts`);
      if (!mounted.current) return;
      attemptRef.current = data;
      setAttempt(data);
      setStarted(true);
      if (webcamRequired && data.status === "IN_PROGRESS" && !camera.current) reportCameraLoss(data.attemptId);
      setAnswers(Object.fromEntries(
        Object.entries(data.answers ?? {}).map(([questionId, answer]) => [
          questionId, typeof answer === "string" ? answer : JSON.stringify(answer),
        ]),
      ));
      if (data.status === "IN_PROGRESS") {
        const response = await api.get<CandidatePaper>(`/v1/candidate/exams/${examId}/paper`);
        if (mounted.current) setPaper(response.data);
      } else {
        camera.current?.getTracks().forEach((track) => track.stop());
        camera.current = null;
        setCameraReady(false);
      }
    } catch (reason) {
      if (mounted.current) setError(messageFrom(reason));
    } finally {
      if (mounted.current) setLoading(false);
    }
  }

  async function retryPaper() {
    setLoading(true);
    setError("");
    try {
      const { data } = await api.get<CandidatePaper>(`/v1/candidate/exams/${examId}/paper`);
      if (mounted.current) setPaper(data);
    } catch (reason) {
      if (mounted.current) setError(messageFrom(reason));
    } finally {
      if (mounted.current) setLoading(false);
    }
  }

  async function saveAnswer(questionVersionId: string, value: string) {
    if (!attempt || attempt.status !== "IN_PROGRESS" || (webcamRequired && !cameraReady)) return;
    setAnswers((current) => ({ ...current, [questionVersionId]: value }));
    const previous = pendingAnswerSaves.current.get(questionVersionId) ?? Promise.resolve();
    const request = previous.catch(() => undefined).then(async () => {
      const { data } = await api.put<CandidateAttempt>(
        `/v1/candidate/exams/attempts/${attempt.attemptId}/answers/${questionVersionId}`,
        { answer: value },
      );
      setAttempt(data);
      attemptRef.current = data;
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
      attemptRef.current = data;
      camera.current?.getTracks().forEach((track) => track.stop());
      camera.current = null;
      setCameraReady(false);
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
          {!started && (
            <Alert severity="info">
              {webcamRequired
                ? "This examination requires your camera. Enable it and check the preview before starting or resuming."
                : "Start when you are ready. The examination timer begins when an attempt starts."}
            </Alert>
          )}
          {typeof webcamRequired !== "boolean" && (
            <Alert severity="error">Exam camera requirements could not be loaded. Refresh the page or contact your administrator.</Alert>
          )}
          {webcamRequired && (!attempt || attempt.status === "IN_PROGRESS") && (
            <Box sx={{ p: 2, border: 1, borderColor: "divider", borderRadius: 2 }}>
              <Typography variant="subtitle1">Camera check</Typography>
              <Typography variant="body2" color="text.secondary">
                Keep your camera enabled during the examination. The preview stays on this device; this check does not record or transmit video.
              </Typography>
              {cameraError && <Alert severity="warning" sx={{ mt: 1 }}>{cameraError}</Alert>}
              {cameraReady && <Box component="video" ref={video} autoPlay muted playsInline
                aria-label="Your camera preview" sx={{ display: "block", mt: 1, width: "100%", maxWidth: 320,
                  maxHeight: 180, borderRadius: 2, bgcolor: "black" }} />}
              <Button sx={{ mt: 1 }} variant="outlined" onClick={() => void enableCamera()}
                disabled={cameraLoading || cameraReady}>
                {cameraLoading ? "Enabling camera…" : cameraReady ? "Camera enabled" : "Enable camera"}
              </Button>
            </Box>
          )}
          {loading && (
            <Box role="status" sx={{ py: 4, display: "flex", justifyContent: "center" }}>
              <CircularProgress />
            </Box>
          )}
          {error && <Alert severity="error">{error}</Alert>}
          {started && attempt?.status === "IN_PROGRESS" && !paper && !loading && (
            <Button onClick={() => void retryPaper()}>Retry loading question paper</Button>
          )}
          {started && attempt && !paper && attempt.status !== "IN_PROGRESS" && (
            <Alert severity="info">
              Attempt {attempt.status.toLowerCase().replace("_", " ")}
              {attempt.score === null ? "" : ` · score ${attempt.score}/${attempt.maximumScore}${attempt.outcome ? ` · ${attempt.outcome}` : ""}`}
            </Alert>
          )}
          {paper && (
            <>
              <Alert severity="info">
                Paper version {paper.version}. Answers are saved to your active attempt. Correct answers are not included.
              </Alert>
              {attempt && (
                <Alert severity={attempt.status === "IN_PROGRESS" ? "info" : "success"}>
                  {attempt.status === "IN_PROGRESS"
                    ? `Attempt ${attempt.attemptId.slice(0, 8)} · deadline ${new Date(attempt.deadlineAt).toLocaleString()}`
                    : `Attempt ${attempt.status.toLowerCase().replace("_", " ")}${attempt.score === null ? "" : ` · score ${attempt.score}/${attempt.maximumScore}${attempt.outcome ? ` · ${attempt.outcome}` : ""}`}`}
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
                              {question.questionType === "MULTIPLE_CHOICE" ? (
                                <Stack role="group" aria-label={`Options for question ${question.sequence}`}>
                                  {question.options.map((option, index) => {
                                    const value = optionValue(option);
                                    const selected = selectedOptions(answers[question.questionVersionId]);
                                    return <FormControlLabel key={`${question.questionVersionId}-option-${index}`}
                                      disabled={attempt?.status !== "IN_PROGRESS" || submitting || (webcamRequired && !cameraReady)}
                                      control={<Checkbox checked={selected.includes(value)} onChange={(event) => {
                                        const next = event.target.checked ? [...selected, value] : selected.filter((item) => item !== value);
                                        void saveAnswer(question.questionVersionId, JSON.stringify(next));
                                      }} />}
                                      label={renderValue(option, `${question.questionVersionId}-option-${index}`)} />;
                                  })}
                                </Stack>
                              ) : <RadioGroup
                                aria-label={`Options for question ${question.sequence}`}
                                value={answers[question.questionVersionId] ?? ""}
                                onChange={(event) => void saveAnswer(question.questionVersionId, event.target.value)}
                              >
                                {question.options.map((option, index) => (
                                  <FormControlLabel
                                    key={`${question.questionVersionId}-option-${index}`}
                                    value={optionValue(option)}
                                    disabled={attempt?.status !== "IN_PROGRESS" || submitting || (webcamRequired && !cameraReady)}
                                    control={<Radio />}
                                    label={
                                      <Box sx={{ display: "flex", gap: 1 }}>
                                        <Typography color="text.secondary">{String.fromCharCode(65 + index)}.</Typography>
                                        <Box>{renderValue(option, `${question.questionVersionId}-option-${index}`)}</Box>
                                      </Box>
                                    }
                                  />
                                ))}
                              </RadioGroup>}
                            </>
                          )}
                          {!Array.isArray(question.options) && (
                            <TextField
                              label="Your answer"
                              multiline
                              minRows={2}
                              fullWidth
                              value={answers[question.questionVersionId] ?? ""}
                              disabled={attempt?.status !== "IN_PROGRESS" || submitting || (webcamRequired && !cameraReady)}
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
        {!started && (
          <Button variant="contained" onClick={() => void startExam()}
            disabled={loading || typeof webcamRequired !== "boolean" || (webcamRequired && !cameraReady)}>
            {loading ? "Starting…" : "Start or resume examination"}
          </Button>
        )}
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
