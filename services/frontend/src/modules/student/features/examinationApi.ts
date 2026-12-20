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

export async function listCandidateExams(): Promise<CandidateExam[]> {
  const response = await api.get<CandidateExam[]>("/v1/candidate/exams");
  return response.data;
}
