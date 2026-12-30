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
  InputAdornment,
  MenuItem,
  Paper,
  Stack,
  Tab,
  Tabs,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useAuthStore } from "../../shared/authStore";
import { IIMTU_NAME, iimtuDisplayName } from "../../shared/brandConfig";
import { isRoleVisibleInHierarchy, roleDisplayLabel } from "../../shared/roles";
import { useTenantStore } from "../../shared/tenantStore";
import PaginationBar, { paginate } from "./PaginationBar";
import PageGuideCard from "./PageGuideCard";
import { UnifiedFilterToolbar } from "../../shared/query/UnifiedFilterToolbar";
import { useUnifiedQuery } from "../../shared/query/useUnifiedQuery";

type AuthUser = {
  id: string;
  fullName: string;
  email: string;
  role: string;
  active: boolean;
};

type RoleUserProfile = {
  id: string;
  authUserId: string | null;
  firstName?: string | null;
  lastName?: string | null;
  displayName?: string | null;
  officialEmail?: string | null;
};

type UniAssignment = {
  id: string;
  userId: string;
  universityCode: string;
  universityName: string;
  status: string;
  roles: { roleCode: string }[];
};

const sectionSx = {
  py: { xs: 2.5, sm: 3.5 },
  px: { xs: 2.5, sm: 4 },
  bgcolor: "background.paper",
  border: 1,
  borderColor: "divider",
  borderRadius: 3,
  boxShadow: "0 4px 18px rgba(24,24,27,.045)",
};

export default function UserManagementPage() {
  const navigate = useNavigate();
  const role = useAuthStore((s) => s.role);
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const activeUniversityName = iimtuDisplayName(useTenantStore((s) => s.activeUniversityName));

  const canCreateUsers =
    role === "ADMIN" ||
    role === "UNIVERSITY_ADMIN" ||
    role === "SUPER_ADMIN" ||
    role === "PLATFORM_SUPER_ADMIN" ||
    role === "MULTI_UNIVERSITY_ADMIN";

  const [tab, setTab] = useState<"assignments" | "profiles">("assignments");
  const [users, setUsers] = useState<AuthUser[]>([]);
  const [profiles, setProfiles] = useState<RoleUserProfile[]>([]);
  const [assignments, setAssignments] = useState<UniAssignment[]>([]);
  const [directoryWarning, setDirectoryWarning] = useState("");
  const [search, setSearch] = useState("");
  const [roleFilter, setRoleFilter] = useState("ALL");
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(10);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const profileUq = useUnifiedQuery<Record<string, any>>({
    pageKey: "admin-user-profiles",
    moduleKey: "role-management",
    resourceKey: "users",
    endpointBase: "/v1/users",
    initialPageSize: 10,
    enabled: tab === "profiles",
  });

  const loadUsers = useCallback(async () => {
    setLoading(true);
    setError("");
    setDirectoryWarning("");
    try {
      const [usersResult, profilesResult, assignRes] = await Promise.all([
        api.get<AuthUser[]>("/auth/admin/users")
          .then((res) => ({ ok: true as const, data: res.data ?? [] }))
          .catch((err: ApiError) => ({ ok: false as const, message: err.message || "Auth user directory failed" })),
        api.get<RoleUserProfile[]>("/v1/users", {
          params: activeUniversityId ? { universityId: activeUniversityId } : undefined,
        }).catch(() => ({ data: [] as RoleUserProfile[] })),
        activeUniversityId
          ? api.get<UniAssignment[]>(`/v1/tenant/assignments/university/${activeUniversityId}`)
              .catch(() => ({ data: [] as UniAssignment[] }))
          : Promise.resolve({ data: [] as UniAssignment[] }),
      ]);
      if (usersResult.ok) {
        setUsers(usersResult.data);
      } else {
        setUsers([]);
        setDirectoryWarning(
          `Unable to load user names and email addresses from Auth Service (${usersResult.message}). Restart auth-service after updating it.`
        );
      }
      setProfiles(profilesResult.data ?? []);
      setAssignments(assignRes.data ?? []);
    } catch (reason) {
      setError((reason as ApiError).message || "Users could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, [activeUniversityId]);

  useEffect(() => {
    void loadUsers();
  }, [loadUsers]);

  const userById = useMemo(() => new Map(users.map((u) => [u.id, u])), [users]);
  const profileByAuthId = useMemo(() => {
    const map = new Map<string, RoleUserProfile>();
    for (const p of profiles) {
      if (p.authUserId) map.set(p.authUserId, p);
    }
    return map;
  }, [profiles]);

  const isCiphertext = (val?: string | null): boolean => {
    if (!val) return false;
    const trimmed = val.trim();
    if (trimmed.startsWith("v1:")) return true;
    return trimmed.length >= 28 && !trimmed.includes(" ") && !trimmed.includes("@") && /^[A-Za-z0-9+/]+=*$/.test(trimmed);
  };

  const staffRows = useMemo(() => {
    return assignments
      .filter((a) => a.status === "ACTIVE")
      .map((a) => {
        const u = userById.get(a.userId);
        const prof = profileByAuthId.get(a.userId);
        const profileName = prof
          ? (prof.displayName || `${prof.firstName ?? ""} ${prof.lastName ?? ""}`.trim())
          : "";
        const rawAuthName = u?.fullName?.trim() || "";
        const rawAuthEmail = u?.email?.trim() || "";
        const cleanName = (!isCiphertext(rawAuthName) ? rawAuthName : "") || profileName;
        const cleanEmail = (!isCiphertext(rawAuthEmail) ? rawAuthEmail : "") || prof?.officialEmail?.trim() || "";
        const roleCodes = Array.from(
          new Set([
            ...a.roles.map((r) => r.roleCode),
            ...(u?.role ? [u.role] : []),
          ])
        );
        return {
          assignmentId: a.id,
          userId: a.userId,
          fullName: cleanName || (rawAuthName ? "Legacy Encrypted Account" : "—"),
          email: cleanEmail,
          authRole: u?.role || roleCodes[0] || "—",
          tenantRoles: a.roles.map((r) => r.roleCode),
          roleCodes,
          status: a.status,
        };
      })
      .filter((row) => isRoleVisibleInHierarchy(role, row.roleCodes))
      .sort((a, b) => {
        const aHas = a.email ? 0 : 1;
        const bHas = b.email ? 0 : 1;
        if (aHas !== bHas) return aHas - bHas;
        return a.fullName.localeCompare(b.fullName);
      });
  }, [assignments, userById, profileByAuthId, role]);

  const availableRoleFilters = useMemo(() => {
    const set = new Set<string>();
    for (const row of staffRows) {
      for (const rc of row.roleCodes) {
        if (rc !== "STUDENT") set.add(rc);
      }
    }
    return Array.from(set).sort();
  }, [staffRows]);

  const filteredRows = useMemo(() => {
    const q = search.trim().toLowerCase();
    return staffRows.filter((row) => {
      if (roleFilter !== "ALL" && !row.roleCodes.includes(roleFilter)) return false;
      if (!q) return true;
      return (
        row.fullName.toLowerCase().includes(q) ||
        row.email.toLowerCase().includes(q) ||
        row.userId.toLowerCase().includes(q) ||
        row.roleCodes.some((r) => r.toLowerCase().includes(q))
      );
    });
  }, [staffRows, roleFilter, search]);

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Stack spacing={3}>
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
                Administration · User Governance
              </Typography>
              <Typography variant="h4" component="h1" sx={{ fontWeight: 800, color: "#FFFFFF" }}>
                User Management
              </Typography>
              <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
                View university staff accounts, review assigned roles, and onboard new staff users.
              </Typography>
            </Box>
            <Stack direction="row" spacing={1.25} sx={{ flexShrink: 0, flexWrap: "wrap" }}>
              {canCreateUsers && (
                <Button variant="contained" onClick={() => navigate("/admin/users/create")}>
                  + Create User
                </Button>
              )}
            </Stack>
          </Stack>
        </Box>

        <PageGuideCard
          title="How User Management Works"
          purpose="Onboard university staff users, review active user accounts, and check role assignments within your university."
          rules="Only active staff users within your university and below your role hierarchy are listed. Use Roles & RBAC to configure custom permission sets."
          approvers="University Admin / Platform Super Admin."
        />

        {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
        {directoryWarning && <Alert severity="warning" onClose={() => setDirectoryWarning("")}>{directoryWarning}</Alert>}

        <Paper sx={sectionSx}>
          <Tabs
            value={tab}
            onChange={(_, v) => setTab(v)}
            sx={{ borderBottom: 1, borderColor: "divider", mb: 2.5 }}
          >
            <Tab value="assignments" label={`Auth & Role Assignments (${staffRows.length})`} />
            <Tab value="profiles" label={`User Profiles Directory (${profileUq.totalElements})`} />
          </Tabs>

          {tab === "profiles" ? (
            <Stack spacing={2}>
              <UnifiedFilterToolbar
                metadata={profileUq.metadata}
                searchInput={profileUq.searchInput}
                onSearchInputChange={profileUq.setSearchInput}
                onSearchSubmit={profileUq.submitSearchNow}
                filters={profileUq.filters}
                combinator={profileUq.combinator}
                onApplyFilters={profileUq.applyFilters}
                dateRange={profileUq.dateRange}
                onApplyDateRange={profileUq.applyDateRange}
                sort={profileUq.sort}
                onApplySort={profileUq.applySort}
                totalElements={profileUq.totalElements}
                selectedCount={profileUq.selectedIds.length}
                loading={profileUq.loading}
                exporting={profileUq.exporting}
                error={profileUq.error}
                notice={profileUq.notice}
                onDismissError={() => profileUq.setError("")}
                onDismissNotice={() => profileUq.setNotice("")}
                onClearAll={profileUq.clearAll}
                onRefresh={() => void profileUq.refresh()}
                presets={profileUq.presets}
                activePresetId={profileUq.activePresetId}
                onApplyPreset={profileUq.applyPreset}
                onSavePreset={profileUq.savePreset}
                onDeletePreset={profileUq.deletePreset}
                onSetDefaultPreset={profileUq.setDefaultPreset}
                onExport={profileUq.runExport}
                placeholder="Search username, full name, email, employee ID..."
              />
              {profileUq.loading ? (
                <Box sx={{ py: 4, display: "flex", justifyContent: "center" }}>
                  <CircularProgress aria-label="Loading user profiles" />
                </Box>
              ) : profileUq.rows.length === 0 ? (
                <Alert severity="info">No user profiles match the current search and filter criteria.</Alert>
              ) : (
                <>
                  <Box sx={{ overflowX: "auto" }}>
                    <Table size="small">
                      <TableHead>
                        <TableRow>
                          <TableCell padding="checkbox">
                            <Checkbox
                              size="small"
                              checked={profileUq.rows.length > 0 && profileUq.rows.every((r) => profileUq.selectedIds.includes(String(r.id)))}
                              onChange={() => profileUq.toggleSelectAllOnPage(profileUq.rows.map((r) => String(r.id)))}
                              slotProps={{ input: { "aria-label": "Select all profiles on page" } }}
                            />
                          </TableCell>
                          <TableCell><strong>Full Name</strong></TableCell>
                          <TableCell><strong>Username</strong></TableCell>
                          <TableCell><strong>Email ID</strong></TableCell>
                          <TableCell><strong>Department</strong></TableCell>
                          <TableCell><strong>Role</strong></TableCell>
                          <TableCell><strong>Status</strong></TableCell>
                        </TableRow>
                      </TableHead>
                      <TableBody>
                        {profileUq.rows.map((r) => (
                          <TableRow key={String(r.id)} hover selected={profileUq.selectedIds.includes(String(r.id))}>
                            <TableCell padding="checkbox">
                              <Checkbox
                                size="small"
                                checked={profileUq.selectedIds.includes(String(r.id))}
                                onChange={() => profileUq.toggleSelectId(String(r.id))}
                                slotProps={{ input: { "aria-label": `Select ${r.displayName || r.username}` } }}
                              />
                            </TableCell>
                            <TableCell>
                              <Typography variant="body2" sx={{ fontWeight: 700 }}>{r.displayName || "—"}</Typography>
                            </TableCell>
                            <TableCell>{r.username || "—"}</TableCell>
                            <TableCell>{r.officialEmail ? <code>{r.officialEmail}</code> : "—"}</TableCell>
                            <TableCell>{r.departmentName || "—"}</TableCell>
                            <TableCell>{r.roleName || r.roleCode || "—"}</TableCell>
                            <TableCell>
                              <Chip size="small" color={r.activationStatus === "ACTIVE" ? "success" : "default"} label={r.activationStatus || r.approvalStatus || "—"} />
                            </TableCell>
                          </TableRow>
                        ))}
                      </TableBody>
                    </Table>
                  </Box>
                  <PaginationBar
                    totalItems={profileUq.totalElements}
                    page={profileUq.page}
                    pageSize={profileUq.size}
                    onPageChange={profileUq.setPage}
                    onPageSizeChange={profileUq.setSize}
                    pageSizeOptions={[10, 20, 50, 100]}
                  />
                </>
              )}
            </Stack>
          ) : (
            <>
          <Stack
            direction={{ xs: "column", sm: "row" }}
            spacing={1.5}
            sx={{ alignItems: { sm: "center" }, justifyContent: "space-between", mb: 2.5 }}
          >
            <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ flex: 1 }}>
              <TextField
                size="small"
                placeholder="Search by name, email, or role..."
                value={search}
                onChange={(e) => {
                  setSearch(e.target.value);
                  setPage(0);
                }}
                sx={{ minWidth: { sm: 260 } }}
                slotProps={{
                  input: {
                    startAdornment: (
                      <InputAdornment position="start" sx={{ color: "#71717A" }}>
                        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                          <circle cx="11" cy="11" r="8" />
                          <path d="m21 21-4.3-4.3" />
                        </svg>
                      </InputAdornment>
                    ),
                  },
                }}
              />
              <TextField
                select
                size="small"
                label="Filter by Role"
                value={roleFilter}
                onChange={(e) => {
                  setRoleFilter(e.target.value);
                  setPage(0);
                }}
                sx={{ minWidth: 200 }}
              >
                <MenuItem value="ALL">All Roles ({staffRows.length})</MenuItem>
                {availableRoleFilters.map((r) => (
                  <MenuItem key={r} value={r}>{roleDisplayLabel(r)}</MenuItem>
                ))}
              </TextField>
            </Stack>

            <Stack direction="row" spacing={1} sx={{ flexWrap: "wrap" }}>
              <Chip size="small" color="primary" variant="outlined" label={activeUniversityName || IIMTU_NAME} />
              <Chip size="small" label={`${filteredRows.length} users`} />
            </Stack>
          </Stack>

          {loading ? (
            <Box sx={{ py: 4, display: "flex", justifyContent: "center" }}>
              <CircularProgress aria-label="Loading users" />
            </Box>
          ) : filteredRows.length === 0 ? (
            <Alert
              severity="info"
              action={
                canCreateUsers ? (
                  <Button size="small" variant="outlined" onClick={() => navigate("/admin/users/create")}>
                    + Create User
                  </Button>
                ) : undefined
              }
            >
              No matching staff users found for the current filter.
            </Alert>
          ) : (
            <>
              <Box sx={{ overflowX: "auto" }}>
                <Table size="small">
                  <TableHead>
                    <TableRow>
                      <TableCell><strong>User Name</strong></TableCell>
                      <TableCell><strong>Email ID</strong></TableCell>
                      <TableCell><strong>Primary Auth Role</strong></TableCell>
                      <TableCell><strong>Assigned Tenant Roles</strong></TableCell>
                      <TableCell><strong>Status</strong></TableCell>
                    </TableRow>
                  </TableHead>
                  <TableBody>
                    {paginate(filteredRows, page, pageSize).map((row) => (
                      <TableRow key={row.assignmentId} hover>
                        <TableCell>
                          <Typography variant="body2" sx={{ fontWeight: 700 }}>{row.fullName}</Typography>
                        </TableCell>
                        <TableCell>
                          {row.email ? (
                            <code>{row.email}</code>
                          ) : (
                            <Typography variant="caption" color="text.secondary" title={row.userId}>
                              Unavailable ({row.userId.slice(0, 8)}…)
                            </Typography>
                          )}
                        </TableCell>
                        <TableCell>{roleDisplayLabel(row.authRole)}</TableCell>
                        <TableCell>
                          <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: "wrap" }}>
                            {row.tenantRoles.length > 0 ? (
                              row.tenantRoles.map((rc) => (
                                <Chip key={rc} size="small" color="primary" variant="outlined" label={roleDisplayLabel(rc)} />
                              ))
                            ) : (
                              "—"
                            )}
                          </Stack>
                        </TableCell>
                        <TableCell>
                          <Chip size="small" color={row.status === "ACTIVE" ? "success" : "default"} label={row.status} />
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </Box>
              <PaginationBar
                totalItems={filteredRows.length}
                page={page}
                pageSize={pageSize}
                onPageChange={setPage}
                onPageSizeChange={setPageSize}
                pageSizeOptions={[5, 10, 20, 50]}
              />
            </>
          )}
            </>
          )}
        </Paper>
      </Stack>
    </Container>
  );
}
