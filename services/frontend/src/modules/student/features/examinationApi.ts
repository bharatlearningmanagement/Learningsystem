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
  assignedAt: string;
  schedules: CandidateExamSchedule[];
};

export type CandidateAttempt = {
  attemptId: string;
  examId: string;
  attemptNumber: number;
  status: "IN_PROGRESS" | "SUBMITTED" | "EXPIRED";
  gradingStatus: "NOT_STARTED" | "PENDING" | "COMPLETE";
  score: number | null;
  maximumScore: number;
  startedAt: string;
  deadlineAt: string;
  submittedAt: string | null;
};

export async function listCandidateExams(): Promise<CandidateExam[]> {
  const response = await api.get<CandidateExam[]>("/v1/candidate/exams");
  return response.data;
}

export async function listCandidateAttempts(): Promise<CandidateAttempt[]> {
  const response = await api.get<{ content: CandidateAttempt[] }>("/v1/candidate/exams/attempts");
  return response.data.content;
}
