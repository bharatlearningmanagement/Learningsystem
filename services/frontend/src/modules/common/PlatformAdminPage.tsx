import { useEffect, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Checkbox,
  Chip,
  Container,
  Grid,
  MenuItem,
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
import { api } from "../../shared/api";
import PaginationBar from "./PaginationBar";
import PageGuideCard from "./PageGuideCard";
import SmartCodeAutocomplete from "../../shared/SmartCodeAutocomplete";
import { clearUserDirectoryCache, useUserDirectory } from "../../shared/useUserDirectory";
import { UnifiedFilterToolbar } from "../../shared/query/UnifiedFilterToolbar";
import { useUnifiedQuery } from "../../shared/query/useUnifiedQuery";

type PlatformOverview = {
  totalTenants: number;
  activeTenants: number;
  pendingTenants: number;
  suspendedTenants: number;
  totalAssignments: number;
  totalExaminations: number;
  totalStudentsEnrolled: number;
  planDistribution: Record<string, number>;
};

type TenantSummary = {
  id: string;
  tenantKey: string;
  code: string;
  name: string;
  universityType: string;
  status: string;
  planCode: string | null;
  subscriptionStatus: string | null;
  version: number;
};

type SubscriptionPlan = {
  id: string;
  code: string;
  name: string;
  maxStudents: number;
  maxAdmins: number;
  maxExams: number;
  maxConcurrentExams: number;
  storageQuotaGb: number;
  videoRecordingEnabled: boolean;
  aiProctoringEnabled: boolean;
};

type AuditLog = {
  id: string;
  actorId: string;
  universityId: string | null;
  eventType: string;
  outcome: string;
  reason: string | null;
  occurredAt: string;
};

export default function PlatformAdminPage() {
  const [tab, setTab] = useState(0);
  const [overview, setOverview] = useState<PlatformOverview | null>(null);
  const [tenants, setTenants] = useState<TenantSummary[]>([]);
  const [plans, setPlans] = useState<SubscriptionPlan[]>([]);
  const [existingDeptCodes, setExistingDeptCodes] = useState<Array<{ id: string; code: string; name: string }>>([]);
  const { users: existingUsers } = useUserDirectory();
  const [error, setError] = useState<string | null>(null);

  const tenantsUq = useUnifiedQuery<TenantSummary>({
    pageKey: "platform-tenants",
    moduleKey: "platform",
    resourceKey: "platform-tenants",
    endpointBase: "/v1/platform/tenants",
    exportJobBase: "/v1/exports/jobs",
    initialPageSize: 10,
    enabled: tab === 0,
  });
  const auditsUq = useUnifiedQuery<AuditLog>({
    pageKey: "platform-audit-logs",
    moduleKey: "platform",
    resourceKey: "platform-audit-logs",
    endpointBase: "/v1/platform/audit-logs",
    exportJobBase: "/v1/exports/jobs",
    initialPageSize: 10,
    enabled: tab === 2,
  });
  const [success, setSuccess] = useState<string | null>(null);
  const [openCreate, setOpenCreate] = useState(false);
  const [openDeptCreate, setOpenDeptCreate] = useState(false);
  const [openUserCreate, setOpenUserCreate] = useState(false);
  const [form, setForm] = useState({
    code: "",
    name: "",
    universityType: "PUBLIC",
    planCode: "FREE_TRIAL",
    activateImmediately: true,
    email: "",
  });
  const [deptForm, setDeptForm] = useState({
    universityId: "",
    code: "",
    name: "",
    description: "",
  });
  const [userForm, setUserForm] = useState({
    fullName: "",
    email: "",
    password: "",
    role: "UNIVERSITY_ADMIN",
    universityId: "",
  });

  const loadAll = async () => {
    setError(null);
    try {
      const [ov, ts, ps] = await Promise.all([
        api.get<PlatformOverview>("/v1/platform/overview"),
        api.get<TenantSummary[]>("/v1/platform/tenants"),
        api.get<SubscriptionPlan[]>("/v1/platform/subscription-plans"),
      ]);
      setOverview(ov.data);
      setTenants(ts.data);
      setPlans(ps.data);
      void tenantsUq.refresh();
      void auditsUq.refresh();
    } catch (e: unknown) {
      setError((e as { message?: string })?.message ?? "Failed to load platform data");
    }
  };

  useEffect(() => {
    void loadAll();
  }, []);

  const handleRegister = async () => {
    try {
      await api.post("/v1/platform/tenants", form);
      setOpenCreate(false);
      setForm({ code: "", name: "", universityType: "PUBLIC", planCode: "FREE_TRIAL", activateImmediately: true, email: "" });
      await loadAll();
    } catch (e: unknown) {
      setError((e as { message?: string })?.message ?? "Failed to register tenant");
    }
  };

  const transitionStatus = async (tenant: TenantSummary, status: string) => {
    try {
      await api.post(`/v1/platform/tenants/${tenant.id}/status`, {
        status,
        reason: `Transitioned to ${status} by Platform Admin`,
        version: tenant.version,
      });
      await loadAll();
    } catch (e: unknown) {
      setError((e as { message?: string })?.message ?? "Failed to update tenant status");
    }
  };

  const handleCreateDept = async () => {
    if (!deptForm.universityId || !deptForm.code.trim() || !deptForm.name.trim()) {
      setError("Select a university and enter both department code and name.");
      return;
    }
    setError(null);
    setSuccess(null);
    try {
      await api.post("/v1/academic/departments", {
        universityId: deptForm.universityId,
        code: deptForm.code.trim().toUpperCase(),
        name: deptForm.name.trim(),
        description: deptForm.description.trim() || null,
      });
      setOpenDeptCreate(false);
      setDeptForm({ universityId: "", code: "", name: "", description: "" });
      setSuccess("Department created and available in Department Master Data dropdowns.");
      await loadAll();
    } catch (e: unknown) {
      setError((e as { message?: string })?.message ?? "Failed to create department");
    }
  };

  const handleCreateUser = async () => {
    const emailNorm = userForm.email.trim().toLowerCase();
    if (!userForm.fullName.trim() || !emailNorm || userForm.password.length < 8) {
      setError("Enter full name, valid email, and a password of at least 8 characters.");
      return;
    }
    const existingMatch = existingUsers.find((u) => (u.email ?? "").trim().toLowerCase() === emailNorm);
    if (existingMatch) {
      setError(`A user with email "${emailNorm}" already exists${existingMatch.fullName ? ` (${existingMatch.fullName})` : ""}.`);
      return;
    }
    setError(null);
    setSuccess(null);
    try {
      await api.post("/auth/admin/users", {
        fullName: userForm.fullName.trim(),
        email: emailNorm,
        password: userForm.password,
        role: userForm.role,
      });
      if (userForm.universityId) {
        const [usersRes, rolesRes] = await Promise.all([
          api.get<{ id: string; email: string }[]>("/auth/admin/users"),
          api.get<{ id: string; code: string }[]>("/v1/tenant/roles", {
            params: { universityId: userForm.universityId },
          }),
        ]);
        const created = usersRes.data.find((u) => u.email.toLowerCase() === emailNorm);
        const roleMatch = rolesRes.data.find((r) => r.code === userForm.role);
        if (created) {
          await api.post("/v1/tenant/assignments", {
            userId: created.id,
            universityId: userForm.universityId,
            isDefault: true,
            initialRoleId: roleMatch?.id ?? null,
            scopeType: "UNIVERSITY",
            scopeRefId: null,
            reason: "Provisioned via Platform Administration",
          });
        }
      }
      setOpenUserCreate(false);
      setUserForm({ fullName: "", email: "", password: "", role: "UNIVERSITY_ADMIN", universityId: "" });
      clearUserDirectoryCache();
      setSuccess(`User "${emailNorm}" created${userForm.universityId ? " and assigned to the selected university" : ""} with role ${userForm.role}.`);
      await loadAll();
    } catch (e: unknown) {
      setError((e as { message?: string })?.message ?? "Failed to create user");
    }
  };

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Stack direction={{ xs: "column", sm: "row" }} spacing={2} sx={{ justifyContent: "space-between", alignItems: { sm: "center" }, mb: 3 }}>
        <Box>
          <Typography variant="h4" sx={{ fontWeight: 700 }}>Platform Administration</Typography>
          <Typography variant="body2" color="text.secondary">
            Manage multi-tenant universities, departments, University Admins, SaaS subscriptions, and platform security audit logs.
          </Typography>
        </Box>
        <Stack direction="row" spacing={1} sx={{ flexWrap: "wrap", flexShrink: 0 }}>
          <Button variant="outlined" onClick={() => setOpenDeptCreate(true)}>+ Create Department</Button>
          <Button variant="outlined" onClick={() => setOpenUserCreate(true)}>+ Create User / Admin</Button>
          <Button variant="contained" onClick={() => setOpenCreate(true)}>Register University</Button>
        </Stack>
      </Stack>

      {error && <Alert severity="error" onClose={() => setError(null)} sx={{ mb: 2 }}>{error}</Alert>}
      {success && <Alert severity="success" onClose={() => setSuccess(null)} sx={{ mb: 2 }}>{success}</Alert>}

      <Box sx={{ mb: 2 }}>
        <PageGuideCard
          title="How Platform Administration Works"
          purpose="Register and activate/suspend university tenants, assign subscription plans, provision departments, create University Admins, and review platform security audit logs."
          rules="Restricted strictly to Platform administration. Each university's academic data remains isolated by tenant ID."
        />
      </Box>

      {overview && (
        <Grid container spacing={2} sx={{ mb: 3 }}>
          {[
            { label: "Total Universities", value: overview.totalTenants },
            { label: "Active Tenants", value: overview.activeTenants },
            { label: "Pending", value: overview.pendingTenants },
            { label: "Suspended", value: overview.suspendedTenants },
            { label: "Active Memberships", value: overview.totalAssignments },
            { label: "Examinations", value: overview.totalExaminations },
          ].map((stat) => (
            <Grid size={{ xs: 6, sm: 4, md: 2 }} key={stat.label}>
              <Card variant="outlined">
                <CardContent>
                  <Typography variant="caption" color="text.secondary">{stat.label}</Typography>
                  <Typography variant="h5" sx={{ fontWeight: 700 }}>{stat.value}</Typography>
                </CardContent>
              </Card>
            </Grid>
          ))}
        </Grid>
      )}

      <Tabs value={tab} onChange={(_, v) => setTab(v)} sx={{ mb: 2 }}>
        <Tab label="Universities" />
        <Tab label="Subscription Plans" />
        <Tab label="Security Audit Logs" />
      </Tabs>

      {tab === 0 && (
        <Stack spacing={2}>
          <UnifiedFilterToolbar
            metadata={tenantsUq.metadata}
            searchInput={tenantsUq.searchInput}
            onSearchInputChange={tenantsUq.setSearchInput}
            onSearchSubmit={tenantsUq.submitSearchNow}
            filters={tenantsUq.filters}
            combinator={tenantsUq.combinator}
            onApplyFilters={tenantsUq.applyFilters}
            dateRange={tenantsUq.dateRange}
            onApplyDateRange={tenantsUq.applyDateRange}
            sort={tenantsUq.sort}
            onApplySort={tenantsUq.applySort}
            totalElements={tenantsUq.totalElements}
            selectedCount={tenantsUq.selectedIds.length}
            loading={tenantsUq.loading}
            exporting={tenantsUq.exporting}
            error={tenantsUq.error}
            notice={tenantsUq.notice}
            onDismissError={() => tenantsUq.setError("")}
            onDismissNotice={() => tenantsUq.setNotice("")}
            onClearAll={tenantsUq.clearAll}
            onRefresh={() => void tenantsUq.refresh()}
            presets={tenantsUq.presets}
            activePresetId={tenantsUq.activePresetId}
            onApplyPreset={tenantsUq.applyPreset}
            onSavePreset={tenantsUq.savePreset}
            onDeletePreset={tenantsUq.deletePreset}
            onSetDefaultPreset={tenantsUq.setDefaultPreset}
            onExport={tenantsUq.runExport}
            placeholder="Search university name, code, tenant key..."
          />
          <Card variant="outlined" sx={{ borderRadius: 3, px: { xs: 1.5, sm: 2.5 }, pt: 1 }}>
            <Table size="small">
              <TableHead>
                <TableRow>
                  <TableCell padding="checkbox">
                    <Checkbox
                      size="small"
                      checked={tenantsUq.rows.length > 0 && tenantsUq.rows.every((t) => tenantsUq.selectedIds.includes(t.id))}
                      onChange={() => tenantsUq.toggleSelectAllOnPage(tenantsUq.rows.map((t) => t.id))}
                    />
                  </TableCell>
                  <TableCell>University</TableCell>
                  <TableCell>Code / Tenant Key</TableCell>
                  <TableCell>Plan</TableCell>
                  <TableCell>Status</TableCell>
                  <TableCell align="right">Actions</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {tenantsUq.rows.map((t) => (
                  <TableRow key={t.id} hover selected={tenantsUq.selectedIds.includes(t.id)}>
                    <TableCell padding="checkbox">
                      <Checkbox size="small" checked={tenantsUq.selectedIds.includes(t.id)} onChange={() => tenantsUq.toggleSelectId(t.id)} />
                    </TableCell>
                    <TableCell>
                      <Typography sx={{ fontWeight: 600 }}>{t.name}</Typography>
                      <Typography variant="caption" color="text.secondary">{t.universityType}</Typography>
                    </TableCell>
                    <TableCell>
                      <Typography variant="body2">{t.code}</Typography>
                      <Typography variant="caption" color="text.secondary">{t.tenantKey}</Typography>
                    </TableCell>
                    <TableCell>{t.planCode ?? "—"}</TableCell>
                    <TableCell>
                      <Chip
                        size="small"
                        label={t.status}
                        color={t.status === "ACTIVE" ? "success" : t.status === "SUSPENDED" ? "warning" : "default"}
                      />
                    </TableCell>
                    <TableCell align="right">
                      <Stack direction="row" spacing={1} sx={{ justifyContent: "flex-end" }}>
                        {t.status !== "ACTIVE" && (
                          <Button size="small" variant="outlined" onClick={() => void transitionStatus(t, "ACTIVE")}>
                            Activate
                          </Button>
                        )}
                        {t.status === "ACTIVE" && (
                          <Button size="small" color="warning" variant="outlined" onClick={() => void transitionStatus(t, "SUSPENDED")}>
                            Suspend
                          </Button>
                        )}
                      </Stack>
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
            <Box sx={{ px: 2, pb: 1.5 }}>
              <PaginationBar
                totalItems={tenantsUq.totalElements}
                page={tenantsUq.page}
                pageSize={tenantsUq.size}
                onPageChange={tenantsUq.setPage}
                onPageSizeChange={tenantsUq.setSize}
                pageSizeOptions={[10, 20, 50, 100]}
              />
            </Box>
          </Card>
        </Stack>
      )}

      {tab === 1 && (
        <Grid container spacing={2}>
          {plans.map((p) => (
            <Grid size={{ xs: 12, sm: 6, md: 3 }} key={p.id}>
              <Card variant="outlined">
                <CardContent>
                  <Typography variant="h6" sx={{ fontWeight: 700 }}>{p.name}</Typography>
                  <Typography variant="caption" color="text.secondary">{p.code}</Typography>
                  <Stack spacing={0.5} sx={{ mt: 1.5 }}>
                    <Typography variant="body2">Students: {p.maxStudents.toLocaleString()}</Typography>
                    <Typography variant="body2">Admins: {p.maxAdmins}</Typography>
                    <Typography variant="body2">Exams: {p.maxExams}</Typography>
                    <Typography variant="body2">Concurrent: {p.maxConcurrentExams}</Typography>
                    <Typography variant="body2">Storage: {p.storageQuotaGb} GB</Typography>
                    <Stack direction="row" spacing={1} sx={{ mt: 1 }}>
                      <Chip size="small" label={p.videoRecordingEnabled ? "Recording" : "No Recording"} variant="outlined" />
                      <Chip size="small" label={p.aiProctoringEnabled ? "AI Proctoring" : "Standard"} variant="outlined" />
                    </Stack>
                  </Stack>
                </CardContent>
              </Card>
            </Grid>
          ))}
        </Grid>
      )}

      {tab === 2 && (
        <Stack spacing={2}>
          <UnifiedFilterToolbar
            metadata={auditsUq.metadata}
            searchInput={auditsUq.searchInput}
            onSearchInputChange={auditsUq.setSearchInput}
            onSearchSubmit={auditsUq.submitSearchNow}
            filters={auditsUq.filters}
            combinator={auditsUq.combinator}
            onApplyFilters={auditsUq.applyFilters}
            dateRange={auditsUq.dateRange}
            onApplyDateRange={auditsUq.applyDateRange}
            sort={auditsUq.sort}
            onApplySort={auditsUq.applySort}
            totalElements={auditsUq.totalElements}
            selectedCount={auditsUq.selectedIds.length}
            loading={auditsUq.loading}
            exporting={auditsUq.exporting}
            error={auditsUq.error}
            notice={auditsUq.notice}
            onDismissError={() => auditsUq.setError("")}
            onDismissNotice={() => auditsUq.setNotice("")}
            onClearAll={auditsUq.clearAll}
            onRefresh={() => void auditsUq.refresh()}
            presets={auditsUq.presets}
            activePresetId={auditsUq.activePresetId}
            onApplyPreset={auditsUq.applyPreset}
            onSavePreset={auditsUq.savePreset}
            onDeletePreset={auditsUq.deletePreset}
            onSetDefaultPreset={auditsUq.setDefaultPreset}
            onExport={auditsUq.runExport}
            placeholder="Search event type, outcome, reason..."
          />
          <Card variant="outlined" sx={{ borderRadius: 3, px: { xs: 1.5, sm: 2.5 }, pt: 1 }}>
            <Table size="small">
              <TableHead>
                <TableRow>
                  <TableCell padding="checkbox">
                    <Checkbox
                      size="small"
                      checked={auditsUq.rows.length > 0 && auditsUq.rows.every((a) => auditsUq.selectedIds.includes(a.id))}
                      onChange={() => auditsUq.toggleSelectAllOnPage(auditsUq.rows.map((a) => a.id))}
                    />
                  </TableCell>
                  <TableCell>Time</TableCell>
                  <TableCell>Event</TableCell>
                  <TableCell>Outcome</TableCell>
                  <TableCell>Reason</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {auditsUq.rows.map((a) => (
                  <TableRow key={a.id} hover selected={auditsUq.selectedIds.includes(a.id)}>
                    <TableCell padding="checkbox">
                      <Checkbox size="small" checked={auditsUq.selectedIds.includes(a.id)} onChange={() => auditsUq.toggleSelectId(a.id)} />
                    </TableCell>
                    <TableCell>{new Date(a.occurredAt).toLocaleString()}</TableCell>
                    <TableCell>{a.eventType}</TableCell>
                    <TableCell>
                      <Chip size="small" label={a.outcome} color={a.outcome === "DENIED" ? "error" : "success"} />
                    </TableCell>
                    <TableCell>{a.reason ?? "—"}</TableCell>
                  </TableRow>
                ))}
                {auditsUq.rows.length === 0 && !auditsUq.loading && (
                  <TableRow><TableCell colSpan={5} align="center">No security audit events match the current filter.</TableCell></TableRow>
                )}
              </TableBody>
            </Table>
            <Box sx={{ px: 2, pb: 1.5 }}>
              <PaginationBar
                totalItems={auditsUq.totalElements}
                page={auditsUq.page}
                pageSize={auditsUq.size}
                onPageChange={auditsUq.setPage}
                onPageSizeChange={auditsUq.setSize}
                pageSizeOptions={[10, 20, 50, 100]}
              />
            </Box>
          </Card>
        </Stack>
      )}

      {openCreate && (
        <Card variant="outlined" sx={{ mt: 3, borderRadius: 3 }}>
          <CardContent sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 } }}>
            <Typography variant="h6" sx={{ fontWeight: 700, mb: 2 }}>Register New University Tenant</Typography>
            <Stack spacing={2}>
              <SmartCodeAutocomplete
                label="University Code"
                placeholder="e.g. IIMTU"
                value={form.code}
                maxLength={30}
                required
                options={tenants.map((t) => ({ id: t.id, code: t.code, name: t.name }))}
                onChange={(nextCode) => setForm({ ...form, code: nextCode })}
              />
              <TextField label="University Name" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} required />
              <TextField label="Contact Email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} />
              <TextField select label="Type" value={form.universityType} onChange={(e) => setForm({ ...form, universityType: e.target.value })}>
                {["PUBLIC", "PRIVATE", "DEEMED", "CENTRAL", "STATE", "AUTONOMOUS", "OPEN"].map((type) => (
                  <MenuItem key={type} value={type}>{type}</MenuItem>
                ))}
              </TextField>
              <TextField select label="Initial Plan" value={form.planCode} onChange={(e) => setForm({ ...form, planCode: e.target.value })}>
                {["FREE_TRIAL", "BASIC", "PROFESSIONAL", "ENTERPRISE"].map((code) => (
                  <MenuItem key={code} value={code}>{code}</MenuItem>
                ))}
              </TextField>
              <Box sx={{ display: "flex", justifyContent: "flex-end", gap: 1.5 }}>
                <Button onClick={() => setOpenCreate(false)}>Cancel</Button>
                <Button variant="contained" onClick={() => void handleRegister()}>Register</Button>
              </Box>
            </Stack>
          </CardContent>
        </Card>
      )}

      {openDeptCreate && (
        <Card variant="outlined" sx={{ mt: 3 }}>
          <CardContent>
            <Typography variant="h6" sx={{ fontWeight: 700, mb: 2 }}>Create Department</Typography>
            <Stack spacing={2}>
              <TextField select fullWidth label="University *" value={deptForm.universityId}
                onChange={(e) => {
                  const uniId = e.target.value;
                  setDeptForm({ ...deptForm, universityId: uniId });
                  if (uniId) {
                    api.get<{ content?: Array<{ id: string; code: string; name: string }> } | Array<{ id: string; code: string; name: string }>>(
                      "/v1/role-management/departments",
                      { params: { universityId: uniId, page: 0, size: 100 } },
                    )
                      .then(({ data }) => setExistingDeptCodes(Array.isArray(data) ? data : data?.content ?? []))
                      .catch(() => setExistingDeptCodes([]));
                  } else {
                    setExistingDeptCodes([]);
                  }
                }}>
                {tenants.map((t) => (
                  <MenuItem key={t.id} value={t.id}>{t.name} ({t.code})</MenuItem>
                ))}
              </TextField>
              <SmartCodeAutocomplete
                label="Department Code"
                placeholder="e.g. CSE, ECE"
                value={deptForm.code}
                maxLength={20}
                required
                options={existingDeptCodes}
                onChange={(nextCode) => setDeptForm({ ...deptForm, code: nextCode })}
              />
              <TextField fullWidth required label="Department Name" placeholder="e.g. Computer Science & Engineering"
                value={deptForm.name} onChange={(e) => setDeptForm({ ...deptForm, name: e.target.value })} />
              <TextField fullWidth multiline minRows={2} label="Description (optional)"
                value={deptForm.description} onChange={(e) => setDeptForm({ ...deptForm, description: e.target.value })} />
              <Box sx={{ display: "flex", justifyContent: "flex-end", gap: 1.5 }}>
                <Button onClick={() => setOpenDeptCreate(false)}>Cancel</Button>
                <Button variant="contained" onClick={() => void handleCreateDept()}>Create Department</Button>
              </Box>
            </Stack>
          </CardContent>
        </Card>
      )}

      {openUserCreate && (
        <Card variant="outlined" sx={{ mt: 3 }}>
          <CardContent>
            <Typography variant="h6" sx={{ fontWeight: 700, mb: 2 }}>Create User / Assign University Admin</Typography>
            <Stack spacing={2}>
              <TextField select fullWidth label="University" value={userForm.universityId}
                onChange={(e) => setUserForm({ ...userForm, universityId: e.target.value })}>
                <MenuItem value="">Global / Platform</MenuItem>
                {tenants.map((t) => (
                  <MenuItem key={t.id} value={t.id}>{t.name} ({t.code})</MenuItem>
                ))}
              </TextField>
              <TextField fullWidth required label="Full Name"
                value={userForm.fullName} onChange={(e) => setUserForm({ ...userForm, fullName: e.target.value })} />
              {(() => {
                const emailNorm = userForm.email.trim().toLowerCase();
                const emailDup = emailNorm.includes("@")
                  ? existingUsers.find((u) => (u.email ?? "").trim().toLowerCase() === emailNorm)
                  : undefined;
                return (
                  <TextField
                    fullWidth
                    required
                    type="email"
                    label="Email ID"
                    value={userForm.email}
                    onChange={(e) => setUserForm({ ...userForm, email: e.target.value })}
                    error={Boolean(emailDup)}
                    helperText={
                      emailDup
                        ? `Email already exists (${emailDup.fullName || emailDup.email}${emailDup.role ? ` · ${emailDup.role}` : ""})`
                        : emailNorm.includes("@")
                          ? "Email is available"
                          : "Checked against existing platform users"
                    }
                  />
                );
              })()}
              <TextField fullWidth required type="password" label="Password (min 8 chars)"
                value={userForm.password} onChange={(e) => setUserForm({ ...userForm, password: e.target.value })} />
              <TextField select fullWidth label="Role (Master Data)" value={userForm.role}
                onChange={(e) => setUserForm({ ...userForm, role: e.target.value })}>
                {["UNIVERSITY_ADMIN", "MULTI_UNIVERSITY_ADMIN", "DEPARTMENT_ADMIN", "EXAM_CONTROLLER", "EXAMINER", "PROCTOR", "STUDENT"].map((r) => (
                  <MenuItem key={r} value={r}>{r}</MenuItem>
                ))}
              </TextField>
              <Box sx={{ display: "flex", justifyContent: "flex-end", gap: 1.5 }}>
                <Button onClick={() => setOpenUserCreate(false)}>Cancel</Button>
                <Button variant="contained" onClick={() => void handleCreateUser()}>Create User</Button>
              </Box>
            </Stack>
          </CardContent>
        </Card>
      )}
    </Container>
  );
}
