import { useCallback, useEffect, useMemo, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Container,
  MenuItem,
  Paper,
  Stack,
  Tab,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Tabs,
  TextField,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useAuthStore } from "../../shared/authStore";
import { isRoleVisibleInHierarchy, roleDisplayLabel } from "../../shared/roles";
import { useTenantStore } from "../../shared/tenantStore";
import PaginationBar, { paginate } from "./PaginationBar";
import PageGuideCard from "./PageGuideCard";

type AcademicStatus = "ACTIVE" | "INACTIVE";

type Department = {
  id: string;
  universityId: string;
  universityName: string;
  code: string;
  name: string;
  description: string | null;
  status: AcademicStatus;
  version: number;
};

type UniAssignment = {
  id: string;
  userId: string;
  universityCode: string;
  universityName: string;
  status: string;
  roles: { roleCode: string }[];
};

type AuthUser = {
  id: string;
  fullName: string;
  email: string;
  role: string;
  active: boolean;
};

type PageRes<T> = { content: T[] };

const sectionSx = {
  p: { xs: 2, sm: 3 },
  bgcolor: "background.paper",
  border: 1,
  borderColor: "divider",
  borderRadius: 3,
  boxShadow: "0 4px 18px rgba(30,41,59,.045)",
};

export default function DepartmentsPage() {
  const role = useAuthStore((s) => s.role);
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const activeUniversityName = useTenantStore((s) => s.activeUniversityName);

  const navigate = useNavigate();
  const canManageDepartments =
    role === "ADMIN" ||
    role === "UNIVERSITY_ADMIN" ||
    role === "SUPER_ADMIN" ||
    role === "PLATFORM_SUPER_ADMIN" ||
    role === "MULTI_UNIVERSITY_ADMIN" ||
    role === "EXAM_CONTROLLER";

  const [departments, setDepartments] = useState<Department[]>([]);
  const [assignments, setAssignments] = useState<UniAssignment[]>([]);
  const [users, setUsers] = useState<AuthUser[]>([]);

  const [activeTab, setActiveTab] = useState<string>("all");
  const [deptFilterId, setDeptFilterId] = useState<string>("");
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(10);

  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const loadAll = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const uniParam = activeUniversityId || undefined;
      const [dRes, usersRes, assignRes] = await Promise.all([
        api.get<PageRes<Department>>("/v1/academic/departments", {
          params: { universityId: uniParam, page: 0, size: 100 },
        }),
        api.get<AuthUser[]>("/auth/admin/users")
          .catch(() => ({ data: [] as AuthUser[] })),
        uniParam
          ? api.get<UniAssignment[]>(`/v1/tenant/assignments/university/${uniParam}`).catch(() => ({ data: [] as UniAssignment[] }))
          : Promise.resolve({ data: [] as UniAssignment[] }),
      ]);
      setDepartments(dRes.data.content);
      setUsers(usersRes.data);
      setAssignments(assignRes.data);
    } catch (reason) {
      setError((reason as ApiError).message || "Departments could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, [activeUniversityId]);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  const userById = useMemo(() => new Map(users.map((u) => [u.id, u])), [users]);
  const selectedDept = useMemo(
    () => (activeTab === "all" ? null : departments.find((d) => d.id === activeTab) ?? null),
    [activeTab, departments],
  );
  const filteredDepts = useMemo(
    () => (deptFilterId ? departments.filter((d) => d.id === deptFilterId) : departments),
    [departments, deptFilterId],
  );
  const staffAssignments = useMemo(
    () =>
      assignments.filter((a) => {
        if (a.status !== "ACTIVE") return false;
        const u = userById.get(a.userId);
        const roleCodes = [
          ...a.roles.map((r) => r.roleCode),
          ...(u?.role ? [u.role] : []),
        ];
        const uniqueRoles = Array.from(new Set(roleCodes));
        return isRoleVisibleInHierarchy(role, uniqueRoles);
      }),
    [assignments, userById, role],
  );
  const assignedRoleSummary = useMemo(() => {
    const set = new Set<string>();
    for (const a of staffAssignments) {
      for (const r of a.roles) {
        if (r.roleCode !== "STUDENT") set.add(r.roleCode);
      }
    }
    return Array.from(set).sort();
  }, [staffAssignments]);

  const openCreateDept = () => {
    navigate("/admin/departments/create");
  };

  const openEditDept = (dept: Department) => {
    navigate(`/admin/departments/${dept.id}/edit`);
  };

  const toggleDeptStatus = async (dept: Department) => {
    const nextStatus: AcademicStatus = dept.status === "ACTIVE" ? "INACTIVE" : "ACTIVE";
    setBusy(true);
    setError("");
    setSuccess("");
    try {
      await api.post(`/v1/academic/departments/${dept.id}/status`, {
        version: dept.version,
        status: nextStatus,
      });
      setSuccess(`Department "${dept.name}" marked ${nextStatus}.`);
      await loadAll();
    } catch (reason) {
      setError((reason as ApiError).message || "Department status could not be updated.");
    } finally {
      setBusy(false);
    }
  };

  const openCreateUser = (_deptId = "") => {
    navigate("/admin/users/create");
  };

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Stack spacing={3}>
        {/* Header Banner */}
        <Box
          sx={{
            p: { xs: 2.5, sm: 3.5 },
            borderRadius: 4,
            border: "none",
            background: "linear-gradient(120deg, #4A235A, #5E2E73 60%, #0F766E)", color: "#FFFFFF", boxShadow: "0 12px 30px rgba(74,35,90,.18)",
          }}
        >
          <Stack
            direction={{ xs: "column", sm: "row" }}
            spacing={2}
            sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}
          >
            <Box>
              <Typography variant="overline" sx={{ color: "#E9DFF0", fontWeight: 700, letterSpacing: ".08em" }}>
                University Configuration · Organisation Workspace
              </Typography>
              <Typography variant="h4" component="h1" sx={{ fontWeight: 800, color: "#FFFFFF" }}>
                {canManageDepartments ? "Departments & Users" : "My Departments"}
              </Typography>
              <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
                {canManageDepartments
                  ? "Configure department master data, manage university users, and assign reusable RBAC roles."
                  : "View the departments assigned to your account and active role permissions."}
              </Typography>
            </Box>
            {canManageDepartments && (
              <Stack direction="row" spacing={1.25} sx={{ flexShrink: 0, flexWrap: "wrap" }}>
                <Button variant="outlined" sx={{ color: "#FFFFFF", borderColor: "rgba(255,255,255,.45)", "&:hover": { borderColor: "#FFFFFF", bgcolor: "rgba(255,255,255,.12)" } }} onClick={() => openCreateUser(selectedDept?.id || "")}>
                  + Create User
                </Button>
                <Button variant="contained" onClick={openCreateDept}>
                  + New Department
                </Button>
              </Stack>
            )}
          </Stack>
        </Box>

        <PageGuideCard
          title="How Departments & Users Work"
          purpose="Manage university department master data, view departments using tabs, create staff users, and assign department/university RBAC roles."
          rules="Only active staff users belonging to your university and below your role hierarchy are displayed (students and other universities are excluded). New departments immediately appear in all academic dropdowns."
          approvers="University Admin."
        />
        {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
        {success && <Alert severity="success" onClose={() => setSuccess("")}>{success}</Alert>}

        {/* Quick Master Data Filter Bar */}
        <Paper sx={sectionSx}>
          <Stack
            direction={{ xs: "column", sm: "row" }}
            spacing={2}
            sx={{ alignItems: { sm: "center" }, justifyContent: "space-between", mb: 2 }}
          >
            <TextField
              select
              size="small"
              label="Department Master Data"
              value={deptFilterId}
              sx={{ minWidth: 260 }}
              onChange={(e) => {
                const id = e.target.value;
                setDeptFilterId(id);
                setActiveTab(id || "all");
                setPage(0);
              }}
            >
              <MenuItem value="">All Departments ({departments.length})</MenuItem>
              {departments.map((d) => (
                <MenuItem key={d.id} value={d.id}>
                  {d.name} ({d.code})
                </MenuItem>
              ))}
            </TextField>

            <Stack direction="row" spacing={1} sx={{ flexWrap: "wrap" }}>
              {activeUniversityName && (
                <Chip size="small" color="primary" variant="outlined" label={`University: ${activeUniversityName}`} />
              )}
              <Chip size="small" label={`${departments.length} departments`} />
              <Chip size="small" label={`${staffAssignments.length} university users`} />
            </Stack>
          </Stack>

          {/* Tab-based Department Navigation */}
          <Tabs
            value={activeTab}
            onChange={(_, val) => setActiveTab(val)}
            variant="scrollable"
            scrollButtons="auto"
            sx={{ borderBottom: 1, borderColor: "divider", mb: 2.5 }}
          >
            <Tab value="all" label={`All Departments (${filteredDepts.length})`} />
            {departments.map((dept) => (
              <Tab key={dept.id} value={dept.id} label={`${dept.name} (${dept.code})`} />
            ))}
          </Tabs>

          {loading ? (
            <Box sx={{ py: 4, display: "flex", justifyContent: "center" }}>
              <CircularProgress aria-label="Loading departments" />
            </Box>
          ) : activeTab === "all" ? (
            filteredDepts.length === 0 ? (
              <Alert severity="info">
                No departments configured yet. Click <strong>+ New Department</strong> to create your first department.
              </Alert>
            ) : (
              <>
                <Box sx={{ overflowX: "auto" }}>
                  <Table size="small">
                    <TableHead>
                      <TableRow>
                        <TableCell><strong>Department Name</strong></TableCell>
                        <TableCell><strong>Code</strong></TableCell>
                        <TableCell><strong>University</strong></TableCell>
                        <TableCell><strong>Total Users</strong></TableCell>
                        <TableCell><strong>Assigned Roles</strong></TableCell>
                        <TableCell><strong>Status</strong></TableCell>
                        <TableCell align="right"><strong>Actions</strong></TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {paginate(filteredDepts, page, pageSize).map((dept) => (
                        <TableRow key={dept.id} hover>
                          <TableCell>
                            <Typography variant="body2" sx={{ fontWeight: 700 }}>{dept.name}</Typography>
                            {dept.description && (
                              <Typography variant="caption" color="text.secondary">{dept.description}</Typography>
                            )}
                          </TableCell>
                          <TableCell><Chip size="small" variant="outlined" label={dept.code} /></TableCell>
                          <TableCell>{dept.universityName || activeUniversityName || "—"}</TableCell>
                          <TableCell>{staffAssignments.length}</TableCell>
                          <TableCell>
                            <Stack direction="row" spacing={0.5} sx={{ flexWrap: "wrap", gap: 0.5 }}>
                              {assignedRoleSummary.slice(0, 3).map((r) => (
                                <Chip key={r} size="small" label={roleDisplayLabel(r)} />
                              ))}
                              {assignedRoleSummary.length === 0 && "—"}
                            </Stack>
                          </TableCell>
                          <TableCell>
                            <Chip
                              size="small"
                              color={dept.status === "ACTIVE" ? "success" : "default"}
                              label={dept.status}
                            />
                          </TableCell>
                          <TableCell align="right">
                            <Stack direction="row" spacing={0.75} sx={{ justifyContent: "flex-end" }}>
                              <Button size="small" onClick={() => setActiveTab(dept.id)}>View</Button>
                              {canManageDepartments && (
                                <>
                                  <Button size="small" onClick={() => openEditDept(dept)}>Edit</Button>
                                  <Button
                                    size="small"
                                    color={dept.status === "ACTIVE" ? "warning" : "success"}
                                    disabled={busy}
                                    onClick={() => void toggleDeptStatus(dept)}
                                  >
                                    {dept.status === "ACTIVE" ? "Deactivate" : "Activate"}
                                  </Button>
                                </>
                              )}
                            </Stack>
                          </TableCell>
                        </TableRow>
                      ))}
                    </TableBody>
                  </Table>
                </Box>
                <PaginationBar
                  totalItems={filteredDepts.length}
                  page={page}
                  pageSize={pageSize}
                  onPageChange={setPage}
                  onPageSizeChange={setPageSize}
                  pageSizeOptions={[5, 10, 20, 50]}
                />
              </>
            )
          ) : selectedDept ? (
            <Stack spacing={2.5}>
              <Stack
                direction={{ xs: "column", sm: "row" }}
                spacing={1.5}
                sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}
              >
                <Box>
                  <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                    <Typography variant="h6" sx={{ fontWeight: 700 }}>{selectedDept.name}</Typography>
                    <Chip size="small" variant="outlined" label={selectedDept.code} />
                    <Chip
                      size="small"
                      color={selectedDept.status === "ACTIVE" ? "success" : "default"}
                      label={selectedDept.status}
                    />
                  </Stack>
                  <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>
                    {selectedDept.universityName}
                    {selectedDept.description ? ` · ${selectedDept.description}` : ""}
                  </Typography>
                </Box>
                {canManageDepartments && (
                  <Stack direction="row" spacing={1}>
                    <Button size="small" variant="outlined" onClick={() => openEditDept(selectedDept)}>
                      Edit Department
                    </Button>
                    <Button size="small" variant="outlined" onClick={() => openCreateUser(selectedDept.id)}>
                      + Add User
                    </Button>
                    <Button
                      size="small"
                      color={selectedDept.status === "ACTIVE" ? "warning" : "success"}
                      variant="outlined"
                      disabled={busy}
                      onClick={() => void toggleDeptStatus(selectedDept)}
                    >
                      {selectedDept.status === "ACTIVE" ? "Deactivate" : "Activate"}
                    </Button>
                  </Stack>
                )}
              </Stack>

              <Box sx={{ borderTop: 1, borderColor: "divider", pt: 2 }}>
                <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 1.5 }}>
                  University Users & Assigned Roles ({staffAssignments.length})
                </Typography>
                {staffAssignments.length === 0 ? (
                  <Typography variant="body2" color="text.secondary">
                    No staff users assigned yet. Use <strong>+ Add User</strong> or manage assignments in Roles & RBAC.
                  </Typography>
                ) : (
                  <Table size="small">
                    <TableHead>
                      <TableRow>
                        <TableCell><strong>User Name</strong></TableCell>
                        <TableCell><strong>Email ID</strong></TableCell>
                        <TableCell><strong>Roles</strong></TableCell>
                        <TableCell><strong>Status</strong></TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {staffAssignments.map((a) => {
                        const u = userById.get(a.userId);
                        return (
                          <TableRow key={a.id} hover>
                            <TableCell>{u?.fullName || "—"}</TableCell>
                            <TableCell>{u?.email || a.userId}</TableCell>
                            <TableCell>
                              <Stack direction="row" spacing={0.5} sx={{ flexWrap: "wrap", gap: 0.5 }}>
                                {a.roles.map((r) => (
                                  <Chip key={r.roleCode} size="small" color="primary" variant="outlined" label={roleDisplayLabel(r.roleCode)} />
                                ))}
                              </Stack>
                            </TableCell>
                            <TableCell>
                              <Chip size="small" color={a.status === "ACTIVE" ? "success" : "default"} label={a.status} />
                            </TableCell>
                          </TableRow>
                        );
                      })}
                    </TableBody>
                  </Table>
                )}
              </Box>
            </Stack>
          ) : (
            <Alert severity="info">Select a department tab above to view details.</Alert>
          )}
        </Paper>
      </Stack>
    </Container>
  );
}