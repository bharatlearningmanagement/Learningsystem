import { useEffect, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  CircularProgress,
  Container,
  Stack,
  Typography,
} from "@mui/material";
import { useNavigate } from "react-router-dom";
import { api, type ApiError } from "../../shared/api";
import { useAuthStore } from "../../shared/authStore";
import { useTenantStore } from "../../shared/tenantStore";
import { roleDisplayLabel } from "../../shared/roles";
import PageGuideCard from "./PageGuideCard";

type DashboardSummary = {
  role: string;
  draftExams: number;
  publishedExams: number;
  pendingApprovals: number;
  departments: number;
  subjects: number;
  draftQuestions: number;
  publishedQuestions: number;
  blueprintsPending: number;
};

type NextAction = {
  actionCode: string;
  title: string;
  description: string;
  priority: "HIGH" | "MEDIUM" | "LOW";
  resourceType: string;
  actionRoute: string;
  enabled: boolean;
  blockingReasons: string[];
};

type ReadinessResult = {
  workflowType: string;
  currentStage: string;
  ready: boolean;
  completedPrerequisites: string[];
  missingPrerequisites: string[];
  blockingErrors: string[];
  recommendedNextAction: string;
};

export default function RoleDashboardPage() {
  const navigate = useNavigate();
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const activeUniversityName = useTenantStore((s) => s.activeUniversityName);

  const [summary, setSummary] = useState<DashboardSummary | null>(null);
  const [actions, setActions] = useState<NextAction[]>([]);
  const [readiness, setReadiness] = useState<ReadinessResult | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    setLoading(true);
    setError("");
    Promise.all([
      api.get<DashboardSummary>("/v1/dashboard/summary"),
      api.get<NextAction[]>("/v1/dashboard/actions"),
      api.get<ReadinessResult>("/v1/dashboard/readiness/university").catch(() => ({ data: null })),
    ])
      .then(([sRes, aRes, rRes]) => {
        setSummary(sRes.data);
        setActions(aRes.data);
        setReadiness(rRes.data);
      })
      .catch((reason) => {
        setError((reason as ApiError).message || "Dashboard data could not be loaded.");
      })
      .finally(() => setLoading(false));
  }, [activeUniversityId]);

  const authRole = useAuthStore((s) => s.role);
  const effectiveRole = authRole ?? summary?.role ?? null;
  const isProctorRole = effectiveRole === "PROCTOR" || effectiveRole === "INVIGILATOR";
  const kpis = summary
    ? isProctorRole
      ? [
          { label: "Live / Published Exams", value: summary.publishedExams, route: "/admin" },
          { label: "Total Monitored Scope", value: summary.publishedExams + summary.draftExams, route: "/admin" },
        ]
      : [
          { label: "Published Exams", value: summary.publishedExams, route: "/admin" },
          { label: "Draft Exams", value: summary.draftExams, route: "/admin" },
          { label: "Pending Approvals", value: summary.pendingApprovals, route: "/admin/approvals" },
          { label: "Draft Blueprints", value: summary.blueprintsPending, route: "/admin/blueprints" },
          { label: "Published Questions", value: summary.publishedQuestions, route: "/admin/question-bank" },
          { label: "Draft Questions", value: summary.draftQuestions, route: "/admin/question-bank" },
          { label: "Active Departments", value: summary.departments, route: "/admin/departments" },
          { label: "Active Subjects", value: summary.subjects, route: "/admin/subjects" },
        ]
    : [];

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Stack spacing={3}>
        <Box
          sx={{
            p: { xs: 2.5, sm: 3.5 },
            borderRadius: 4,
            border: "1px solid #D9E6F1",
            background: "linear-gradient(112deg, #E6F0F9, #F2F7FC 58%, #E6F4F1)",
          }}
        >
          <Typography variant="overline" sx={{ color: "secondary.dark", fontWeight: 700, letterSpacing: ".08em" }}>
            Role-Aware Workspace · {effectiveRole ? roleDisplayLabel(effectiveRole) : "Dashboard"}
          </Typography>
          <Typography variant="h4" component="h1">
            What should I do next?
          </Typography>
          <Typography color="text.secondary" sx={{ mt: 0.75 }}>
            {activeUniversityName
              ? `Live status and prioritised actions for ${activeUniversityName}.`
              : "Live examination status and prioritised next actions tailored to your role."}
          </Typography>
        </Box>

        <PageGuideCard
          title="How Your Role Dashboard Works"
          purpose="Shows live university counts, configuration readiness prerequisites, and prioritised next actions tailored strictly to your role and permissions."
          rules="Counts and actions are computed live from PostgreSQL within your active university context. Blocked actions list missing prerequisites."
        />

        {error && <Alert severity="error">{error}</Alert>}

        {loading ? (
          <Box sx={{ py: 5, display: "flex", justifyContent: "center" }}>
            <CircularProgress />
          </Box>
        ) : (
          <>
            <Box
              sx={{
                display: "grid",
                gap: 1.5,
                gridTemplateColumns: { xs: "1fr 1fr", sm: "repeat(4, 1fr)" },
              }}
            >
              {kpis.map((kpi) => (
                <Card
                  key={kpi.label}
                  variant="outlined"
                  onClick={() => navigate(kpi.route)}
                  sx={{
                    cursor: "pointer",
                    borderRadius: 3,
                    transition: "transform .15s ease, box-shadow .15s ease",
                    "&:hover": { transform: "translateY(-2px)", boxShadow: "0 8px 20px rgba(15,23,42,.08)" },
                  }}
                >
                  <CardContent sx={{ py: 2 }}>
                    <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                      {kpi.label}
                    </Typography>
                    <Typography variant="h4" sx={{ fontWeight: 800, mt: 0.5 }}>
                      {kpi.value}
                    </Typography>
                  </CardContent>
                </Card>
              ))}
            </Box>

            {readiness && !isProctorRole && (
              <Card variant="outlined" sx={{ borderRadius: 3, bgcolor: readiness.ready ? "#F0FDF4" : "#FFFBEB", borderColor: readiness.ready ? "success.light" : "warning.light" }}>
                <CardContent>
                  <Stack spacing={1}>
                    <Stack direction="row" spacing={1} sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap" }}>
                      <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                        University Configuration Readiness
                      </Typography>
                      <Chip
                        size="small"
                        color={readiness.ready ? "success" : "warning"}
                        label={readiness.ready ? "READY FOR EXAMINATIONS" : `${readiness.missingPrerequisites.length} PREREQUISITE(S) PENDING`}
                      />
                    </Stack>
                    <Stack direction="row" spacing={0.75} sx={{ flexWrap: "wrap", gap: 0.75 }}>
                      {readiness.completedPrerequisites.map((p) => (
                        <Chip key={p} size="small" color="success" variant="outlined" label={`✓ ${p}`} />
                      ))}
                      {readiness.missingPrerequisites.map((m) => (
                        <Chip key={m} size="small" color="warning" variant="outlined" label={`! ${m}`} />
                      ))}
                    </Stack>
                    <Typography variant="caption" color="text.secondary">
                      Recommended next step: <strong>{readiness.recommendedNextAction}</strong>
                    </Typography>
                  </Stack>
                </CardContent>
              </Card>
            )}

            <Box>
              <Typography variant="h6" sx={{ fontWeight: 700, mb: 1.5 }}>
                Recommended Next Actions ({actions.length})
              </Typography>
              {actions.length === 0 ? (
                <Alert severity="success" variant="outlined">
                  All caught up! No pending approvals, missing configuration, or draft items currently require your action.
                </Alert>
              ) : (
                <Stack spacing={1.5}>
                  {actions.map((action) => (
                    <Card key={action.actionCode} variant="outlined" sx={{ borderRadius: 3 }}>
                      <CardContent>
                        <Stack
                          direction={{ xs: "column", sm: "row" }}
                          spacing={1.5}
                          sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}
                        >
                          <Box>
                            <Stack direction="row" spacing={1} sx={{ alignItems: "center", mb: 0.5 }}>
                              <Chip
                                size="small"
                                label={action.priority}
                                color={action.priority === "HIGH" ? "error" : action.priority === "MEDIUM" ? "warning" : "default"}
                              />
                              <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                                {action.title}
                              </Typography>
                            </Stack>
                            <Typography variant="body2" color="text.secondary">
                              {action.description}
                            </Typography>
                            {action.blockingReasons?.map((reason) => (
                              <Typography key={reason} variant="caption" color="warning.dark" sx={{ display: "block", mt: 0.5 }}>
                                • Prerequisite: {reason}
                              </Typography>
                            ))}
                          </Box>
                          <Button
                            variant="contained"
                            size="small"
                            disabled={!action.enabled}
                            onClick={() => navigate(action.actionRoute)}
                            sx={{ flexShrink: 0 }}
                          >
                            Open →
                          </Button>
                        </Stack>
                      </CardContent>
                    </Card>
                  ))}
                </Stack>
              )}
            </Box>
          </>
        )}
      </Stack>
    </Container>
  );
}
