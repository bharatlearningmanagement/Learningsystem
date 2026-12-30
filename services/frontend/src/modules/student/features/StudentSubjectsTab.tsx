import { useCallback, useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Paper,
  Stack,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../../shared/api";

type StudentEnrolment = {
  id: string;
  enrolmentCode: string;
  universityName: string;
  departmentName: string;
  degreeName: string;
  programmeName: string;
  specialisationName: string | null;
  programmeStructureId: string;
  structureVersion: number;
  admissionSessionCode: string;
  currentAcademicYear: number;
  currentSemesterId: string;
  currentSemesterName: string;
  currentPhaseName: string | null;
  expectedCompletionDate: string | null;
  backlogCount: number;
  enrolmentStatus: string;
};

type SubjectMapping = {
  id: string;
  effectiveSubjectCode: string;
  subjectName: string;
  subjectType: string;
  credits: number;
  isMandatory: boolean;
  semesterName: string;
  phaseName: string | null;
};

type PageRes<T> = { content: T[] };

export default function StudentSubjectsTab() {
  const navigate = useNavigate();
  const [enrolments, setEnrolments] = useState<StudentEnrolment[]>([]);
  const [subjectsByEnrolment, setSubjectsByEnrolment] = useState<Record<string, SubjectMapping[]>>({});
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const load = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const { data } = await api.get<StudentEnrolment[]>("/v1/academic/enrolments/me");
      setEnrolments(data);
      const mappingResults = await Promise.all(
        data.map(async (enr) => {
          const res = await api.get<PageRes<SubjectMapping>>("/v1/academic/programme-subject-mappings", {
            params: {
              programmeStructureId: enr.programmeStructureId,
              semesterId: enr.currentSemesterId,
              status: "ACTIVE",
              page: 0,
              size: 100,
            },
          });
          return [enr.id, res.data.content] as const;
        })
      );
      setSubjectsByEnrolment(Object.fromEntries(mappingResults));
    } catch (reason) {
      setError((reason as ApiError).message || "Academic programme and subjects could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  if (loading) return <CircularProgress size={28} aria-label="Loading my subjects" />;
  if (error) return <Alert severity="error">{error}</Alert>;
  if (enrolments.length === 0) {
    return (
      <Alert severity="info">
        No academic programme enrolment is assigned to your account yet. Contact your university administrator.
      </Alert>
    );
  }

  return (
    <Stack spacing={3}>
      <Stack direction={{ xs: "column", sm: "row" }} spacing={2} sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}>
        <Box>
          <Typography variant="h4" component="h1">My Programme &amp; Subjects</Typography>
          <Typography color="text.secondary">
            Live academic enrolment and subjects mapped to your current semester.
          </Typography>
        </Box>
        <Stack direction="row" spacing={1} sx={{ flexShrink: 0 }}>
          <Button variant="outlined" onClick={() => navigate("/student/enrolment")}>View Enrolment</Button>
          <Button variant="contained" onClick={() => navigate("/student/examination-management")}>Go to Examinations</Button>
        </Stack>
      </Stack>
      {enrolments.map((enr) => {
        const subjects = subjectsByEnrolment[enr.id] ?? [];
        return (
          <Paper key={enr.id} sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3 }}>
            <Stack spacing={2}>
              <Box>
                <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap", mb: 0.5 }}>
                  <Typography variant="h6">
                    {enr.programmeName}{enr.specialisationName ? ` — ${enr.specialisationName}` : ""}
                  </Typography>
                  <Chip size="small" color={enr.enrolmentStatus === "ACTIVE" ? "success" : "default"}
                    label={enr.enrolmentStatus} />
                </Stack>
                <Typography variant="body2" color="text.secondary">
                  {enr.enrolmentCode} · {enr.universityName} → {enr.departmentName} · {enr.degreeName}
                </Typography>
                <Typography variant="body2" color="text.secondary">
                  Session {enr.admissionSessionCode} · Year {enr.currentAcademicYear} · {enr.currentSemesterName}
                  {enr.currentPhaseName ? ` [${enr.currentPhaseName}]` : ""}
                </Typography>
              </Box>
              <Typography variant="subtitle1">Mapped Subjects ({subjects.length})</Typography>
              {subjects.length === 0 ? (
                <Typography variant="body2" color="text.secondary">
                  No subjects mapped to {enr.currentSemesterName} yet.
                </Typography>
              ) : (
                <Stack spacing={1}>
                  {subjects.map((sub) => (
                    <Box key={sub.id} sx={{ p: 1.5, border: 1, borderColor: "divider", borderRadius: 2 }}>
                      <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                        <Typography sx={{ fontWeight: 700, flexGrow: 1 }}>
                          {sub.subjectName} ({sub.effectiveSubjectCode})
                        </Typography>
                        <Chip size="small" label={sub.subjectType} variant="outlined" />
                        <Chip size="small" label={`${sub.credits} credits`} />
                        <Chip size="small" color={sub.isMandatory ? "primary" : "default"}
                          label={sub.isMandatory ? "Mandatory" : "Elective"} />
                      </Stack>
                    </Box>
                  ))}
                </Stack>
              )}
            </Stack>
          </Paper>
        );
      })}
    </Stack>
  );
}
