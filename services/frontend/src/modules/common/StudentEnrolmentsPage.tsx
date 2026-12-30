import { useCallback, useEffect, useState } from "react";
import {
  Alert,
  Autocomplete,
  Box,
  Button,
  Checkbox,
  Chip,
  CircularProgress,
  Container,
  MenuItem,
  Paper,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useAuthStore } from "../../shared/authStore";
import { useTenantStore } from "../../shared/tenantStore";
import { isPlatformOrMultiUniversityRole } from "./navigationItems";
import PaginationBar from "./PaginationBar";
import PageGuideCard from "./PageGuideCard";
import { UnifiedFilterToolbar } from "../../shared/query/UnifiedFilterToolbar";
import { useUnifiedQuery } from "../../shared/query/useUnifiedQuery";

type EligibilityResult = {
  eligible: boolean;
  reason: string | null;
  enrolmentCode?: string | null;
};

type StudentEnrolment = {
  id: string;
  studentId: string;
  enrolmentCode: string;
  universityName: string;
  departmentName: string;
  degreeName: string;
  programmeName: string;
  specialisationName: string | null;
  programmeStructureId: string;
  structureVersion: number;
  admissionSessionCode: string;
  admissionDate: string;
  currentAcademicYear: number;
  currentSemesterId: string;
  currentSemesterNumber: number;
  currentSemesterName: string;
  currentPhaseName: string | null;
  expectedCompletionDate: string | null;
  backlogCount: number;
  enrolmentStatus: "ACTIVE" | "COMPLETED" | "SUSPENDED" | "WITHDRAWN" | "ON_HOLD";
  version: number;
};

type Progression = {
  id: string;
  sessionCode: string;
  fromAcademicYear: number | null;
  toAcademicYear: number;
  toSemesterName: string;
  action: string;
  backlogCount: number;
  remarks: string | null;
  occurredAt: string;
};

type University = { id: string; code: string; name: string; status: string };
type Offering = { id: string; universityId: string; universityName: string; programmeName: string; specialisationName: string | null; status: string };
type Structure = { id: string; programmeOfferingId: string; structureVersion: number; totalDurationYears: number; status: string };
type Session = { id: string; universityId: string; sessionCode: string; status: string };
type Semester = { id: string; semesterNumber: number; semesterName: string; academicYearNumber: number };
type StudentOption = {
  id: string;
  fullName: string;
  email: string;
  rollNumber: string | null;
};

type PageRes<T> = { content: T[] };

const sectionSx = {
  py: { xs: 2.5, sm: 3.5 },
  px: { xs: 2.5, sm: 4 },
  bgcolor: "background.paper",
  border: 1,
  borderColor: "divider",
  borderRadius: 3,
  boxShadow: "0 4px 18px rgba(30,41,59,.045)",
};

export default function StudentEnrolmentsPage() {
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const [, setEnrolments] = useState<StudentEnrolment[]>([]);
  const role = useAuthStore((s) => s.role);
  const activeUniversityName = useTenantStore((s) => s.activeUniversityName);
  const canSelectUniversity = isPlatformOrMultiUniversityRole(role);
  const canRenameUsers = role === "PLATFORM_SUPER_ADMIN" || role === "SUPER_ADMIN";
  const [renamingId, setRenamingId] = useState<string | null>(null);
  const [renameValue, setRenameValue] = useState("");
  const [statusFilter] = useState<string>("ALL");

  const uq = useUnifiedQuery<StudentEnrolment>({
    pageKey: "student-enrolments",
    moduleKey: "enrolments",
    resourceKey: "student-enrolments",
    endpointBase: "/v1/academic/enrolments",
    exportJobBase: "/v1/exports/jobs",
    initialPageSize: 10,
  });
  const [eligibility, setEligibility] = useState<EligibilityResult | null>(null);
  const [universities, setUniversities] = useState<University[]>([]);
  const [offerings, setOfferings] = useState<Offering[]>([]);
  const [structures, setStructures] = useState<Structure[]>([]);
  const [sessions, setSessions] = useState<Session[]>([]);
  const [targetSemesters, setTargetSemesters] = useState<Semester[]>([]);
  const [students, setStudents] = useState<StudentOption[]>([]);
  const [studentDirectoryById, setStudentDirectoryById] = useState<Record<string, { fullName: string; email: string }>>({});

  // Cascading form: University -> Offering -> Structure + Session
  const [studentId, setStudentId] = useState("");
  const [universityId, setUniversityId] = useState("");
  const [offeringId, setOfferingId] = useState("");
  const [structureId, setStructureId] = useState("");
  const [sessionId, setSessionId] = useState("");
  const [admissionDate, setAdmissionDate] = useState(new Date().toISOString().slice(0, 10));

  const [selected, setSelected] = useState<StudentEnrolment | null>(null);
  const [history, setHistory] = useState<Progression[]>([]);
  const [promoteSessionId, setPromoteSessionId] = useState("");
  const [promoteSemesterId, setPromoteSemesterId] = useState("");
  const [promoteBacklogs, setPromoteBacklogs] = useState("0");
  const [promoteRemarks, setPromoteRemarks] = useState("");

  const [, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  useEffect(() => {
    if (!canSelectUniversity && activeUniversityId) {
      setUniversityId(activeUniversityId);
    }
  }, [canSelectUniversity, activeUniversityId]);

  const loadAll = useCallback(async () => {
    setLoading(true);
    try {
      const targetUniId = universityId || activeUniversityId || "";
      const [eRes, uRes, oRes, stRes, sesRes, usersRes, uniAssignRes] = await Promise.all([
        api.get<PageRes<StudentEnrolment>>("/v1/academic/enrolments", {
          params: {
            page: 0,
            size: 50,
            universityId: activeUniversityId || undefined,
            status: statusFilter === "ALL" ? undefined : statusFilter,
          },
        }),
        api.get<PageRes<University>>("/v1/academic/universities", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Offering>>("/v1/academic/programme-offerings", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Structure>>("/v1/academic/structures", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Session>>("/v1/academic/sessions", { params: { page: 0, size: 100 } }),
        api.get<{ id: string; fullName: string; email: string; role: string }[]>("/auth/admin/users").catch(() => ({ data: [] })),
        targetUniId
          ? api.get<{ userId: string }[]>(`/v1/tenant/assignments/university/${targetUniId}`).catch(() => ({ data: null }))
          : Promise.resolve({ data: null }),
      ]);
      const allowedUserIds = Array.isArray(uniAssignRes.data)
        ? new Set(uniAssignRes.data.map((a) => a.userId))
        : null;
      const rollByStudent = new Map<string, string>();
      for (const enr of eRes.data.content) {
        if (enr.studentId && enr.enrolmentCode) rollByStudent.set(enr.studentId, enr.enrolmentCode);
      }
      const studentOpts: StudentOption[] = usersRes.data
        .filter((u) => u.role === "STUDENT" && (!allowedUserIds || allowedUserIds.has(u.id)))
        .map((u) => ({
          id: u.id,
          fullName: u.fullName || u.email,
          email: u.email,
          rollNumber: rollByStudent.get(u.id) ?? null,
        }));
      for (const enr of eRes.data.content) {
        if (!studentOpts.some((s) => s.id === enr.studentId)) {
          studentOpts.push({
            id: enr.studentId,
            fullName: enr.enrolmentCode || enr.studentId,
            email: "",
            rollNumber: enr.enrolmentCode,
          });
        }
      }
      const dirById: Record<string, { fullName: string; email: string }> = {};
      for (const u of usersRes.data) {
        dirById[u.id] = { fullName: u.fullName || u.email, email: u.email };
      }
      setStudentDirectoryById(dirById);
      setStudents(studentOpts);
      setEnrolments(eRes.data.content);
      setUniversities(uRes.data.content);
      setOfferings(oRes.data.content);
      setStructures(stRes.data.content);
      setSessions(sesRes.data.content);
      if (activeUniversityId) {
        setUniversityId(activeUniversityId);
      }
    } catch (reason) {
      setError((reason as ApiError).message || "Enrolments could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, [activeUniversityId, statusFilter, universityId]);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  const inspect = async (enr: StudentEnrolment) => {
    setSelected(enr);
    setEligibility(null);
    setPromoteBacklogs(String(enr.backlogCount));
    setPromoteSemesterId("");
    setPromoteSessionId("");
    try {
      const [histRes, semRes] = await Promise.all([
        api.get<Progression[]>(`/v1/academic/enrolments/${enr.id}/progression`),
        api.get<Semester[]>(`/v1/academic/structures/${enr.programmeStructureId}/semesters`),
      ]);
      setHistory(histRes.data);
      setTargetSemesters(semRes.data.filter((s) => s.semesterNumber > enr.currentSemesterNumber));
    } catch (reason) {
      setError((reason as ApiError).message || "Progression details could not be loaded.");
    }
  };

  const changeEnrolmentStatus = async (status: StudentEnrolment["enrolmentStatus"]) => {
    if (!selected) return;
    setBusy(true); setError(""); setSuccess("");
    try {
      const { data } = await api.post<StudentEnrolment>(`/v1/academic/enrolments/${selected.id}/status`, {
        version: selected.version,
        status,
        remarks: promoteRemarks.trim() || `Status changed to ${status}`,
      });
      setPromoteRemarks("");
      setSuccess(`${data.enrolmentCode} status updated to ${data.enrolmentStatus}.`);
      await loadAll();
      await inspect(data);
    } catch (reason) {
      setError((reason as ApiError).message || "Could not update enrolment status.");
    } finally { setBusy(false); }
  };

  const checkEligibility = async (enr: StudentEnrolment) => {
    setBusy(true); setError("");
    try {
      const { data } = await api.get<EligibilityResult>("/v1/academic/enrolments/eligibility", {
        params: {
          studentId: enr.studentId,
          programmeStructureId: enr.programmeStructureId,
          semesterId: enr.currentSemesterId,
        },
      });
      setEligibility(data);
    } catch (reason) {
      setError((reason as ApiError).message || "Eligibility check failed.");
    } finally { setBusy(false); }
  };

  const enrol = async () => {
    if (!studentId.trim() || !universityId || !offeringId || !structureId || !sessionId || !admissionDate) {
      setError("Complete all enrolment fields.");
      return;
    }
    setBusy(true); setError(""); setSuccess("");
    try {
      await api.post("/v1/academic/enrolments", {
        studentId: studentId.trim(),
        universityId,
        programmeOfferingId: offeringId,
        programmeStructureId: structureId,
        admissionSessionId: sessionId,
        admissionDate,
      });
      setStudentId("");
      setSuccess("Student enrolled with auto-generated enrolment ID.");
      await loadAll();
    } catch (reason) {
      setError((reason as ApiError).message || "Could not enrol student.");
    } finally { setBusy(false); }
  };

  const promote = async () => {
    if (!selected || !promoteSessionId || !promoteSemesterId) {
      setError("Select target session and semester.");
      return;
    }
    setBusy(true); setError(""); setSuccess("");
    try {
      const { data } = await api.post<StudentEnrolment>(`/v1/academic/enrolments/${selected.id}/promote`, {
        version: selected.version,
        targetSessionId: promoteSessionId,
        targetSemesterId: promoteSemesterId,
        backlogCount: Number(promoteBacklogs),
        remarks: promoteRemarks.trim() || null,
      });
      setPromoteRemarks("");
      setSuccess(`Promoted ${data.enrolmentCode} to ${data.currentSemesterName}.`);
      await loadAll();
      await inspect(data);
    } catch (reason) {
      setError((reason as ApiError).message || "Could not promote student.");
    } finally { setBusy(false); }
  };

  const filteredOfferings = offerings.filter((o) => o.status === "ACTIVE" && (!universityId || o.universityId === universityId));
  const filteredStructures = structures.filter((s) => s.status === "ACTIVE" && (!offeringId || s.programmeOfferingId === offeringId));
  const filteredSessions = sessions.filter((s) => s.status === "ACTIVE" && (!universityId || s.universityId === universityId));

  const saveRename = async (studentId: string) => {
    const trimmed = renameValue.trim();
    if (!trimmed) {
      setError("Enter a valid full name.");
      return;
    }
    setBusy(true); setError(""); setSuccess("");
    try {
      const { data } = await api.patch<{ id: string; fullName: string; email: string }>(
        `/auth/admin/users/${studentId}`,
        { fullName: trimmed }
      );
      setStudentDirectoryById((prev) => ({
        ...prev,
        [studentId]: { fullName: data.fullName || trimmed, email: data.email ?? prev[studentId]?.email ?? "" },
      }));
      setRenamingId(null);
      setRenameValue("");
      setSuccess(`Updated student name to "${data.fullName || trimmed}".`);
    } catch (reason) {
      setError((reason as ApiError).message || "Could not rename student.");
    } finally {
      setBusy(false);
    }
  };

  const formatStudentHeading = (enr: StudentEnrolment) => {
    const profile = studentDirectoryById[enr.studentId];
    return profile?.fullName
      ? `${profile.fullName} · ${enr.enrolmentCode}`
      : enr.enrolmentCode;
  };

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Stack spacing={3}>
        <Box sx={{
          py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 4, border: "none",
          background: "linear-gradient(135deg, #18181B 0%, #450A0A 55%, #991B1B 100%)", color: "#FFFFFF", boxShadow: "0 10px 28px rgba(24,24,27,.16)",
        }}>
          <Typography variant="overline" sx={{ color: "#FDE68A", fontWeight: 700, letterSpacing: ".08em" }}>
            Academic Master Data · Phase 5
          </Typography>
          <Typography variant="h4" component="h1" sx={{ fontWeight: 800, color: "#FFFFFF" }}>Student Enrolment & Progression</Typography>
          <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
            Enrol students using approved academic master records, auto-generate enrolment IDs, and manage semester promotion.
          </Typography>
        </Box>

        <PageGuideCard
          title="How Student Enrolment & Progression Works"
          purpose="Enrol university-registered students into approved programme offerings, track enrolment IDs, verify examination eligibility, and promote students across semesters."
          rules="Only students registered with the active university appear in the enrolment search. Progression history is preserved immutably."
          approvers="University Admin or Exam Controller."
        />
        {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
        {success && <Alert severity="success" onClose={() => setSuccess("")}>{success}</Alert>}

        <Paper sx={sectionSx}>
          <Stack spacing={2}>
            <Typography variant="h6">New student enrolment</Typography>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
              <Autocomplete
                fullWidth
                freeSolo
                options={students}
                getOptionLabel={(opt) => typeof opt === "string"
                  ? opt
                  : `${opt.fullName}${opt.rollNumber ? ` · ${opt.rollNumber}` : ""}${opt.email ? ` (${opt.email})` : ""}`}
                filterOptions={(options, state) => {
                  const q = state.inputValue.trim().toLowerCase();
                  if (!q) return options;
                  return options.filter((o) =>
                    o.fullName.toLowerCase().includes(q)
                    || o.id.toLowerCase().includes(q)
                    || (o.email && o.email.toLowerCase().includes(q))
                    || (o.rollNumber && o.rollNumber.toLowerCase().includes(q)),
                  );
                }}
                value={students.find((s) => s.id === studentId) ?? (studentId || null)}
                onInputChange={(_, val, reason) => {
                  if (reason === "input") setStudentId(val);
                  if (reason === "clear") setStudentId("");
                }}
                onChange={(_, val) => {
                  if (typeof val === "string") setStudentId(val);
                  else if (val) setStudentId(val.id);
                  else setStudentId("");
                }}
                renderInput={(params) => (
                  <TextField
                    {...params}
                    label="Student (search by name, roll no., email, or UUID)"
                    helperText={(() => {
                      const s = students.find((x) => x.id === studentId);
                      return s ? `Selected: ${s.fullName}${s.rollNumber ? ` · Roll: ${s.rollNumber}` : ""}` : "Select a saved student from the directory.";
                    })()}
                  />
                )}
              />
              <TextField type="date" label="Admission date" slotProps={{ inputLabel: { shrink: true } }}
                value={admissionDate} onChange={(e) => setAdmissionDate(e.target.value)} sx={{ minWidth: 190 }} />
            </Stack>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "center" } }}>
              {canSelectUniversity ? (
                <TextField select fullWidth label="University" value={universityId} onChange={(e) => {
                  setUniversityId(e.target.value); setOfferingId(""); setStructureId(""); setSessionId("");
                }}>
                  {universities.filter((u) => u.status === "ACTIVE").map((u) => (
                    <MenuItem key={u.id} value={u.id}>{u.name} ({u.code})</MenuItem>
                  ))}
                </TextField>
              ) : activeUniversityName ? (
                <Chip color="primary" variant="outlined" label={`University: ${activeUniversityName}`} sx={{ alignSelf: "center" }} />
              ) : null}
              <TextField select fullWidth label="Programme offering" value={offeringId} disabled={!universityId}
                onChange={(e) => { setOfferingId(e.target.value); setStructureId(""); }}>
                {filteredOfferings.map((o) => (
                  <MenuItem key={o.id} value={o.id}>{o.programmeName}{o.specialisationName ? ` — ${o.specialisationName}` : ""}</MenuItem>
                ))}
              </TextField>
            </Stack>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
              <TextField select fullWidth label="Academic structure" value={structureId} disabled={!offeringId}
                onChange={(e) => setStructureId(e.target.value)}>
                {filteredStructures.map((s) => (
                  <MenuItem key={s.id} value={s.id}>v{s.structureVersion} ({s.totalDurationYears} years)</MenuItem>
                ))}
              </TextField>
              <TextField select fullWidth label="Admission session" value={sessionId} disabled={!universityId}
                onChange={(e) => setSessionId(e.target.value)}>
                {filteredSessions.map((s) => <MenuItem key={s.id} value={s.id}>{s.sessionCode}</MenuItem>)}
              </TextField>
              <Button variant="contained" disabled={busy} onClick={() => void enrol()}>Enrol</Button>
            </Stack>
          </Stack>
        </Paper>

        <Paper sx={sectionSx}>
          <Stack spacing={2}>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}
              sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
              <Typography variant="h6">Enrolled students ({uq.totalElements})</Typography>
              {uq.rows.length > 0 && (
                <Button
                  size="small"
                  variant="text"
                  onClick={() => uq.toggleSelectAllOnPage(uq.rows.map((e) => e.id))}
                >
                  {uq.rows.every((e) => uq.selectedIds.includes(e.id)) ? "Unselect page" : "Select page"}
                </Button>
              )}
            </Stack>

            <UnifiedFilterToolbar
              metadata={uq.metadata}
              searchInput={uq.searchInput}
              onSearchInputChange={uq.setSearchInput}
              onSearchSubmit={uq.submitSearchNow}
              filters={uq.filters}
              combinator={uq.combinator}
              onApplyFilters={uq.applyFilters}
              dateRange={uq.dateRange}
              onApplyDateRange={uq.applyDateRange}
              sort={uq.sort}
              onApplySort={uq.applySort}
              totalElements={uq.totalElements}
              selectedCount={uq.selectedIds.length}
              loading={uq.loading}
              exporting={uq.exporting}
              error={uq.error}
              notice={uq.notice}
              onDismissError={() => uq.setError("")}
              onDismissNotice={() => uq.setNotice("")}
              onClearAll={uq.clearAll}
              onRefresh={() => {
                void uq.refresh();
              }}
              presets={uq.presets}
              activePresetId={uq.activePresetId}
              onApplyPreset={uq.applyPreset}
              onSavePreset={uq.savePreset}
              onDeletePreset={uq.deletePreset}
              onSetDefaultPreset={uq.setDefaultPreset}
              onExport={uq.runExport}
              placeholder="Search enrolment code, student, programme, status..."
            />

            {uq.loading ? (
              <Box sx={{ py: 3, display: "flex", justifyContent: "center" }}>
                <CircularProgress size={28} />
              </Box>
            ) : uq.rows.length === 0 ? (
              <Typography color="text.secondary">No academic enrolments match the current search and filter criteria.</Typography>
            ) : (
              <Stack spacing={1.25}>
                {uq.rows.map((enr) => (
                  <Box key={enr.id} sx={{
                    p: 1.75, border: 1, borderRadius: 2,
                    borderColor: selected?.id === enr.id || uq.selectedIds.includes(enr.id) ? "primary.main" : "divider",
                  }}>
                    <Stack direction={{ xs: "column", sm: "row" }} spacing={1}
                      sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}>
                      <Stack direction="row" spacing={1} sx={{ alignItems: "center", minWidth: 0 }}>
                        <Checkbox
                          size="small"
                          checked={uq.selectedIds.includes(enr.id)}
                          onChange={() => uq.toggleSelectId(enr.id)}
                          slotProps={{ input: { "aria-label": `Select enrolment ${enr.enrolmentCode}` } }}
                        />
                        <Box>
                          <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                            <Typography sx={{ fontWeight: 700 }}>{formatStudentHeading(enr)}</Typography>
                            <Chip size="small" label={enr.enrolmentStatus}
                              color={enr.enrolmentStatus === "ACTIVE" ? "success" : "default"} />
                            <Chip size="small" label={`Year ${enr.currentAcademicYear} · ${enr.currentSemesterName}`} variant="outlined" />
                            {enr.backlogCount > 0 && <Chip size="small" color="warning" label={`${enr.backlogCount} backlogs`} />}
                          </Stack>
                          <Typography variant="body2" color="text.secondary">
                            {studentDirectoryById[enr.studentId]?.email ? `${studentDirectoryById[enr.studentId].email} · ` : ""}
                            {enr.universityName} → {enr.departmentName} → {enr.programmeName}
                            {enr.specialisationName ? ` (${enr.specialisationName})` : ""} · Session {enr.admissionSessionCode}
                          </Typography>
                        </Box>
                      </Stack>
                      <Stack direction="row" spacing={1} sx={{ flexShrink: 0 }}>
                        {canRenameUsers && (
                          <Button
                            size="small"
                            variant="outlined"
                            onClick={() => {
                              setRenamingId(enr.studentId);
                              setRenameValue(studentDirectoryById[enr.studentId]?.fullName ?? "");
                            }}
                          >
                            Rename
                          </Button>
                        )}
                        <Button size="small" onClick={() => void inspect(enr)}>Progression</Button>
                      </Stack>
                    </Stack>
                    {renamingId === enr.studentId && (
                      <Stack direction={{ xs: "column", sm: "row" }} spacing={1} sx={{ mt: 1.5, alignItems: { sm: "center" } }}>
                        <TextField
                          size="small"
                          label="Student full name"
                          value={renameValue}
                          onChange={(e) => setRenameValue(e.target.value)}
                          fullWidth
                        />
                        <Button size="small" variant="contained" disabled={busy} onClick={() => void saveRename(enr.studentId)}>
                          Save name
                        </Button>
                        <Button size="small" disabled={busy} onClick={() => { setRenamingId(null); setRenameValue(""); }}>
                          Cancel
                        </Button>
                      </Stack>
                    )}
                  </Box>
                ))}
                <PaginationBar
                  totalItems={uq.totalElements}
                  page={uq.page}
                  pageSize={uq.size}
                  onPageChange={uq.setPage}
                  onPageSizeChange={uq.setSize}
                  pageSizeOptions={[10, 20, 50, 100]}
                />
              </Stack>
            )}
          </Stack>
        </Paper>

        {selected && (
          <Paper sx={sectionSx}>
            <Stack spacing={2}>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1}
                sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
                <Typography variant="h6">Progression & Status — {formatStudentHeading(selected)}</Typography>
                <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap" }}>
                  <Button size="small" variant="outlined" disabled={busy}
                    onClick={() => void checkEligibility(selected)}>Check Eligibility</Button>
                  {selected.enrolmentStatus !== "ACTIVE" && (
                    <Button size="small" color="success" variant="outlined" disabled={busy}
                      onClick={() => void changeEnrolmentStatus("ACTIVE")}>Activate</Button>
                  )}
                  {selected.enrolmentStatus === "ACTIVE" && (
                    <Button size="small" color="warning" variant="outlined" disabled={busy}
                      onClick={() => void changeEnrolmentStatus("SUSPENDED")}>Suspend</Button>
                  )}
                  {selected.enrolmentStatus === "ACTIVE" && (
                    <Button size="small" variant="outlined" disabled={busy}
                      onClick={() => void changeEnrolmentStatus("ON_HOLD")}>On Hold</Button>
                  )}
                  {selected.enrolmentStatus === "ACTIVE" && (
                    <Button size="small" color="error" variant="outlined" disabled={busy}
                      onClick={() => void changeEnrolmentStatus("WITHDRAWN")}>Withdraw</Button>
                  )}
                </Stack>
              </Stack>
              {eligibility && (
                <Alert severity={eligibility.eligible ? "success" : "warning"} onClose={() => setEligibility(null)}>
                  {eligibility.eligible ? "Eligible for examinations in the current semester." : `Not eligible: ${eligibility.reason ?? "Enrolment is not active."}`}
                </Alert>
              )}
              {selected.enrolmentStatus === "ACTIVE" && targetSemesters.length > 0 && (
                <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "center" } }}>
                  <TextField select fullWidth label="Target session" value={promoteSessionId}
                    onChange={(e) => setPromoteSessionId(e.target.value)}>
                    {sessions.filter((s) => s.status === "ACTIVE").map((s) => (
                      <MenuItem key={s.id} value={s.id}>{s.sessionCode}</MenuItem>
                    ))}
                  </TextField>
                  <TextField select fullWidth label="Target semester" value={promoteSemesterId}
                    onChange={(e) => setPromoteSemesterId(e.target.value)}>
                    {targetSemesters.map((s) => (
                      <MenuItem key={s.id} value={s.id}>Year {s.academicYearNumber} · {s.semesterName}</MenuItem>
                    ))}
                  </TextField>
                  <TextField type="number" label="Backlogs" value={promoteBacklogs} sx={{ width: 110 }}
                    slotProps={{ htmlInput: { min: 0 } }} onChange={(e) => setPromoteBacklogs(e.target.value)} />
                  <TextField fullWidth label="Remarks" value={promoteRemarks} onChange={(e) => setPromoteRemarks(e.target.value)} />
                  <Button variant="contained" disabled={busy} onClick={() => void promote()}>Promote</Button>
                </Stack>
              )}
              {history.map((h) => (
                <Box key={h.id} sx={{ p: 1.5, border: 1, borderColor: "divider", borderRadius: 2 }}>
                  <Typography variant="body2">
                    <strong>{h.action}</strong> · {h.sessionCode} → Year {h.toAcademicYear} · {h.toSemesterName}
                    {h.backlogCount > 0 ? ` · ${h.backlogCount} backlogs` : ""}
                  </Typography>
                  <Typography variant="caption" color="text.secondary">
                    {new Date(h.occurredAt).toLocaleString()}{h.remarks ? ` · ${h.remarks}` : ""}
                  </Typography>
                </Box>
              ))}
            </Stack>
          </Paper>
        )}
      </Stack>
    </Container>
  );
}