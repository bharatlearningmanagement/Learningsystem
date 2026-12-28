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
  Paper,
  Stack,
  Step,
  StepLabel,
  Stepper,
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

type KpiItem = {
  label: string;
  value: number;
  sub: string;
  route: string;
  accent?: "success" | "warning" | "default";
};

function getWorkflowConfig(role: string | null) {
  if (role === "PROCTOR" || role === "INVIGILATOR") {
    return {
      title: "Your Proctoring Workflow",
      steps: ["Open live examination", "Monitor candidate heartbeats", "Review technical reports", "Enforce proctor controls"],
      primaryCta: { label: "Live examinations", path: "/admin" },
      secondaryCta: { label: "My Profile", path: "/admin/profile" },
    };
  }
  if (role === "UNIVERSITY_ADMIN") {
    return {
      title: "Your Administration Workflow",
      steps: ["Configure departments", "Create users & roles", "Review assigned approvals", "Track exam readiness"],
      primaryCta: { label: "Departments", path: "/admin/departments" },
      secondaryCta: { label: "Create User", path: "/admin/users/create" },
    };
  }
  if (role === "DEPARTMENT" || role === "DEPARTMENT_ADMIN" || role === "FACULTY") {
    return {
      title: "Your Department Workflow",
      steps: ["Manage question bank", "Assign examinations", "Review pending approvals", "Monitor reports"],
      primaryCta: { label: "Assignments", path: "/department" },
      secondaryCta: { label: "Question Bank", path: "/department/question-bank" },
    };
  }
  if (role === "EXAMINER" || role === "EVALUATOR") {
    return {
      title: "Your Evaluation Workflow",
      steps: ["Draft questions", "Submit for review", "Review exam attempts", "Track approvals"],
      primaryCta: { label: "Question Bank", path: "/admin/question-bank" },
      secondaryCta: { label: "Approvals", path: "/admin/approvals" },
    };
  }
  return {
    title: "Your Examination Management Workflow",
    steps: ["Confirm readiness", "Build papers & blueprints", "Approve & publish exams", "Monitor & results"],
    primaryCta: { label: "Open examinations", path: "/admin" },
    secondaryCta: { label: "Approvals", path: "/admin/approvals" },
  };
}

export default function RoleDashboardPage() {
  const navigate = useNavigate();
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const activeUniversityName = useTenantStore((s) => s.activeUniversityName);
  const authRole = useAuthStore((s) => s.role);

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

  const effectiveRole = authRole ?? summary?.role ?? null;
  const isProctorRole = effectiveRole === "PROCTOR" || effectiveRole === "INVIGILATOR";
  const workflow = getWorkflowConfig(effectiveRole);

  const kpis: KpiItem[] = summary
    ? isProctorRole
      ? [
          {
            label: "Live Examinations",
            value: summary.publishedExams,
            sub: "Published & available to monitor",
            route: "/admin",
            accent: summary.publishedExams > 0 ? "success" : "default",
          },
          {
            label: "Total Scope",
            value: summary.publishedExams + summary.draftExams,
            sub: `${summary.draftExams} draft · ${summary.publishedExams} live`,
            route: "/admin",
          },
        ]
      : [
          {
            label: "Published Exams",
            value: summary.publishedExams,
            sub: `${summary.draftExams} draft examination${summary.draftExams === 1 ? "" : "s"}`,
            route: "/admin",
            accent: summary.publishedExams > 0 ? "success" : "default",
          },
          {
            label: "Pending Approvals",
            value: summary.pendingApprovals,
            sub: summary.pendingApprovals > 0 ? "Awaiting review" : "All caught up",
            route: "/admin/approvals",
            accent: summary.pendingApprovals > 0 ? "warning" : "default",
          },
          {
            label: "Active Departments",
            value: summary.departments,
            sub: `${summary.subjects} active subject${summary.subjects === 1 ? "" : "s"}`,
            route: "/admin/departments",
          },
          {
            label: "Question Bank",
            value: summary.publishedQuestions,
            sub: `${summary.draftQuestions} draft · ${summary.blueprintsPending} draft blueprint${summary.blueprintsPending === 1 ? "" : "s"}`,
            route: "/admin/question-bank",
          },
        ]
    : [];

  const activeWorkflowStep = !summary
    ? 0
    : isProctorRole
      ? summary.publishedExams > 0 ? 1 : 0
      : !readiness?.ready
        ? 0
        : summary.pendingApprovals > 0
          ? 2
          : summary.publishedExams > 0
            ? 3
            : 1;

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Stack spacing={3}>
        {/* Hero banner matching Student Dashboard */}
        <Paper
          sx={{
            p: { xs: 2.5, sm: 3.5 },
            borderRadius: 3.5,
            color: "#FFFFFF",
            background: "linear-gradient(120deg, #4A235A, #5E2E73 60%, #0F766E)",
            boxShadow: "0 12px 30px rgba(74,35,90,.18)",
          }}
        >
          <Stack
            direction={{ xs: "column", md: "row" }}
            spacing={2}
            sx={{ alignItems: { md: "center" }, justifyContent: "space-between" }}
          >
            <Box>
              <Typography
                variant="overline"
                sx={{ color: "#E9DFF0", letterSpacing: 1.4, fontWeight: 700 }}
              >
                {effectiveRole ? `${roleDisplayLabel(effectiveRole)} Dashboard` : "Role Dashboard"}
              </Typography>
              <Typography variant="h4" component="h1" sx={{ fontWeight: 800, mt: 0.5, color: "#FFFFFF" }}>
                {activeUniversityName || "Welcome to EMUMS"}
              </Typography>
              <Typography variant="body1" sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
                {isProctorRole
                  ? "Monitor live examination sessions, track heartbeats, and respond to technical reports."
                  : "Live examination status, configuration readiness, and prioritised actions tailored to your role."}
              </Typography>
            </Box>
            <Stack direction="row" spacing={1.25} useFlexGap sx={{ flexWrap: "wrap", flexShrink: 0 }}>
              <Button
                variant="contained"
                color="secondary"
                onClick={() => navigate(workflow.primaryCta.path)}
              >
                {workflow.primaryCta.label}
              </Button>
              <Button
                variant="outlined"
                onClick={() => navigate(workflow.secondaryCta.path)}
                sx={{ color: "#FFFFFF", borderColor: "rgba(255,255,255,.45)", "&:hover": { borderColor: "#FFFFFF", bgcolor: "rgba(255,255,255,.1)" } }}
              >
                {workflow.secondaryCta.label}
              </Button>
            </Stack>
          </Stack>
        </Paper>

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
            {/* KPI Row matching Student Dashboard */}
            <Box
              sx={{
                display: "grid",
                gap: 2,
                gridTemplateColumns: {
                  xs: "1fr",
                  sm: isProctorRole ? "repeat(2, 1fr)" : "repeat(2, 1fr)",
                  md: isProctorRole ? "repeat(2, 1fr)" : "repeat(4, 1fr)",
                },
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
                    "&:hover": { transform: "translateY(-2px)", boxShadow: "0 8px 20px rgba(30,27,36,.08)" },
                  }}
                >
                  <CardContent>
                    <Typography variant="overline" color="text.secondary" sx={{ fontWeight: 700, letterSpacing: ".06em" }}>
                      {kpi.label}
                    </Typography>
                    <Typography
                      variant="h4"
                      sx={{
                        fontWeight: 800,
                        mt: 0.25,
                        color: kpi.accent === "success" ? "success.main" : kpi.accent === "warning" ? "warning.main" : "text.primary",
                      }}
                    >
                      {kpi.value}
                    </Typography>
                    <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>
                      {kpi.sub}
                    </Typography>
                  </CardContent>
                </Card>
              ))}
            </Box>

            {/* Stepper Workflow Card matching Student Dashboard */}
            <Paper variant="outlined" sx={{ p: { xs: 2, sm: 3 }, borderRadius: 3 }}>
              <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 2 }}>
                {workflow.title}
              </Typography>
              <Stepper activeStep={activeWorkflowStep} alternativeLabel>
                {workflow.steps.map((label) => (
                  <Step key={label}>
                    <StepLabel>{label}</StepLabel>
                  </Step>
                ))}
              </Stepper>
            </Paper>

            {/* Readiness card (non-proctor roles) */}
            {readiness && !isProctorRole && (
              <Card
                variant="outlined"
                sx={{
                  borderRadius: 3,
                  bgcolor: readiness.ready ? "#F0FDF4" : "#FFFBEB",
                  borderColor: readiness.ready ? "success.light" : "warning.light",
                }}
              >
                <CardContent>
                  <Stack spacing={1}>
                    <Stack direction="row" spacing={1} useFlexGap sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap" }}>
                      <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                        University Configuration Readiness
                      </Typography>
                      <Chip
                        size="small"
                        color={readiness.ready ? "success" : "warning"}
                        label={readiness.ready ? "READY FOR EXAMINATIONS" : `${readiness.missingPrerequisites.length} PREREQUISITE(S) PENDING`}
                      />
                    </Stack>
                    <Stack direction="row" spacing={0.75} useFlexGap sx={{ flexWrap: "wrap" }}>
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

            {/* Recommended Next Actions inside crisp white panel */}
            <Paper variant="outlined" sx={{ p: { xs: 2, sm: 3 }, borderRadius: 3 }}>
              <Stack
                direction="row"
                spacing={1}
                useFlexGap
                sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap", mb: 2 }}
              >
                <Typography variant="h6" sx={{ fontWeight: 700 }}>
                  Recommended Next Actions ({actions.length})
                </Typography>
                <Button size="small" onClick={() => navigate(workflow.primaryCta.path)}>
                  {workflow.primaryCta.label}
                </Button>
              </Stack>
              {actions.length === 0 ? (
                <Alert severity="success" variant="outlined">
                  All caught up! No pending approvals, missing configuration, or draft items currently require your action.
                </Alert>
              ) : (
                <Stack spacing={1.5}>
                  {actions.map((action) => (
                    <Box
                      key={action.actionCode}
                      sx={{
                        p: 2,
                        border: 1,
                        borderColor: action.priority === "HIGH" ? "success.light" : "divider",
                        borderRadius: 2.5,
                        bgcolor: action.priority === "HIGH" ? "rgba(22, 163, 74, 0.04)" : "background.paper",
                      }}
                    >
                      <Stack
                        direction={{ xs: "column", sm: "row" }}
                        spacing={1.5}
                        sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}
                      >
                        <Box>
                          <Stack direction="row" spacing={1} useFlexGap sx={{ alignItems: "center", flexWrap: "wrap", mb: 0.5 }}>
                            <Chip
                              size="small"
                              label={action.priority}
                              color={action.priority === "HIGH" ? "success" : action.priority === "MEDIUM" ? "warning" : "default"}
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
                          disabled={!action.enabled}
                          onClick={() => navigate(action.actionRoute)}
                          sx={{ flexShrink: 0 }}
                        >
                          Open →
                        </Button>
                      </Stack>
                    </Box>
                  ))}
                </Stack>
              )}
            </Paper>
          </>
        )}
      </Stack>
    </Container>
  );
}
