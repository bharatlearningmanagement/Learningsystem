import { useCallback, useEffect, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Checkbox,
  Chip,
  CircularProgress,
  Container,
  FormControl,
  InputLabel,
  ListItemText,
  MenuItem,
  Select,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Tooltip,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useAuthStore } from "../../shared/authStore";
import { useTenantStore } from "../../shared/tenantStore";
import { decodeToken } from "../../shared/jwt";
import PageGuideCard from "./PageGuideCard";
import { UnifiedFilterToolbar } from "../../shared/query/UnifiedFilterToolbar";
import { useUnifiedQuery } from "../../shared/query/useUnifiedQuery";

type Exam = {
  id: string;
  code: string;
  name: string;
  status: string;
};

type Student = {
  id: string;
  fullName: string;
  email: string;
};

type CandidateGroup = {
  id: string;
  name: string;
  memberCount: number;
};

type ExamPage = {
  content: Exam[];
};

type BulkAssignmentResult = {
  requestedCount: number;
  assignedCount: number;
  rejectedCount: number;
  rejected: { candidateId: string; reason: string }[];
};

export default function ExamAssignmentDashboard() {
  const [exams, setExams] = useState<Exam[]>([]);
  const [students, setStudents] = useState<Student[]>([]);
  const [groups, setGroups] = useState<CandidateGroup[]>([]);
  const [examId, setExamId] = useState("");
  const [studentIds, setStudentIds] = useState<string[]>([]);
  const [maxAttempts, setMaxAttempts] = useState(1);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [examLoadFailed, setExamLoadFailed] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");
  const [studentError, setStudentError] = useState("");
  const [groupError, setGroupError] = useState("");
  const [success, setSuccess] = useState("");
  const [rejections, setRejections] = useState<BulkAssignmentResult["rejected"]>([]);
  const [groupId, setGroupId] = useState("");
  const [groupDialogOpen, setGroupDialogOpen] = useState(false);
  const [groupName, setGroupName] = useState("");
  const [editingGroupId, setEditingGroupId] = useState("");
  const [groupMemberIds, setGroupMemberIds] = useState<string[]>([]);
  const [assignedRows, setAssignedRows] = useState<
    { id: string; examId: string; candidateId: string; status: string; maxAttempts: number; assignedAt: string }[]
  >([]);
  const [assignedLoading, setAssignedLoading] = useState(false);
  const [assignedSearch, setAssignedSearch] = useState("");
  const [assignedStatusFilter, setAssignedStatusFilter] = useState("ALL");
  const token = useAuthStore((state) => state.token);
  const activeUniversityId = useTenantStore((state) => state.activeUniversityId);
  const missingOrganisationClaim = !decodeToken(token ?? "")?.organisationId;

  const loadAssigned = useCallback(async (targetExamId: string) => {
    if (!targetExamId) {
      setAssignedRows([]);
      return;
    }
    setAssignedLoading(true);
    try {
      const { data } = await api.get<
        { id: string; examId: string; candidateId: string; status: string; maxAttempts: number; assignedAt: string }[]
      >(`/v1/exams/${targetExamId}/assignments`);
      setAssignedRows(Array.isArray(data) ? data : []);
    } catch {
      setAssignedRows([]);
    } finally {
      setAssignedLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadAssigned(examId);
  }, [examId, loadAssigned]);

  const loadOptions = useCallback(async () => {
    try {
      // Always resolve the active university tenant before loading students so we never leak other universities.
      let effectiveUniversityId = activeUniversityId;
      if (!effectiveUniversityId) {
        try {
          const myUnis = await api.get<{ universityId?: string; id?: string; isDefault?: boolean }[]>(
            "/v1/tenant/my-universities"
          );
          const list = myUnis.data ?? [];
          const picked = list.find((u) => u.isDefault) ?? list[0];
          effectiveUniversityId = picked?.universityId ?? picked?.id ?? null;
        } catch {
          effectiveUniversityId = null;
        }
      }

      const [examResult, studentResult, groupResult, uniAssignResult] = await Promise.allSettled([
        api.get<ExamPage>("/v1/exams", {
          params: { status: "PUBLISHED", page: 0, size: 100, sort: "name", direction: "ASC" },
        }),
        api.get<Student[]>("/auth/students"),
        api.get<CandidateGroup[]>("/auth/groups"),
        effectiveUniversityId
          ? api.get<{ userId: string; status: string }[]>(`/v1/tenant/assignments/university/${effectiveUniversityId}`)
          : Promise.resolve({ data: null }),
      ]);
      setError("");
      setStudentError("");
      setGroupError("");
      if (examResult.status === "fulfilled") {
        setExamLoadFailed(false);
        setExams(examResult.value.data.content);
      } else {
        setExamLoadFailed(true);
        setExams([]);
        const apiError = examResult.reason as ApiError;
        setError(
          missingOrganisationClaim
            ? "This login token has no organisation ID. Restart Auth Service, log out, and sign in again."
            : apiError.message || "Could not load published examinations.",
        );
      }
      if (studentResult.status === "fulfilled") {
        const rawStudents = studentResult.value.data;
        const uniRows =
          uniAssignResult.status === "fulfilled" && Array.isArray(uniAssignResult.value.data)
            ? uniAssignResult.value.data
            : null;
        if (effectiveUniversityId && uniRows) {
          const allowedStudentIds = new Set(
            uniRows.filter((a) => a.status === "ACTIVE").map((a) => a.userId),
          );
          setStudents(rawStudents.filter((s) => allowedStudentIds.has(s.id)));
        } else {
          // Strict fail-closed: NEVER show students from other universities when tenant scope is missing or lookup fails.
          setStudents([]);
        }
      } else {
        const apiError = studentResult.reason as ApiError;
        setStudentError(
          apiError.status === 404
            ? "Student listing is unavailable in the running Auth Service. Restart it with the latest code, then refresh."
            : apiError.message || "Could not load active students.",
        );
      }
      if (groupResult.status === "fulfilled") {
        setGroups(groupResult.value.data);
      } else {
        setGroups([]);
        const apiError = groupResult.reason as ApiError;
        setGroupError(
          apiError.status === 404
            ? "Group management is unavailable in the running Auth Service. Restart it with the latest code."
            : apiError.message || "Could not load candidate groups.",
        );
      }
    } finally {
      setLoading(false);
    }
  }, [missingOrganisationClaim, activeUniversityId]);

  useEffect(() => {
    void loadOptions();
  }, [loadOptions]);

  const assignExam = async () => {
    if (!examId || studentIds.length === 0) {
      setError("Choose a published examination and at least one student.");
      return;
    }
    setSubmitting(true);
    setError("");
    setSuccess("");
    setRejections([]);
    try {
      const { data } = await api.post<BulkAssignmentResult>(`/v1/exams/${examId}/assignments/bulk`, {
        candidateIds: studentIds,
        maxAttempts,
      });
      const exam = exams.find((item) => item.id === examId);
      setSuccess(
        `${exam?.name ?? "Examination"} assigned to ${data.assignedCount} of ${data.requestedCount} selected student(s).`,
      );
      setRejections(data.rejected);
    } catch (reason) {
      const apiError = reason as ApiError;
      setError(apiError.message || "The examination could not be assigned.");
    } finally {
      setSubmitting(false);
    }
  };

  const assignGroup = async () => {
    if (!examId || !groupId) {
      setError("Choose a published examination and a candidate group.");
      return;
    }
    setSubmitting(true);
    setError("");
    setSuccess("");
    setRejections([]);
    try {
      const { data } = await api.post<BulkAssignmentResult>(
        `/v1/exams/${examId}/assignments/groups`,
        { groupId, maxAttempts },
      );
      const group = groups.find((item) => item.id === groupId);
      const exam = exams.find((item) => item.id === examId);
      setSuccess(
        `${exam?.name ?? "Examination"} assigned to ${data.assignedCount} of ${data.requestedCount} student(s) in ${group?.name ?? "the group"}.`,
      );
      setRejections(data.rejected);
    } catch (reason) {
      const apiError = reason as ApiError;
      setError(apiError.message || "The examination could not be assigned to this group.");
    } finally {
      setSubmitting(false);
    }
  };

  const createGroup = async () => {
    setSaving(true);
    setError("");
    try {
      const { data } = await api.post<CandidateGroup>("/auth/groups", { name: groupName });
      setGroups((current) => [...current, data].sort((a, b) => a.name.localeCompare(b.name)));
      setEditingGroupId(data.id);
      setGroupMemberIds([]);
      setGroupName("");
    } catch (reason) {
      const apiError = reason as ApiError;
      setError(apiError.message || "The candidate group could not be created.");
    } finally {
      setSaving(false);
    }
  };

  const selectGroupForEditing = async (selectedGroupId: string) => {
    setEditingGroupId(selectedGroupId);
    setGroupMemberIds([]);
    if (!selectedGroupId) return;
    try {
      const { data } = await api.get<Student[]>(`/auth/groups/${selectedGroupId}/students`);
      setGroupMemberIds(data.map((student) => student.id));
    } catch (reason) {
      const apiError = reason as ApiError;
      setError(apiError.message || "Group members could not be loaded.");
    }
  };

  const saveGroupMembers = async () => {
    if (!editingGroupId) return;
    setSaving(true);
    setError("");
    try {
      const { data } = await api.put<CandidateGroup>(`/auth/groups/${editingGroupId}/members`, {
        candidateIds: groupMemberIds,
      });
      setGroups((current) => current.map((group) => group.id === data.id ? data : group));
      setSuccess(`Members saved for ${data.name}.`);
    } catch (reason) {
      const apiError = reason as ApiError;
      setError(apiError.message || "Group members could not be saved.");
    } finally {
      setSaving(false);
    }
  };

  return (
    <Box sx={{ flexGrow: 1, display: "flex", flexDirection: "column", bgcolor: "background.default" }}>
      <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 }, flexGrow: 1, width: "100%", minWidth: 0 }}>
        <Stack spacing={3}>
          <Box sx={{
            py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 4,
            background: "linear-gradient(135deg, #18181B 0%, #450A0A 55%, #991B1B 100%)", color: "#FFFFFF", boxShadow: "0 10px 28px rgba(24,24,27,.16)",
            border: "none",
          }}>
            <Chip size="small" label="CANDIDATE ASSIGNMENTS" sx={{
              mb: 1, bgcolor: "rgba(255,255,255,.16)", color: "#FFFFFF",
              fontWeight: 750, letterSpacing: ".07em", fontSize: 10,
            }} />
            <Typography variant="h4" component="h1" sx={{ fontWeight: 800, color: "#FFFFFF" }}>Assign an examination</Typography>
            <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
              Select a published assessment, then assign it to students individually or by group.
            </Typography>
          </Box>
          <PageGuideCard
            title="How Examination Assignments Work"
            purpose="Assign published examinations to active students belonging to your university, individually or using candidate groups, and set maximum attempts."
            rules="Only published examinations and active students registered with the current university appear here. Other universities' students are excluded."
            approvers="Department Admin, Exam Controller, or University Admin."
          />

          {error && !missingOrganisationClaim && <Alert severity="error">{error}</Alert>}
          {studentError && !missingOrganisationClaim && <Alert severity="error">{studentError}</Alert>}
          {groupError && !missingOrganisationClaim && <Alert severity="warning">{groupError}</Alert>}
          {missingOrganisationClaim && (
            <Alert severity="warning">
              This session was issued without an organisation ID. Restart Auth Service with the latest code, then log out
              and sign in again. The updated Auth Service also provides the student directory used for assignments.
            </Alert>
          )}
          {success && <Alert severity="success">{success}</Alert>}
          {rejections.length > 0 && (
            <Alert severity="warning">
              <Typography variant="subtitle2">Some students were not assigned:</Typography>
              {rejections.map((rejection, index) => {
                const student = students.find((item) => item.id === rejection.candidateId);
                return (
                  <Typography key={`${rejection.candidateId}-${index}`} variant="body2">
                    {student ? `${student.fullName} (${student.email})` : rejection.candidateId}: {rejection.reason}
                  </Typography>
                );
              })}
            </Alert>
          )}

          {loading ? (
            <Box role="status" sx={{ py: 4, display: "flex", justifyContent: "center" }}>
              <CircularProgress />
            </Box>
          ) : (
            <Stack spacing={2}>
            <Box sx={{
              py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, border: 1, borderColor: "divider",
              borderRadius: 3, bgcolor: "background.paper", boxShadow: "0 4px 16px rgba(30,41,59,.04)",
            }}>
            <Stack spacing={2}>
              <Box>
                <Typography variant="h6">Assign to students</Typography>
                <Typography variant="body2" color="text.secondary">
                  Choose an exam and one or more active students.
                </Typography>
              </Box>
              <FormControl fullWidth>
                <InputLabel id="exam-select-label">Published examination</InputLabel>
                <Select
                  labelId="exam-select-label"
                  value={examId}
                  label="Published examination"
                  onChange={(event) => setExamId(event.target.value)}
                >
                  {exams.map((exam) => (
                    <MenuItem key={exam.id} value={exam.id}>
                      {exam.code} — {exam.name}
                    </MenuItem>
                  ))}
                </Select>
              </FormControl>
              {!examLoadFailed && exams.length === 0 && (
                <Alert severity="info">There are no published examinations available to assign.</Alert>
              )}
              <FormControl fullWidth>
                <InputLabel id="student-select-label">Students</InputLabel>
                <Select
                  labelId="student-select-label"
                  multiple
                  value={studentIds}
                  label="Students"
                  renderValue={(selected) =>
                    students
                      .filter((student) => selected.includes(student.id))
                      .map((student) => student.email)
                      .join(", ")
                  }
                  onChange={(event) =>
                    setStudentIds(typeof event.target.value === "string"
                      ? event.target.value.split(",")
                      : event.target.value)
                  }
                >
                  {students.map((student) => (
                    <MenuItem key={student.id} value={student.id}>
                      <Checkbox checked={studentIds.includes(student.id)} />
                      <ListItemText primary={student.fullName} secondary={student.email} />
                    </MenuItem>
                  ))}
                </Select>
              </FormControl>
              {!studentError && students.length === 0 && (
                <Alert severity="info">No active student accounts were found.</Alert>
              )}
              <TextField
                type="number"
                label="Maximum attempts"
                value={maxAttempts}
                onChange={(event) => setMaxAttempts(Math.max(1, Number(event.target.value)))}
                slotProps={{ htmlInput: { min: 1, step: 1 } }}
                fullWidth
              />
              <Stack direction="row" spacing={1}>
                <Tooltip title="Assign the selected published examination to every selected student">
                <span><Button
                  variant="contained"
                  onClick={assignExam}
                  disabled={submitting || examLoadFailed || !!studentError
                    || exams.length === 0 || students.length === 0 || studentIds.length === 0}
                >
                  {submitting ? <CircularProgress size={20} color="inherit" /> : "Assign to selected students"}
                </Button></span>
                </Tooltip>
                <Tooltip title="Reload published exams, students and groups">
                <span><Button onClick={() => {
                  setLoading(true);
                  setError("");
                  setStudentError("");
                  void loadOptions();
                }} disabled={loading || submitting}>
                  Refresh
                </Button></span>
                </Tooltip>
              </Stack>
            </Stack>
            </Box>
            <Box sx={{
                py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, border: 1, borderColor: "divider",
                borderRadius: 3, bgcolor: "background.paper", boxShadow: "0 4px 16px rgba(30,41,59,.04)",
              }}>
                <Stack spacing={2}>
                  <Box>
                    <Typography variant="h6">Assign by group</Typography>
                    <Typography variant="body2" color="text.secondary">
                      Apply the assessment to all eligible students in a managed group.
                    </Typography>
                  </Box>
                  <FormControl fullWidth>
                    <InputLabel id="candidate-group-label">Candidate group</InputLabel>
                    <Select
                      labelId="candidate-group-label"
                      value={groupId}
                      label="Candidate group"
                      onChange={(event) => setGroupId(event.target.value)}
                    >
                      {groups.map((group) => (
                        <MenuItem key={group.id} value={group.id}>
                          {group.name} ({group.memberCount} students)
                        </MenuItem>
                      ))}
                    </Select>
                  </FormControl>
                  <Stack direction="row" spacing={1}>
                    <Tooltip title="Assign this exam to eligible students in the selected group">
                    <span><Button
                      variant="contained"
                      onClick={assignGroup}
                      disabled={submitting || examLoadFailed || !!groupError || !examId || !groupId}
                    >
                      {submitting ? <CircularProgress size={20} color="inherit" /> : "Assign to group"}
                    </Button></span>
                    </Tooltip>
                    <Tooltip title="Create groups or update their student membership">
                      <Button onClick={() => setGroupDialogOpen(true)}>Manage groups</Button>
                    </Tooltip>
                  </Stack>
                </Stack>
              </Box>

              {/* Assigned Students for selected examination */}
              <Box sx={{ border: 1, borderColor: "divider", borderRadius: 3, py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, bgcolor: "background.paper" }}>
                <Stack spacing={2}>
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
                    <Box>
                      <Typography variant="h6" sx={{ fontWeight: 700 }}>
                        Assigned Students
                      </Typography>
                      <Typography variant="body2" color="text.secondary">
                        {examId
                          ? "Active students assigned to the selected examination (filtered to your university)."
                          : "Select a published examination above to view assigned students."}
                      </Typography>
                    </Box>
                    {examId && (
                      <Button variant="outlined" size="small" onClick={() => void loadAssigned(examId)} disabled={assignedLoading}>
                        Refresh list
                      </Button>
                    )}
                  </Stack>

                  {examId && (
                    <>
                      {examId && (
                        <ExamAssignmentsUnifiedToolbar
                          examId={examId}
                          search={assignedSearch}
                          onSearchChange={setAssignedSearch}
                        />
                      )}
                      <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                        <TextField
                          fullWidth
                          size="small"
                          label="Search by student name or email"
                          value={assignedSearch}
                          onChange={(e) => setAssignedSearch(e.target.value)}
                        />
                        <FormControl size="small" sx={{ minWidth: 180 }}>
                          <InputLabel id="assigned-status-filter-label">Status</InputLabel>
                          <Select
                            labelId="assigned-status-filter-label"
                            label="Status"
                            value={assignedStatusFilter}
                            onChange={(e) => setAssignedStatusFilter(e.target.value)}
                          >
                            <MenuItem value="ALL">All statuses</MenuItem>
                            <MenuItem value="ASSIGNED">Assigned</MenuItem>
                            <MenuItem value="COMPLETED">Completed</MenuItem>
                            <MenuItem value="CANCELLED">Cancelled</MenuItem>
                          </Select>
                        </FormControl>
                      </Stack>

                      {(() => {
                        const studentById = new Map(students.map((s) => [s.id, s]));
                        const q = assignedSearch.trim().toLowerCase();
                        const filtered = assignedRows
                          .filter((row) => studentById.has(row.candidateId))
                          .filter((row) => assignedStatusFilter === "ALL" || row.status === assignedStatusFilter)
                          .filter((row) => {
                            if (!q) return true;
                            const st = studentById.get(row.candidateId);
                            return Boolean(
                              st?.fullName.toLowerCase().includes(q) || st?.email.toLowerCase().includes(q),
                            );
                          });

                        if (assignedLoading) {
                          return (
                            <Box sx={{ display: "flex", justifyContent: "center", py: 3 }}>
                              <CircularProgress size={24} />
                            </Box>
                          );
                        }
                        if (filtered.length === 0) {
                          return (
                            <Alert severity="info">
                              No assigned students match the selected examination and filters.
                            </Alert>
                          );
                        }
                        return (
                          <Table size="small">
                            <TableHead>
                              <TableRow>
                                <TableCell><strong>Student Name</strong></TableCell>
                                <TableCell><strong>Email ID</strong></TableCell>
                                <TableCell><strong>Status</strong></TableCell>
                                <TableCell><strong>Max Attempts</strong></TableCell>
                                <TableCell><strong>Assigned At</strong></TableCell>
                              </TableRow>
                            </TableHead>
                            <TableBody>
                              {filtered.map((row) => {
                                const st = studentById.get(row.candidateId);
                                return (
                                  <TableRow key={row.id}>
                                    <TableCell>{st?.fullName ?? row.candidateId}</TableCell>
                                    <TableCell>{st?.email ?? "—"}</TableCell>
                                    <TableCell>
                                      <Chip
                                        size="small"
                                        label={row.status}
                                        color={row.status === "ASSIGNED" ? "primary" : row.status === "COMPLETED" ? "success" : "default"}
                                      />
                                    </TableCell>
                                    <TableCell>{row.maxAttempts}</TableCell>
                                    <TableCell>{new Date(row.assignedAt).toLocaleString()}</TableCell>
                                  </TableRow>
                                );
                              })}
                            </TableBody>
                          </Table>
                        );
                      })()}
                    </>
                  )}
                </Stack>
              </Box>
            </Stack>
          )}
        </Stack>
      </Container>

      {groupDialogOpen && (
        <Container maxWidth="lg" sx={{ mb: 3 }}>
          <Box sx={{ border: 1, borderColor: "divider", borderRadius: 3, py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, bgcolor: "background.paper" }}>
            <Typography variant="h6" sx={{ fontWeight: 700, mb: 2 }}>Manage candidate groups</Typography>
            <Stack spacing={2}>
            {groupError && <Alert severity="warning">{groupError}</Alert>}
            {error && <Alert severity="error">{error}</Alert>}
            <TextField
              label="New group name"
              value={groupName}
              onChange={(event) => setGroupName(event.target.value)}
              slotProps={{ htmlInput: { maxLength: 150 } }}
            />
            <Button onClick={() => void createGroup()} disabled={saving || !groupName.trim() || !!groupError}>
              Create group
            </Button>
            <FormControl fullWidth>
              <InputLabel id="edit-group-label">Group to manage</InputLabel>
              <Select
                labelId="edit-group-label"
                value={editingGroupId}
                label="Group to manage"
                onChange={(event) => void selectGroupForEditing(event.target.value)}
              >
                {groups.map((group) => (
                  <MenuItem key={group.id} value={group.id}>{group.name}</MenuItem>
                ))}
              </Select>
            </FormControl>
            {editingGroupId && (
              <>
                <FormControl fullWidth>
                  <InputLabel id="group-members-label">Students</InputLabel>
                  <Select
                    labelId="group-members-label"
                    multiple
                    value={groupMemberIds}
                    label="Students"
                    renderValue={(selected) =>
                      students.filter((student) => selected.includes(student.id))
                        .map((student) => student.email).join(", ")
                    }
                    onChange={(event) => setGroupMemberIds(
                      typeof event.target.value === "string"
                        ? event.target.value.split(",")
                        : event.target.value,
                    )}
                  >
                    {students.map((student) => (
                      <MenuItem key={student.id} value={student.id}>
                        <Checkbox checked={groupMemberIds.includes(student.id)} />
                        <ListItemText primary={student.fullName} secondary={student.email} />
                      </MenuItem>
                    ))}
                  </Select>
                </FormControl>
                <Button
                  variant="contained"
                  onClick={() => void saveGroupMembers()}
                  disabled={saving || !!studentError}
                >
                  {saving ? <CircularProgress size={20} /> : "Save group members"}
                </Button>
              </>
            )}
            </Stack>
            <Box sx={{ display: "flex", justifyContent: "flex-end", mt: 2 }}>
              <Button onClick={() => setGroupDialogOpen(false)}>Close</Button>
            </Box>
          </Box>
        </Container>
      )}
    </Box>
  );
}

function ExamAssignmentsUnifiedToolbar({
  examId,
  search,
  onSearchChange,
}: {
  examId: string;
  search: string;
  onSearchChange: (val: string) => void;
}) {
  const uq = useUnifiedQuery<Record<string, any>>({
    pageKey: `exam-assignments-${examId}`,
    moduleKey: "exams",
    resourceKey: "exam-assignments",
    endpointBase: `/v1/exams/${examId}/assignments`,
    exportJobBase: "/v1/exports/jobs",
    initialPageSize: 10,
    enabled: Boolean(examId),
  });

  useEffect(() => {
    if (uq.searchText !== search) {
      onSearchChange(uq.searchText);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [uq.searchText]);

  return (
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
      onRefresh={() => void uq.refresh()}
      presets={uq.presets}
      activePresetId={uq.activePresetId}
      onApplyPreset={uq.applyPreset}
      onSavePreset={uq.savePreset}
      onDeletePreset={uq.deletePreset}
      onSetDefaultPreset={uq.setDefaultPreset}
      onExport={uq.runExport}
      placeholder="Search assigned student, status, attempts..."
    />
  );
}