import { useEffect, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Container,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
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
import PaginationBar, { paginate } from "./PaginationBar";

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
  const [audits, setAudits] = useState<AuditLog[]>([]);
  const [tenantPage, setTenantPage] = useState(0);
  const [tenantPageSize, setTenantPageSize] = useState(10);
  const [auditPage, setAuditPage] = useState(0);
  const [auditPageSize, setAuditPageSize] = useState(10);
  const [error, setError] = useState<string | null>(null);
  const [openCreate, setOpenCreate] = useState(false);
  const [form, setForm] = useState({
    code: "",
    name: "",
    universityType: "PUBLIC",
    planCode: "FREE_TRIAL",
    activateImmediately: true,
    email: "",
  });

  const loadAll = async () => {
    setError(null);
    try {
      const [ov, ts, ps, al] = await Promise.all([
        api.get<PlatformOverview>("/v1/platform/overview"),
        api.get<TenantSummary[]>("/v1/platform/tenants"),
        api.get<SubscriptionPlan[]>("/v1/platform/subscription-plans"),
        api.get<AuditLog[]>("/v1/platform/audit-logs?limit=50"),
      ]);
      setOverview(ov.data);
      setTenants(ts.data);
      setPlans(ps.data);
      setAudits(al.data);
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

  return (
    <Container maxWidth="lg" sx={{ py: 3 }}>
      <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", mb: 3 }}>
        <Box>
          <Typography variant="h4" sx={{ fontWeight: 700 }}>Platform Administration</Typography>
          <Typography variant="body2" color="text.secondary">
            Manage multi-tenant universities, SaaS subscriptions, and platform security audit logs.
          </Typography>
        </Box>
        <Button variant="contained" onClick={() => setOpenCreate(true)}>Register University</Button>
      </Stack>

      {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}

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
        <Card variant="outlined">
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>University</TableCell>
                <TableCell>Code / Tenant Key</TableCell>
                <TableCell>Plan</TableCell>
                <TableCell>Status</TableCell>
                <TableCell align="right">Actions</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {paginate(tenants, tenantPage, tenantPageSize).map((t) => (
                <TableRow key={t.id}>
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
              totalItems={tenants.length}
              page={tenantPage}
              pageSize={tenantPageSize}
              onPageChange={setTenantPage}
              onPageSizeChange={setTenantPageSize}
            />
          </Box>
        </Card>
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
        <Card variant="outlined">
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Time</TableCell>
                <TableCell>Event</TableCell>
                <TableCell>Outcome</TableCell>
                <TableCell>Reason</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {paginate(audits, auditPage, auditPageSize).map((a) => (
                <TableRow key={a.id}>
                  <TableCell>{new Date(a.occurredAt).toLocaleString()}</TableCell>
                  <TableCell>{a.eventType}</TableCell>
                  <TableCell>
                    <Chip size="small" label={a.outcome} color={a.outcome === "DENIED" ? "error" : "success"} />
                  </TableCell>
                  <TableCell>{a.reason ?? "—"}</TableCell>
                </TableRow>
              ))}
              {audits.length === 0 && (
                <TableRow><TableCell colSpan={4} align="center">No security audit events recorded yet.</TableCell></TableRow>
              )}
            </TableBody>
          </Table>
          <Box sx={{ px: 2, pb: 1.5 }}>
            <PaginationBar
              totalItems={audits.length}
              page={auditPage}
              pageSize={auditPageSize}
              onPageChange={setAuditPage}
              onPageSizeChange={setAuditPageSize}
            />
          </Box>
        </Card>
      )}

      <Dialog open={openCreate} onClose={() => setOpenCreate(false)} maxWidth="sm" fullWidth>
        <DialogTitle>Register New University Tenant</DialogTitle>
        <DialogContent>
          <Stack spacing={2} sx={{ mt: 1 }}>
            <TextField label="University Code" value={form.code} onChange={(e) => setForm({ ...form, code: e.target.value })} required />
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
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setOpenCreate(false)}>Cancel</Button>
          <Button variant="contained" onClick={() => void handleRegister()}>Register</Button>
        </DialogActions>
      </Dialog>
    </Container>
  );
}
