import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Alert,
  Box,
  Button,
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
  const navigate = useNavigate();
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
            const looksEncrypted = (val?: string | null) =>
              Boolean(val && (val.startsWith("v1:") || (val.length >= 28 && !val.includes(" ") && !val.includes("@") && /^[A-Za-z0-9+/]+=*$/.test(val))));
            const rawEmail = user?.email?.trim() || "";
            const rawName = user?.fullName?.trim() || "";
            return {
              assignmentId: a.id,
              userId: a.userId,
              email: !looksEncrypted(rawEmail) && rawEmail ? rawEmail : `Unavailable (${a.userId.slice(0, 8)}…)`,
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
        <Tab label={`Roles (${roles.length})`} />
        <Tab label={`Permissions (${permissions.length})`} />
        <Tab label={`Role Mappings (${mappings.length})`} />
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
