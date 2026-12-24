import { useEffect, useState } from "react";
import {
  Alert,
  Box,
  Card,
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
import PaginationBar, { paginate } from "./PaginationBar";
import PageGuideCard from "./PageGuideCard";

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
  const role = useAuthStore((s) => s.role);
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const [tab, setTab] = useState(0);
  const [roles, setRoles] = useState<RoleItem[]>([]);
  const [permissions, setPermissions] = useState<PermissionItem[]>([]);
  const [mappings, setMappings] = useState<UserMappingRow[]>([]);
  const [rolePage, setRolePage] = useState(0);
  const [rolePageSize, setRolePageSize] = useState(10);
  const [permPage, setPermPage] = useState(0);
  const [permPageSize, setPermPageSize] = useState(10);
  const [mapPage, setMapPage] = useState(0);
  const [mapPageSize, setMapPageSize] = useState(10);
  const [error, setError] = useState<string | null>(null);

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
            return {
              assignmentId: a.id,
              userId: a.userId,
              email: user?.email ?? a.userId,
              fullName: user?.fullName ?? "—",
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
    <Container maxWidth="lg" sx={{ py: 3 }}>
      <Box sx={{ mb: 3 }}>
        <Typography variant="overline" sx={{ color: "secondary.dark", fontWeight: 700, letterSpacing: ".08em" }}>
          University Configuration
        </Typography>
        <Typography variant="h4" sx={{ fontWeight: 700 }}>Roles & Permissions (RBAC)</Typography>
        <Typography variant="body2" color="text.secondary">
          Hierarchical scoped roles, reusable role master data, and university-scoped user mappings enforced by backend authorization.
        </Typography>
      </Box>

      <Box sx={{ mb: 2 }}>
        <PageGuideCard
          title="How Roles & Permissions (RBAC) Work"
          purpose="Review hierarchical roles, granular backend-enforced permissions, and active staff user mappings for your university."
          rules="Platform and higher-tier roles cannot be assigned through university-level management. Only active staff users in your university and within your downward hierarchy are listed."
          approvers="University Admin."
        />
      </Box>
      {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}

      <Tabs value={tab} onChange={(_, v) => setTab(v)} sx={{ mb: 2 }}>
        <Tab label={`Roles (${roles.length})`} />
        <Tab label={`Permissions (${permissions.length})`} />
        <Tab label={`Users & Mappings (${mappings.length})`} />
      </Tabs>

      {tab === 0 && (
        <Card variant="outlined">
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Role</TableCell>
                <TableCell>Scope Level</TableCell>
                <TableCell>Type</TableCell>
                <TableCell>Mapped Permissions</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {paginate(roles, rolePage, rolePageSize).map((r) => (
                <TableRow key={r.id}>
                  <TableCell>
                    <Typography sx={{ fontWeight: 600 }}>{r.name}</Typography>
                    <Typography variant="caption" color="text.secondary">{r.code}</Typography>
                  </TableCell>
                  <TableCell><Chip size="small" label={r.scopeLevel} variant="outlined" /></TableCell>
                  <TableCell>{r.systemRole ? "System" : "Custom"}</TableCell>
                  <TableCell>
                    <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: "wrap" }}>
                      {r.permissions.map((perm) => (
                        <Chip key={perm} size="small" label={perm} />
                      ))}
                    </Stack>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
          <Box sx={{ px: 2, pb: 1.5 }}>
            <PaginationBar
              totalItems={roles.length}
              page={rolePage}
              pageSize={rolePageSize}
              onPageChange={setRolePage}
              onPageSizeChange={setRolePageSize}
            />
          </Box>
        </Card>
      )}

      {tab === 1 && (
        <Card variant="outlined">
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Code</TableCell>
                <TableCell>Name</TableCell>
                <TableCell>Category</TableCell>
                <TableCell>Scope</TableCell>
                <TableCell>Sensitivity</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {paginate(permissions, permPage, permPageSize).map((p) => (
                <TableRow key={p.id}>
                  <TableCell><code>{p.code}</code></TableCell>
                  <TableCell>{p.name}</TableCell>
                  <TableCell>{p.category}</TableCell>
                  <TableCell>{p.scopeLevel}</TableCell>
                  <TableCell>
                    <Chip size="small" label={p.sensitive ? "Sensitive" : "Standard"} color={p.sensitive ? "warning" : "default"} />
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
          <Box sx={{ px: 2, pb: 1.5 }}>
            <PaginationBar
              totalItems={permissions.length}
              page={permPage}
              pageSize={permPageSize}
              onPageChange={setPermPage}
              onPageSizeChange={setPermPageSize}
            />
          </Box>
        </Card>
      )}

      {tab === 2 && (
        <Card variant="outlined">
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Email ID</TableCell>
                <TableCell>Name</TableCell>
                <TableCell>Auth Role</TableCell>
                <TableCell>University</TableCell>
                <TableCell>Tenant Role(s)</TableCell>
                <TableCell>Status</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {paginate(mappings, mapPage, mapPageSize).map((m) => (
                <TableRow key={m.assignmentId}>
                  <TableCell><code>{m.email}</code></TableCell>
                  <TableCell>{m.fullName}</TableCell>
                  <TableCell>{m.authRole}</TableCell>
                  <TableCell>{m.universityName} ({m.universityCode})</TableCell>
                  <TableCell>
                    <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: "wrap" }}>
                      {m.tenantRoles.map((rc) => <Chip key={rc} size="small" label={rc} />)}
                    </Stack>
                  </TableCell>
                  <TableCell>
                    <Chip size="small" label={m.status} color={m.status === "ACTIVE" ? "success" : "default"} />
                  </TableCell>
                </TableRow>
              ))}
              {mappings.length === 0 && (
                <TableRow>
                  <TableCell colSpan={6} align="center">
                    No university mappings loaded. Ensure auth-service is restarted for decrypted emails.
                  </TableCell>
                </TableRow>
              )}
            </TableBody>
          </Table>
          <Box sx={{ px: 2, pb: 1.5 }}>
            <PaginationBar
              totalItems={mappings.length}
              page={mapPage}
              pageSize={mapPageSize}
              onPageChange={setMapPage}
              onPageSizeChange={setMapPageSize}
            />
          </Box>
        </Card>
      )}
    </Container>
  );
}
