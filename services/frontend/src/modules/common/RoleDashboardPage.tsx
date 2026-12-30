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
import { IIMTU_NAME, iimtuDisplayName } from "../../shared/brandConfig";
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

type AdmissionDashboardSummary = {
  totalApplications: number;
  drafts: number;
  submittedToTeamLeader: number;
  correctionRequested: number;
  forwardedToConsultant: number;
  forwardedToDepartment: number;
  approvedLockedForFee: number;
  rejected: number;
};

type PendingAdmissionItem = {
  id: string;
  applicationRef: string;
  enrollmentNumber: string | null;
  applicantName: string;
  applicantEmail: string;
  currentStep: number;
  status: string;
  lockedForFeePayment: boolean;
};

function getAdmissionRoute(role: string | null): string | null {
  switch (role) {
    case "DEPARTMENT":
    case "DEPARTMENT_ADMIN":
      return "/department/admissions";
    case "CONSULTANT":
      return "/consultant/admissions";
    case "TEAMLEADER":
      return "/teamleader/admissions";
    case "VENDOR":
      return "/vendor/admissions";
    case "PLATFORM_SUPER_ADMIN":
    case "SUPER_ADMIN":
    case "MULTI_UNIVERSITY_ADMIN":
    case "UNIVERSITY_ADMIN":
    case "ADMIN":
      return "/admin/admissions";
    default:
      return null;
  }
}

function formatAdmissionStatus(status: string): string {
  return status.replace(/_/g, " ");
}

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
      steps: ["Configure departments", "Manage users & roles", "Review assigned approvals", "Track exam readiness"],
      primaryCta: { label: "Department Management", path: "/admin/departments" },
      secondaryCta: { label: "User Management", path: "/admin/users" },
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
  const rawActiveUniversityName = useTenantStore((s) => s.activeUniversityName);
  const activeUniversityName = iimtuDisplayName(rawActiveUniversityName);
  const authRole = useAuthStore((s) => s.role);

  const [summary, setSummary] = useState<DashboardSummary | null>(null);
  const [actions, setActions] = useState<NextAction[]>([]);
  const [readiness, setReadiness] = useState<ReadinessResult | null>(null);
  const [admissionSummary, setAdmissionSummary] = useState<AdmissionDashboardSummary | null>(null);
  const [pendingAdmissions, setPendingAdmissions] = useState<PendingAdmissionItem[]>([]);
  const [circularTab, setCircularTab] = useState<"exam" | "admission" | "accreditation">("exam");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const admissionRoute = getAdmissionRoute(authRole);

  useEffect(() => {
    setLoading(true);
    setError("");
    const loadAdmissions = Boolean(admissionRoute && activeUniversityId);
    Promise.all([
      api.get<DashboardSummary>("/v1/dashboard/summary"),
      api.get<NextAction[]>("/v1/dashboard/actions"),
      api.get<ReadinessResult>("/v1/dashboard/readiness/university").catch(() => ({ data: null })),
      loadAdmissions
        ? api.get<AdmissionDashboardSummary>("/v1/admissions/dashboard").catch(() => ({ data: null }))
        : Promise.resolve({ data: null }),
      loadAdmissions
        ? api.get<PendingAdmissionItem[]>("/v1/admissions/verifications/pending").catch(() => ({ data: [] as PendingAdmissionItem[] }))
        : Promise.resolve({ data: [] as PendingAdmissionItem[] }),
    ])
      .then(([sRes, aRes, rRes, admRes, pendingRes]) => {
        setSummary(sRes.data);
        setActions(aRes.data);
        setReadiness(rRes.data);
        setAdmissionSummary(admRes.data);
        setPendingAdmissions(pendingRes.data ?? []);
      })
      .catch((reason) => {
        setError((reason as ApiError).message || "Dashboard data could not be loaded.");
      })
      .finally(() => setLoading(false));
  }, [activeUniversityId, admissionRoute]);

  const effectiveRole = authRole ?? summary?.role ?? null;
  const isProctorRole = effectiveRole === "PROCTOR" || effectiveRole === "INVIGILATOR";
  const isDeptRole = effectiveRole === "DEPARTMENT" || effectiveRole === "DEPARTMENT_ADMIN" || effectiveRole === "FACULTY";
  const routePrefix = isDeptRole ? "/department" : "/admin";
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
            route: routePrefix,
            accent: summary.publishedExams > 0 ? "success" : "default",
          },
          {
            label: "Pending Approvals",
            value: summary.pendingApprovals,
            sub: summary.pendingApprovals > 0 ? "Awaiting review" : "All caught up",
            route: `${routePrefix}/approvals`,
            accent: summary.pendingApprovals > 0 ? "warning" : "default",
          },
          {
            label: "Active Departments",
            value: summary.departments,
            sub: `${summary.subjects} active subject${summary.subjects === 1 ? "" : "s"}`,
            route: `${routePrefix}/departments`,
          },
          {
            label: "Question Bank",
            value: summary.publishedQuestions,
            sub: `${summary.draftQuestions} draft · ${summary.blueprintsPending} draft blueprint${summary.blueprintsPending === 1 ? "" : "s"}`,
            route: `${routePrefix}/question-bank`,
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
            position: "relative",
            overflow: "hidden",
            py: { xs: 2.5, sm: 3.5 },
            px: { xs: 2.5, sm: 4 },
            borderRadius: 4,
            color: "#FFFFFF",
            background: "linear-gradient(135deg, #18181B 0%, #450A0A 55%, #991B1B 100%)",
            boxShadow: "0 12px 32px rgba(24,24,27,.18)",
          }}
        >
          <Box
            aria-hidden="true"
            className="emums-ambient-glow"
            sx={{
              position: "absolute",
              top: "-80px",
              right: "-60px",
              width: 280,
              height: 280,
              borderRadius: "50%",
              background: "radial-gradient(circle, rgba(200,16,46,0.38) 0%, rgba(244,162,46,0.18) 48%, rgba(200,16,46,0) 72%)",
              pointerEvents: "none",
            }}
          />
          <Stack
            direction={{ xs: "column", md: "row" }}
            spacing={2}
            sx={{ alignItems: { md: "center" }, justifyContent: "space-between" }}
          >
            <Box>
              <Typography
                variant="overline"
                sx={{ color: "#FDE68A", letterSpacing: 1.4, fontWeight: 700 }}
              >
                {effectiveRole ? `${roleDisplayLabel(effectiveRole)} Dashboard` : "Role Dashboard"}
              </Typography>
              <Typography variant="h4" component="h1" sx={{ fontWeight: 800, mt: 0.5, color: "#FFFFFF" }}>
                {activeUniversityName || IIMTU_NAME}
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
            <Paper variant="outlined" sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3 }}>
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
                <CardContent sx={{ py: { xs: 2.5, sm: 3 }, px: { xs: 2.5, sm: 4 } }}>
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

            {/* Student Admission Overview (Steps 1–7) for authorised roles */}
            {admissionRoute && admissionSummary && (
              <Paper variant="outlined" sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3 }}>
                <Stack
                  direction={{ xs: "column", sm: "row" }}
                  spacing={1.5}
                  sx={{ alignItems: { sm: "center" }, justifyContent: "space-between", mb: 2 }}
                >
                  <Box>
                    <Typography variant="h6" sx={{ fontWeight: 700 }}>
                      Student Admissions Overview (Steps 1–7)
                    </Typography>
                    <Typography variant="body2" color="text.secondary">
                      Live admission pipeline for {activeUniversityName || "your university"}. Step 7 locks approved records for fee payment; academic enrolment is managed separately.
                    </Typography>
                  </Box>
                  <Button
                    variant="contained"
                    color="secondary"
                    onClick={() => navigate(admissionRoute)}
                    sx={{ flexShrink: 0 }}
                  >
                    Open Admissions →
                  </Button>
                </Stack>

                <Box
                  sx={{
                    display: "grid",
                    gap: 1.5,
                    gridTemplateColumns: { xs: "1fr", sm: "repeat(2, 1fr)", md: "repeat(4, 1fr)" },
                    mb: 2.5,
                  }}
                >
                  <Card variant="outlined" sx={{ borderRadius: 2.5, cursor: "pointer" }} onClick={() => navigate(admissionRoute)}>
                    <CardContent sx={{ py: 1.75, "&:last-child": { pb: 1.75 } }}>
                      <Typography variant="overline" color="text.secondary" sx={{ fontWeight: 700 }}>
                        Total Applications
                      </Typography>
                      <Typography variant="h5" sx={{ fontWeight: 800 }}>
                        {admissionSummary.totalApplications}
                      </Typography>
                      <Typography variant="caption" color="text.secondary">
                        {admissionSummary.drafts} draft · {admissionSummary.correctionRequested} correction
                      </Typography>
                    </CardContent>
                  </Card>
                  <Card variant="outlined" sx={{ borderRadius: 2.5, cursor: "pointer" }} onClick={() => navigate(admissionRoute)}>
                    <CardContent sx={{ py: 1.75, "&:last-child": { pb: 1.75 } }}>
                      <Typography variant="overline" color="text.secondary" sx={{ fontWeight: 700 }}>
                        In Review (Steps 5–6)
                      </Typography>
                      <Typography variant="h5" sx={{ fontWeight: 800, color: "primary.main" }}>
                        {admissionSummary.submittedToTeamLeader + admissionSummary.forwardedToConsultant}
                      </Typography>
                      <Typography variant="caption" color="text.secondary">
                        {admissionSummary.submittedToTeamLeader} TL · {admissionSummary.forwardedToConsultant} Consultant
                      </Typography>
                    </CardContent>
                  </Card>
                  <Card variant="outlined" sx={{ borderRadius: 2.5, cursor: "pointer" }} onClick={() => navigate(admissionRoute)}>
                    <CardContent sx={{ py: 1.75, "&:last-child": { pb: 1.75 } }}>
                      <Typography variant="overline" color="text.secondary" sx={{ fontWeight: 700 }}>
                        Pending Dept Verify (Step 7)
                      </Typography>
                      <Typography
                        variant="h5"
                        sx={{
                          fontWeight: 800,
                          color: admissionSummary.forwardedToDepartment > 0 ? "warning.main" : "text.primary",
                        }}
                      >
                        {admissionSummary.forwardedToDepartment}
                      </Typography>
                      <Typography variant="caption" color="text.secondary">
                        Awaiting department decision
                      </Typography>
                    </CardContent>
                  </Card>
                  <Card variant="outlined" sx={{ borderRadius: 2.5, cursor: "pointer" }} onClick={() => navigate(admissionRoute)}>
                    <CardContent sx={{ py: 1.75, "&:last-child": { pb: 1.75 } }}>
                      <Typography variant="overline" color="text.secondary" sx={{ fontWeight: 700 }}>
                        Approved & Locked
                      </Typography>
                      <Typography variant="h5" sx={{ fontWeight: 800, color: "success.main" }}>
                        {admissionSummary.approvedLockedForFee}
                      </Typography>
                      <Typography variant="caption" color="text.secondary">
                        {admissionSummary.rejected} rejected · Ready for fee payment
                      </Typography>
                    </CardContent>
                  </Card>
                </Box>

                <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1 }}>
                  Awaiting Your Action ({pendingAdmissions.length})
                </Typography>
                {pendingAdmissions.length === 0 ? (
                  <Alert severity="info" variant="outlined">
                    No admission applications are currently awaiting your verification step.
                  </Alert>
                ) : (
                  <Stack spacing={1}>
                    {pendingAdmissions.slice(0, 5).map((item) => (
                      <Box
                        key={item.id}
                        sx={{
                          p: 1.5,
                          border: 1,
                          borderColor: "divider",
                          borderRadius: 2,
                          display: "flex",
                          flexDirection: { xs: "column", sm: "row" },
                          alignItems: { sm: "center" },
                          justifyContent: "space-between",
                          gap: 1,
                        }}
                      >
                        <Box>
                          <Stack direction="row" spacing={1} useFlexGap sx={{ alignItems: "center", flexWrap: "wrap" }}>
                            <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                              {item.applicantName}
                            </Typography>
                            <Chip size="small" label={item.applicationRef} variant="outlined" />
                            <Chip size="small" color="primary" label={formatAdmissionStatus(item.status)} />
                          </Stack>
                          <Typography variant="caption" color="text.secondary">
                            {item.applicantEmail} · Step {item.currentStep}/7
                            {item.enrollmentNumber ? ` · Enrollment No.: ${item.enrollmentNumber}` : ""}
                          </Typography>
                        </Box>
                        <Button size="small" variant="outlined" onClick={() => navigate(admissionRoute)} sx={{ flexShrink: 0 }}>
                          Review
                        </Button>
                      </Box>
                    ))}
                  </Stack>
                )}
              </Paper>
            )}

            {/* Recommended Next Actions inside crisp white panel */}
            <Paper variant="outlined" sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3 }}>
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
                          onClick={() => {
                            const target = isDeptRole && action.actionRoute.startsWith("/admin")
                              ? action.actionRoute.replace(/^\/admin/, "/department")
                              : action.actionRoute;
                            navigate(target);
                          }}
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

            {/* Interactive IIMT University Circulars & Notices (inspired by iimtu.edu.in) */}
            <Paper variant="outlined" sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3 }}>
              <Stack
                direction={{ xs: "column", sm: "row" }}
                spacing={1.5}
                sx={{ alignItems: { sm: "center" }, justifyContent: "space-between", mb: 2 }}
              >
                <Box>
                  <Typography variant="h6" sx={{ fontWeight: 700 }}>
                    University Circulars &amp; Announcements
                  </Typography>
                  <Typography variant="body2" color="text.secondary">
                    Switch categories to inspect active examination notices, admissions rules, and accreditations.
                  </Typography>
                </Box>
                <Stack direction="row" spacing={0.75} useFlexGap sx={{ flexWrap: "wrap" }}>
                  {[
                    { id: "exam" as const, label: "Examination Circulars" },
                    { id: "admission" as const, label: "Admissions 2026-27" },
                    { id: "accreditation" as const, label: "Rankings & NAAC" },
                  ].map((tab) => (
                    <Button
                      key={tab.id}
                      size="small"
                      variant={circularTab === tab.id ? "contained" : "outlined"}
                      onClick={() => setCircularTab(tab.id)}
                      sx={{ borderRadius: 999, minHeight: 32, px: 1.75 }}
                    >
                      {tab.label}
                    </Button>
                  ))}
                </Stack>
              </Stack>

              <Box key={circularTab} className="emums-fade-in" sx={{ display: "grid", gap: 1.5, gridTemplateColumns: { xs: "1fr", md: "repeat(3, 1fr)" } }}>
                {(circularTab === "exam"
                  ? [
                      { date: "ACTIVE 2026-27", title: "Live Proctoring & Admit Verification", desc: "Pre-exam room 360° checks, admit card verification, and monitoring policies are active." },
                      { date: "DEPARTMENT POLICY", title: "Question Paper Blueprint Governance", desc: "All draft examinations require approved blueprints and controller sign-off prior to publication." },
                      { date: "EVIDENCE INTEGRITY", title: "Immutable Audit & Incident Reviews", desc: "All monitoring observations require authorised human review and institutional policy citations." },
                    ]
                  : circularTab === "admission"
                    ? [
                        { date: "STEPS 1–4", title: "Vendor Draft & Document Upload", desc: "Vendors create applicant leads and upload verified PDF/JPG/PNG supporting records." },
                        { date: "STEPS 5–6", title: "Team Leader & Consultant Review", desc: "Multi-stage review with correction requests and verified document additions." },
                        { date: "STEP 7 LOCK", title: "Department Final Verification", desc: "Assigns official Enrollment Number and locks record cleanly for fee payment." },
                      ]
                    : [
                        { date: "NAAC 'A' GRADE", title: "UGC Section 2(f) & 12B Approved", desc: "Recognised university standard across engineering, management, law, pharmacy, and sciences." },
                        { date: "WURI 2026 #1", title: "#1 Innovation University in India", desc: "Ranked #1 in India and #4 globally in WURI 2026 World University Rankings." },
                        { date: "IIRF 2025 #1", title: "#1 Rising University in UP", desc: "Supported by 2,500+ recruiting partners and 4,000+ student placement offers." },
                      ]
                ).map((notice) => (
                  <Box
                    key={notice.title}
                    sx={{
                      p: 2,
                      borderRadius: 2.5,
                      border: "1px solid #E5E5E5",
                      bgcolor: "#FAF8F7",
                      transition: "border-color 180ms ease, background-color 180ms ease",
                      "&:hover": { borderColor: "#C8102E", bgcolor: "#FEF2F2" },
                    }}
                  >
                    <Chip
                      size="small"
                      label={notice.date}
                      sx={{ mb: 1, height: 22, fontSize: "0.68rem", fontWeight: 700, bgcolor: "#C8102E", color: "#FFFFFF" }}
                    />
                    <Typography variant="subtitle2" sx={{ fontWeight: 700, color: "#18181B" }}>
                      {notice.title}
                    </Typography>
                    <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5, fontSize: "0.82rem" }}>
                      {notice.desc}
                    </Typography>
                  </Box>
                ))}
              </Box>
            </Paper>
          </>
        )}
      </Stack>
    </Container>
  );
}
