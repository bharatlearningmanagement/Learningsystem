import { api } from "../../../shared/api";

export type CandidateExamSchedule = {
  startTime: string;
  endTime: string;
  timeZone: string;
  lateEntryAllowed: boolean;
};

export type CandidateExam = {
  assignmentId: string;
  examId: string;
  code: string;
  name: string;
  description: string | null;
  type: "OBJECTIVE" | "DESCRIPTIVE" | "MIXED" | "CODING";
  mode: "ONLINE" | "OFFLINE" | "HYBRID";
  durationMinutes: number;
  passingMarks: number;
  instructions: string | null;
  assignmentStatus: "ASSIGNED" | "CANCELLED" | "COMPLETED";
  maxAttempts: number;
  webcamRequired: boolean;
  assignedAt: string;
  schedules: CandidateExamSchedule[];
};

export type CandidateAttempt = {
  attemptId: string;
  examId: string;
  examName: string;
  attemptNumber: number;
  status: "IN_PROGRESS" | "SUBMITTED" | "EXPIRED";
  gradingStatus: "NOT_STARTED" | "PENDING" | "COMPLETE";
  score: number | null;
  maximumScore: number;
  outcome: "PASS" | "FAIL" | null;
  startedAt: string;
  deadlineAt: string;
  submittedAt: string | null;
};

export async function listCandidateExams(): Promise<CandidateExam[]> {
  const response = await api.get<CandidateExam[]>("/v1/candidate/exams");
  return response.data;
}

export async function listCandidateAttempts(page = 0): Promise<{
  content: CandidateAttempt[];
  page?: { totalPages: number };
  totalPages?: number;
}> {
  const response = await api.get<{
    content: CandidateAttempt[];
    page?: { totalPages: number };
    totalPages?: number;
  }>("/v1/candidate/exams/attempts", { params: { page, size: 20 } });
  return response.data;
}
