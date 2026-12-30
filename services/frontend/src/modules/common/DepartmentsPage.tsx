import { useCallback, useEffect, useMemo, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Alert,
  Box,
  Button,
  Checkbox,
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
import { IIMTU_NAME, iimtuDisplayName } from "../../shared/brandConfig";
import { useTenantStore } from "../../shared/tenantStore";
import PaginationBar from "./PaginationBar";
import PageGuideCard from "./PageGuideCard";
import { UnifiedFilterToolbar } from "../../shared/query/UnifiedFilterToolbar";
import { useUnifiedQuery } from "../../shared/query/useUnifiedQuery";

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

type PageRes<T> = { content: T[] };

const sectionSx = {
  py: { xs: 2.5, sm: 3.5 },
  px: { xs: 2.5, sm: 4 },
  bgcolor: "background.paper",
  border: 1,
  borderColor: "divider",
  borderRadius: 3,
  boxShadow: "0 4px 18px rgba(24,24,27,.045)",
};

export default function DepartmentsPage() {
  const role = useAuthStore((s) => s.role);
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const activeUniversityName = iimtuDisplayName(useTenantStore((s) => s.activeUniversityName));

  const navigate = useNavigate();
  const canManageDepartments =
    role === "ADMIN" ||
    role === "UNIVERSITY_ADMIN" ||
    role === "SUPER_ADMIN" ||
    role === "PLATFORM_SUPER_ADMIN" ||
    role === "MULTI_UNIVERSITY_ADMIN" ||
    role === "EXAM_CONTROLLER";

  const [departments, setDepartments] = useState<Department[]>([]);
  const [activeTab, setActiveTab] = useState<string>("all");
  const [deptFilterId, setDeptFilterId] = useState<string>("");

  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const uq = useUnifiedQuery<Department>({
    pageKey: "admin-departments",
    moduleKey: "role-management",
    resourceKey: "departments",
    endpointBase: "/v1/departments",
    initialPageSize: 10,
  });

  const loadAll = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const uniParam = activeUniversityId || undefined;
      const dRes = await api.get<PageRes<Department>>("/v1/academic/departments", {
        params: { universityId: uniParam, page: 0, size: 100 },
      });
      setDepartments(dRes.data.content ?? []);
    } catch (reason) {
      setError((reason as ApiError).message || "Departments could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, [activeUniversityId]);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  const selectedDept = useMemo(
    () => (activeTab === "all" ? null : departments.find((d) => d.id === activeTab) ?? null),
    [activeTab, departments],
  );
  const filteredDepts = useMemo(
    () => (deptFilterId ? departments.filter((d) => d.id === deptFilterId) : departments),
    [departments, deptFilterId],
  );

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
      await Promise.all([loadAll(), uq.refresh()]);
    } catch (reason) {
      setError((reason as ApiError).message || "Department status could not be updated.");
    } finally {
      setBusy(false);
    }
  };

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Stack spacing={3}>
        {/* Header Banner */}
        <Box
          sx={{
            py: { xs: 2.5, sm: 3.5 },
            px: { xs: 2.5, sm: 4 },
            borderRadius: 4,
            border: "none",
            background: "linear-gradient(135deg, #18181B 0%, #450A0A 55%, #991B1B 100%)",
            color: "#FFFFFF",
            boxShadow: "0 10px 28px rgba(24,24,27,.16)",
          }}
        >
          <Stack
            direction={{ xs: "column", sm: "row" }}
            spacing={2}
            sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}
          >
            <Box>
              <Typography variant="overline" sx={{ color: "#FDE68A", fontWeight: 700, letterSpacing: ".08em" }}>
                Administration · Organisation Structure
              </Typography>
              <Typography variant="h4" component="h1" sx={{ fontWeight: 800, color: "#FFFFFF" }}>
                {canManageDepartments ? "Department Management" : "My Departments"}
              </Typography>
              <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
                {canManageDepartments
                  ? "Create, edit, activate, and organize university academic departments."
                  : "View the departments assigned to your account."}
              </Typography>
            </Box>
            {canManageDepartments && (
              <Stack direction="row" spacing={1.25} sx={{ flexShrink: 0, flexWrap: "wrap" }}>
                <Button variant="contained" onClick={openCreateDept}>
                  + New Department
                </Button>
              </Stack>
            )}
          </Stack>
        </Box>

        <PageGuideCard
          title="How Department Management Works"
          purpose="Manage university department master data, department codes, descriptions, and active/inactive lifecycle."
          rules="Department codes must be unique within the university. Active departments appear in academic and user assignment workflows under User Management."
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
                if (id) {
                  const chosen = departments.find((d) => d.id === id);
                  if (chosen) {
                    uq.upsertQuickFilter("code", "EQUALS", chosen.code);
                  }
                } else {
                  uq.upsertQuickFilter("code", "EQUALS", "");
                }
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
              <Chip size="small" color="primary" variant="outlined" label={activeUniversityName || IIMTU_NAME} />
              <Chip size="small" label={`${departments.length} departments`} />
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

          {activeTab === "all" && (
            <Box sx={{ mb: 2.5 }}>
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
                  void loadAll();
                }}
                presets={uq.presets}
                activePresetId={uq.activePresetId}
                onApplyPreset={uq.applyPreset}
                onSavePreset={uq.savePreset}
                onDeletePreset={uq.deletePreset}
                onSetDefaultPreset={uq.setDefaultPreset}
                onExport={uq.runExport}
                placeholder="Search department name, code, email..."
              />
            </Box>
          )}

          {loading || (activeTab === "all" && uq.loading) ? (
            <Box sx={{ py: 4, display: "flex", justifyContent: "center" }}>
              <CircularProgress aria-label="Loading departments" />
            </Box>
          ) : activeTab === "all" ? (
            uq.rows.length === 0 ? (
              <Alert severity="info">
                No departments match the current search and filter criteria.
              </Alert>
            ) : (
              <>
                <Box sx={{ overflowX: "auto" }}>
                  <Table size="small">
                    <TableHead>
                      <TableRow>
                        <TableCell padding="checkbox">
                          <Checkbox
                            size="small"
                            checked={uq.rows.length > 0 && uq.rows.every((d) => uq.selectedIds.includes(d.id))}
                            onChange={() => uq.toggleSelectAllOnPage(uq.rows.map((d) => d.id))}
                            slotProps={{ input: { "aria-label": "Select all departments on page" } }}
                          />
                        </TableCell>
                        <TableCell><strong>Department Name</strong></TableCell>
                        <TableCell><strong>Code</strong></TableCell>
                        <TableCell><strong>University</strong></TableCell>
                        <TableCell><strong>Description</strong></TableCell>
                        <TableCell><strong>Status</strong></TableCell>
                        <TableCell align="right"><strong>Actions</strong></TableCell>
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {uq.rows.map((dept) => (
                        <TableRow key={dept.id} hover selected={uq.selectedIds.includes(dept.id)}>
                          <TableCell padding="checkbox">
                            <Checkbox
                              size="small"
                              checked={uq.selectedIds.includes(dept.id)}
                              onChange={() => uq.toggleSelectId(dept.id)}
                              slotProps={{ input: { "aria-label": `Select ${dept.name}` } }}
                            />
                          </TableCell>
                          <TableCell>
                            <Typography variant="body2" sx={{ fontWeight: 700 }}>{dept.name}</Typography>
                          </TableCell>
                          <TableCell><Chip size="small" variant="outlined" label={dept.code} /></TableCell>
                          <TableCell>{iimtuDisplayName(dept.universityName || activeUniversityName)}</TableCell>
                          <TableCell>
                            <Typography variant="body2" color="text.secondary">
                              {dept.description || "—"}
                            </Typography>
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
                  totalItems={uq.totalElements}
                  page={uq.page}
                  pageSize={uq.size}
                  onPageChange={uq.setPage}
                  onPageSizeChange={uq.setSize}
                  pageSizeOptions={[10, 20, 50, 100]}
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
                    {iimtuDisplayName(selectedDept.universityName)}
                    {selectedDept.description ? ` · ${selectedDept.description}` : ""}
                  </Typography>
                </Box>
                {canManageDepartments && (
                  <Stack direction="row" spacing={1}>
                    <Button size="small" variant="outlined" onClick={() => openEditDept(selectedDept)}>
                      Edit Department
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

              <Paper variant="outlined" sx={{ p: 2, bgcolor: "#FAF8F7", borderRadius: 2.5 }}>
                <Stack spacing={0.75}>
                  <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>Department Metadata</Typography>
                  <Typography variant="body2"><strong>University:</strong> {iimtuDisplayName(selectedDept.universityName)}</Typography>
                  <Typography variant="body2"><strong>Department Code:</strong> {selectedDept.code}</Typography>
                  <Typography variant="body2"><strong>Description:</strong> {selectedDept.description || "No description provided."}</Typography>
                  <Typography variant="body2"><strong>Version:</strong> v{selectedDept.version}</Typography>
                </Stack>
              </Paper>
            </Stack>
          ) : (
            <Alert severity="info">Select a department tab above to view details.</Alert>
          )}
        </Paper>
      </Stack>
    </Container>
  );
}
