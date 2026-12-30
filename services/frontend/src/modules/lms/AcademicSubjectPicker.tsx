import { useEffect, useState } from "react";
import { MenuItem, Stack, TextField } from "@mui/material";
import {
  lmsApi,
  type AcademicStructureOption,
  type SemesterOption,
  type SubjectMappingOption,
} from "./lmsApi";

type Props = {
  structures: AcademicStructureOption[];
  programmeStructureId: string;
  semesterId: string;
  subjectId: string;
  onChange: (next: { programmeStructureId: string; semesterId: string; subjectId: string }) => void;
  requireSubject?: boolean;
  hideSemester?: boolean;
};

export default function AcademicSubjectPicker({
  structures,
  programmeStructureId,
  semesterId,
  subjectId,
  onChange,
  requireSubject = true,
  hideSemester = false,
}: Props) {
  const [semesters, setSemesters] = useState<SemesterOption[]>([]);
  const [subjects, setSubjects] = useState<SubjectMappingOption[]>([]);

  useEffect(() => {
    let active = true;
    if (!programmeStructureId) {
      setSemesters([]);
      return;
    }
    lmsApi.listSemesters(programmeStructureId)
      .then((list) => { if (active) setSemesters(list); })
      .catch(() => { if (active) setSemesters([]); });
    return () => { active = false; };
  }, [programmeStructureId]);

  useEffect(() => {
    let active = true;
    if (!programmeStructureId || (!hideSemester && !semesterId)) {
      setSubjects([]);
      return;
    }
    lmsApi.listSubjectMappings(programmeStructureId, hideSemester ? undefined : semesterId)
      .then((list) => { if (active) setSubjects(list); })
      .catch(() => { if (active) setSubjects([]); });
    return () => { active = false; };
  }, [hideSemester, programmeStructureId, semesterId]);

  return (
    <Stack spacing={1.5}>
      <TextField
        select
        label="Programme Structure"
        value={programmeStructureId}
        onChange={(e) => onChange({ programmeStructureId: e.target.value, semesterId: "", subjectId: "" })}
        required
        fullWidth
      >
        {structures.length === 0 && <MenuItem value="" disabled>No structures found</MenuItem>}
        {structures.map((s) => (
          <MenuItem key={s.id} value={s.id}>
            {s.programmeName}{s.specialisationName ? ` — ${s.specialisationName}` : ""} (v{s.structureVersion})
          </MenuItem>
        ))}
      </TextField>

      {!hideSemester && (
        <TextField
          select
          label="Semester"
          value={semesterId}
          disabled={!programmeStructureId}
          onChange={(e) => onChange({ programmeStructureId, semesterId: e.target.value, subjectId: "" })}
          required
          fullWidth
        >
          {semesters.length === 0 && <MenuItem value="" disabled>Select structure first</MenuItem>}
          {semesters.map((sem) => (
            <MenuItem key={sem.id} value={sem.id}>
              Year {sem.academicYearNumber} · {sem.semesterName}
            </MenuItem>
          ))}
        </TextField>
      )}

      {requireSubject && (
        <TextField
          select
          label="Subject"
          value={subjectId}
          disabled={!programmeStructureId || (!hideSemester && !semesterId)}
          onChange={(e) => onChange({ programmeStructureId, semesterId, subjectId: e.target.value })}
          required
          fullWidth
        >
          {subjects.length === 0 && <MenuItem value="" disabled>No mapped subjects found</MenuItem>}
          {subjects.map((sub) => (
            <MenuItem key={sub.id} value={sub.subjectId}>
              {sub.subjectName} ({sub.effectiveSubjectCode})
            </MenuItem>
          ))}
        </TextField>
      )}
    </Stack>
  );
}
