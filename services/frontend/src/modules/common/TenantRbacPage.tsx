import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Alert,
  Box,
  Button,
  Card,
  Checkbox,
  Chip,
  Container,
  Stack,
  Tab,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Tabs,
  Typography,
} from "@mui/material";
import { api } from "../../shared/api";
import { useAuthStore } from "../../shared/authStore";
import { isRoleVisibleInHierarchy } from "../../shared/roles";
import { useTenantStore } from "../../shared/tenantStore";
import PaginationBar from "./PaginationBar";
import PageGuideCard from "./PageGuideCard";
import { UnifiedFilterToolbar } from "../../shared/query/UnifiedFilterToolbar";
import { useUnifiedQuery } from "../../shared/query/useUnifiedQuery";

type RoleItem = {
  id: string;
  code: string;
  name: string;
  scopeLevel: string;
  systemRole: boolean;
  permissions: string[];
};

type PermissionItem = {
  id: string;
  code: string;
  name: string;
  category: string;
  scopeLevel: string;
  sensitive: boolean;
};

type UserMappingRow = {
  assignmentId: string;
  userId: string;
  email: string;
  fullName: string;
  authRole: string;
  universityCode: string;
  universityName: string;
  tenantRoles: string[];
  status: string;
};

type AuthUser = {
  id: string;
  fullName: string;
  email: string;
  role: string;
  active: boolean;
};

type UniAssignment = {
  id: string;
  userId: string;
  universityCode: string;
  universityName: string;
  status: string;
  roles: { roleCode: string }[];
};

export default function TenantRbacPage() {
  const navigate = useNavigate();
  const role = useAuthStore((s) => s.role);
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const [tab, setTab] = useState(0);
  const [roles, setRoles] = useState<RoleItem[]>([]);
  const [permissions, setPermissions] = useState<PermissionItem[]>([]);
  const [mappings, setMappings] = useState<UserMappingRow[]>([]);
  const [error, setError] = useState<string | null>(null);

  const rolesUq = useUnifiedQuery<RoleItem>({
    pageKey: "admin-rbac-roles",
    moduleKey: "role-management",
    resourceKey: "roles",
    endpointBase: "/v1/tenant/roles",
    initialPageSize: 10,
    enabled: tab === 0,
  });
  const permsUq = useUnifiedQuery<PermissionItem>({
    pageKey: "admin-rbac-permissions",
    moduleKey: "role-management",
    resourceKey: "permissions",
    endpointBase: "/v1/tenant/permissions",
    initialPageSize: 10,
    enabled: tab === 1,
  });
  const mapsUq = useUnifiedQuery<Record<string, any>>({
    pageKey: "admin-rbac-mappings",
    moduleKey: "role-management",
    resourceKey: "role-mappings",
    endpointBase: "/v1/tenant/assignments",
    initialPageSize: 10,
    enabled: tab === 2,
  });

  useEffect(() => {
    const query = activeUniversityId ? `?universityId=${activeUniversityId}` : "";
    Promise.all([
      api.get<RoleItem[]>(`/v1/tenant/roles${query}`),
      api.get<PermissionItem[]>("/v1/tenant/permissions"),
    ])
      .then(([r, p]) => {
        setRoles(r.data);
        setPermissions(p.data);
      })
      .catch((e: unknown) => {
        setError((e as { message?: string })?.message ?? "Failed to load RBAC configuration");
      });

    Promise.all([
      api.get<AuthUser[]>("/auth/admin/users").catch(() => ({ data: [] as AuthUser[] })),
      activeUniversityId
        ? Promise.resolve({ data: [{ id: activeUniversityId }] })
        : api.get<{ id: string }[]>("/v1/platform/tenants").catch(() =>
            api.get<{ content?: { id: string }[] }>("/v1/academic/universities", { params: { page: 0, size: 50 } })
              .then((res) => ({ data: res.data.content ?? [] }))
          ),
    ])
      .then(async ([usersRes, unisRes]) => {
        const byId = new Map(usersRes.data.map((u) => [u.id, u]));
        const uniIds = unisRes.data.map((u) => u.id);
        const assignmentLists = await Promise.all(
          uniIds.map((id) =>
            api.get<UniAssignment[]>(`/v1/tenant/assignments/university/${id}`)
              .then((res) => res.data)
              .catch(() => [] as UniAssignment[])
          )
        );
        const rows: UserMappingRow[] = assignmentLists
          .flat()
          .filter((a) => {
            if (a.status !== "ACTIVE") return false;
            const user = byId.get(a.userId);
            const roleCodes = [
              ...(a.roles ?? []).map((r) => r.roleCode),
              ...(user?.role ? [user.role] : []),
            ];
            return isRoleVisibleInHierarchy(role, Array.from(new Set(roleCodes)));
          })
          .map((a) => {
            const user = byId.get(a.userId);
            const looksEncrypted = (val?: string | null) =>
              Boolean(val && (val.startsWith("v1:") || (val.length >= 28 && !val.includes(" ") && !val.includes("@") && /^[A-Za-z0-9+/]+=*$/.test(val))));
            const rawEmail = user?.email?.trim() || "";
            const rawName = user?.fullName?.trim() || "";
            return {
              assignmentId: a.id,
              userId: a.userId,
              email: !looksEncrypted(rawEmail) && rawEmail ? rawEmail : "",
              fullName: !looksEncrypted(rawName) && rawName ? rawName : "Legacy Encrypted Account",
              authRole: user?.role ?? "—",
              universityCode: a.universityCode,
              universityName: a.universityName,
              tenantRoles: (a.roles ?? []).map((r) => r.roleCode),
              status: a.status,
            };
          });
        setMappings(rows);
      })
      .catch(() => {
        // Keep roles/permissions visible even if user list endpoint is unavailable
      });
  }, [activeUniversityId, role]);

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Box
        sx={{
          py: { xs: 2.5, sm: 3.5 },
          px: { xs: 2.5, sm: 4 },
          mb: 3,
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
              Administration · Access Governance
            </Typography>
            <Typography variant="h4" component="h1" sx={{ fontWeight: 800, color: "#FFFFFF" }}>
              Roles &amp; Permissions (RBAC)
            </Typography>
            <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
              Manage hierarchical university roles, granular permission mappings, and access controls.
            </Typography>
          </Box>
          <Stack direction="row" spacing={1.25} sx={{ flexShrink: 0, flexWrap: "wrap" }}>
            <Button variant="contained" onClick={() => navigate("/admin/roles/create")}>
              + Create Custom Role
            </Button>
          </Stack>
        </Stack>
      </Box>

      <Box sx={{ mb: 2 }}>
        <PageGuideCard
          title="How Roles & Permissions (RBAC) Work"
          purpose="Review hierarchical roles, granular backend-enforced permissions, and role mappings for your university."
          rules="Platform and higher-tier roles cannot be assigned through university-level management. Manage user onboarding and accounts separately under User Management."
          approvers="University Admin."
        />
      </Box>
      {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}

      <Tabs value={tab} onChange={(_, v) => setTab(v)} sx={{ mb: 2 }}>
        <Tab label={`Roles (${rolesUq.totalElements || roles.length})`} />
        <Tab label={`Permissions (${permsUq.totalElements || permissions.length})`} />
        <Tab label={`Role Mappings (${mapsUq.totalElements || mappings.length})`} />
      </Tabs>

      {tab === 0 && (
        <Stack spacing={2}>
          <UnifiedFilterToolbar
            metadata={rolesUq.metadata}
            searchInput={rolesUq.searchInput}
            onSearchInputChange={rolesUq.setSearchInput}
            onSearchSubmit={rolesUq.submitSearchNow}
            filters={rolesUq.filters}
            combinator={rolesUq.combinator}
            onApplyFilters={rolesUq.applyFilters}
            dateRange={rolesUq.dateRange}
            onApplyDateRange={rolesUq.applyDateRange}
            sort={rolesUq.sort}
            onApplySort={rolesUq.applySort}
            totalElements={rolesUq.totalElements}
            selectedCount={rolesUq.selectedIds.length}
            loading={rolesUq.loading}
            exporting={rolesUq.exporting}
            error={rolesUq.error}
            notice={rolesUq.notice}
            onDismissError={() => rolesUq.setError("")}
            onDismissNotice={() => rolesUq.setNotice("")}
            onClearAll={rolesUq.clearAll}
            onRefresh={() => void rolesUq.refresh()}
            presets={rolesUq.presets}
            activePresetId={rolesUq.activePresetId}
            onApplyPreset={rolesUq.applyPreset}
            onSavePreset={rolesUq.savePreset}
            onDeletePreset={rolesUq.deletePreset}
            onSetDefaultPreset={rolesUq.setDefaultPreset}
            onExport={rolesUq.runExport}
            placeholder="Search role code, name, scope..."
          />
          <Card variant="outlined">
            <Table size="small">
              <TableHead>
                <TableRow>
                  <TableCell padding="checkbox">
                    <Checkbox
                      size="small"
                      checked={rolesUq.rows.length > 0 && rolesUq.rows.every((r) => rolesUq.selectedIds.includes(r.id))}
                      onChange={() => rolesUq.toggleSelectAllOnPage(rolesUq.rows.map((r) => r.id))}
                    />
                  </TableCell>
                  <TableCell>Role</TableCell>
                  <TableCell>Scope Level</TableCell>
                  <TableCell>Type</TableCell>
                  <TableCell>Mapped Permissions</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {rolesUq.rows.map((r) => {
                  const full = roles.find((x) => x.id === r.id);
                  const perms = Array.isArray(r.permissions) ? r.permissions : full?.permissions ?? [];
                  return (
                    <TableRow key={r.id} hover selected={rolesUq.selectedIds.includes(r.id)}>
                      <TableCell padding="checkbox">
                        <Checkbox size="small" checked={rolesUq.selectedIds.includes(r.id)} onChange={() => rolesUq.toggleSelectId(r.id)} />
                      </TableCell>
                      <TableCell>
                        <Typography sx={{ fontWeight: 600 }}>{r.name}</Typography>
                        <Typography variant="caption" color="text.secondary">{r.code}</Typography>
                      </TableCell>
                      <TableCell><Chip size="small" label={r.scopeLevel} variant="outlined" /></TableCell>
                      <TableCell>{r.systemRole ? "System" : "Custom"}</TableCell>
                      <TableCell>
                        <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: "wrap" }}>
                          {perms.map((perm: string) => (
                            <Chip key={perm} size="small" label={perm} />
                          ))}
                        </Stack>
                      </TableCell>
                    </TableRow>
                  );
                })}
                {rolesUq.rows.length === 0 && !rolesUq.loading && (
                  <TableRow><TableCell colSpan={5} align="center">No roles match the current filter.</TableCell></TableRow>
                )}
              </TableBody>
            </Table>
            <Box sx={{ px: 2, pb: 1.5 }}>
              <PaginationBar
                totalItems={rolesUq.totalElements}
                page={rolesUq.page}
                pageSize={rolesUq.size}
                onPageChange={rolesUq.setPage}
                onPageSizeChange={rolesUq.setSize}
                pageSizeOptions={[10, 20, 50, 100]}
              />
            </Box>
          </Card>
        </Stack>
      )}

      {tab === 1 && (
        <Stack spacing={2}>
          <UnifiedFilterToolbar
            metadata={permsUq.metadata}
            searchInput={permsUq.searchInput}
            onSearchInputChange={permsUq.setSearchInput}
            onSearchSubmit={permsUq.submitSearchNow}
            filters={permsUq.filters}
            combinator={permsUq.combinator}
            onApplyFilters={permsUq.applyFilters}
            dateRange={permsUq.dateRange}
            onApplyDateRange={permsUq.applyDateRange}
            sort={permsUq.sort}
            onApplySort={permsUq.applySort}
            totalElements={permsUq.totalElements}
            selectedCount={permsUq.selectedIds.length}
            loading={permsUq.loading}
            exporting={permsUq.exporting}
            error={permsUq.error}
            notice={permsUq.notice}
            onDismissError={() => permsUq.setError("")}
            onDismissNotice={() => permsUq.setNotice("")}
            onClearAll={permsUq.clearAll}
            onRefresh={() => void permsUq.refresh()}
            presets={permsUq.presets}
            activePresetId={permsUq.activePresetId}
            onApplyPreset={permsUq.applyPreset}
            onSavePreset={permsUq.savePreset}
            onDeletePreset={permsUq.deletePreset}
            onSetDefaultPreset={permsUq.setDefaultPreset}
            onExport={permsUq.runExport}
            placeholder="Search permission code, name, category..."
          />
          <Card variant="outlined">
            <Table size="small">
              <TableHead>
                <TableRow>
                  <TableCell padding="checkbox">
                    <Checkbox
                      size="small"
                      checked={permsUq.rows.length > 0 && permsUq.rows.every((p) => permsUq.selectedIds.includes(p.id))}
                      onChange={() => permsUq.toggleSelectAllOnPage(permsUq.rows.map((p) => p.id))}
                    />
                  </TableCell>
                  <TableCell>Code</TableCell>
                  <TableCell>Name</TableCell>
                  <TableCell>Category</TableCell>
                  <TableCell>Scope</TableCell>
                  <TableCell>Sensitivity</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {permsUq.rows.map((p) => (
                  <TableRow key={p.id} hover selected={permsUq.selectedIds.includes(p.id)}>
                    <TableCell padding="checkbox">
                      <Checkbox size="small" checked={permsUq.selectedIds.includes(p.id)} onChange={() => permsUq.toggleSelectId(p.id)} />
                    </TableCell>
                    <TableCell><code>{p.code}</code></TableCell>
                    <TableCell>{p.name}</TableCell>
                    <TableCell>{p.category}</TableCell>
                    <TableCell>{p.scopeLevel}</TableCell>
                    <TableCell>
                      <Chip size="small" label={p.sensitive ? "Sensitive" : "Standard"} color={p.sensitive ? "warning" : "default"} />
                    </TableCell>
                  </TableRow>
                ))}
                {permsUq.rows.length === 0 && !permsUq.loading && (
                  <TableRow><TableCell colSpan={6} align="center">No permissions match the current filter.</TableCell></TableRow>
                )}
              </TableBody>
            </Table>
            <Box sx={{ px: 2, pb: 1.5 }}>
              <PaginationBar
                totalItems={permsUq.totalElements}
                page={permsUq.page}
                pageSize={permsUq.size}
                onPageChange={permsUq.setPage}
                onPageSizeChange={permsUq.setSize}
                pageSizeOptions={[10, 20, 50, 100]}
              />
            </Box>
          </Card>
        </Stack>
      )}

      {tab === 2 && (
        <Stack spacing={2}>
          <UnifiedFilterToolbar
            metadata={mapsUq.metadata}
            searchInput={mapsUq.searchInput}
            onSearchInputChange={mapsUq.setSearchInput}
            onSearchSubmit={mapsUq.submitSearchNow}
            filters={mapsUq.filters}
            combinator={mapsUq.combinator}
            onApplyFilters={mapsUq.applyFilters}
            dateRange={mapsUq.dateRange}
            onApplyDateRange={mapsUq.applyDateRange}
            sort={mapsUq.sort}
            onApplySort={mapsUq.applySort}
            totalElements={mapsUq.totalElements}
            selectedCount={mapsUq.selectedIds.length}
            loading={mapsUq.loading}
            exporting={mapsUq.exporting}
            error={mapsUq.error}
            notice={mapsUq.notice}
            onDismissError={() => mapsUq.setError("")}
            onDismissNotice={() => mapsUq.setNotice("")}
            onClearAll={mapsUq.clearAll}
            onRefresh={() => void mapsUq.refresh()}
            presets={mapsUq.presets}
            activePresetId={mapsUq.activePresetId}
            onApplyPreset={mapsUq.applyPreset}
            onSavePreset={mapsUq.savePreset}
            onDeletePreset={mapsUq.deletePreset}
            onSetDefaultPreset={mapsUq.setDefaultPreset}
            onExport={mapsUq.runExport}
            placeholder="Search university, email, name, role code..."
          />
          <Card variant="outlined">
            <Table size="small">
              <TableHead>
                <TableRow>
                  <TableCell padding="checkbox">
                    <Checkbox
                      size="small"
                      checked={mapsUq.rows.length > 0 && mapsUq.rows.every((m) => mapsUq.selectedIds.includes(String(m.id)))}
                      onChange={() => mapsUq.toggleSelectAllOnPage(mapsUq.rows.map((m) => String(m.id)))}
                    />
                  </TableCell>
                  <TableCell>Email ID</TableCell>
                  <TableCell>Name</TableCell>
                  <TableCell>Auth Role</TableCell>
                  <TableCell>University</TableCell>
                  <TableCell>Tenant Role(s)</TableCell>
                  <TableCell>Status</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {mapsUq.rows.map((m) => {
                  const enriched = mappings.find((x) => x.assignmentId === String(m.id));
                  const roleList = enriched?.tenantRoles ?? (m.roleCodes ? String(m.roleCodes).split(",").map((s) => s.trim()).filter(Boolean) : []);
                  return (
                    <TableRow key={String(m.id)} hover selected={mapsUq.selectedIds.includes(String(m.id))}>
                      <TableCell padding="checkbox">
                        <Checkbox size="small" checked={mapsUq.selectedIds.includes(String(m.id))} onChange={() => mapsUq.toggleSelectId(String(m.id))} />
                      </TableCell>
                      <TableCell>
                        {enriched?.email || m.officialEmail ? (
                          <code>{enriched?.email || m.officialEmail}</code>
                        ) : (
                          <Typography variant="caption" color="text.secondary">—</Typography>
                        )}
                      </TableCell>
                      <TableCell>{enriched?.fullName || m.displayName || "Legacy Encrypted Account"}</TableCell>
                      <TableCell>{enriched?.authRole || "—"}</TableCell>
                      <TableCell>{m.universityName || enriched?.universityName} ({m.universityCode || enriched?.universityCode})</TableCell>
                      <TableCell>
                        <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: "wrap" }}>
                          {roleList.map((rc: string) => <Chip key={rc} size="small" label={rc} />)}
                        </Stack>
                      </TableCell>
                      <TableCell>
                        <Chip size="small" label={m.status} color={m.status === "ACTIVE" ? "success" : "default"} />
                      </TableCell>
                    </TableRow>
                  );
                })}
                {mapsUq.rows.length === 0 && !mapsUq.loading && (
                  <TableRow>
                    <TableCell colSpan={7} align="center">
                      No role mappings match the current search and filter criteria.
                    </TableCell>
                  </TableRow>
                )}
              </TableBody>
            </Table>
            <Box sx={{ px: 2, pb: 1.5 }}>
              <PaginationBar
                totalItems={mapsUq.totalElements}
                page={mapsUq.page}
                pageSize={mapsUq.size}
                onPageChange={mapsUq.setPage}
                onPageSizeChange={mapsUq.setSize}
                pageSizeOptions={[10, 20, 50, 100]}
              />
            </Box>
          </Card>
        </Stack>
      )}
    </Container>
  );
}
