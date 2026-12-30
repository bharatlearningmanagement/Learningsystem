import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  Alert,
  Autocomplete,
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
  Tabs,
  TextField,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useAuthStore } from "../../shared/authStore";
import { canTransitionWorkflow, roleDisplayLabel } from "../../shared/roles";
import { useTenantStore } from "../../shared/tenantStore";
import { useUserDirectory } from "../../shared/useUserDirectory";
import PageGuideCard from "./PageGuideCard";
import PaginationBar from "./PaginationBar";
import RecordOwnershipDetails from "./RecordOwnershipDetails";
import WorkflowTimeline, { type WorkflowTimelineStep } from "./WorkflowTimeline";
import { UnifiedFilterToolbar } from "../../shared/query/UnifiedFilterToolbar";
import { useUnifiedQuery } from "../../shared/query/useUnifiedQuery";
import {
  inferTabFromFilters,
  syncApprovalTabFilters,
  type InboxTab,
} from "./approvalWorkflowFilters";

type Workflow = {
  id: string;
  entityType: string;
  entityId: string;
  currentStage: string;
  status: string;
  submittedBy: string;
  submittedAt: string;
  decidedBy: string | null;
  decidedAt: string | null;
  version: number;
};

type WorkflowHistory = {
  id: string;
  fromStage: string | null;
  toStage: string;
  action: string;
  actorId: string;
  actorRole: string | null;
  remarks: string | null;
  occurredAt: string;
};

const ENTITY_TYPES = ["QUESTION", "QUESTION_PAPER", "EXAMINATION", "ASSESSMENT_SCHEME", "ENROLMENT"];

const sectionSx = {
  py: { xs: 2.5, sm: 3.5 },
  px: { xs: 2.5, sm: 4 },
  bgcolor: "background.paper",
  border: 1,
  borderColor: "divider",
  borderRadius: 3,
  boxShadow: "0 4px 18px rgba(30,41,59,.045)",
};

function pendingWithLabel(stage: string, status: string): string {
  if (["APPROVED", "REJECTED", "CANCELLED", "WITHDRAWN"].includes(status)) return "Completed";
  switch (stage) {
    case "DEPARTMENT_REVIEW":
      return "Department Admin / HOD";
    case "EXAM_CONTROLLER_REVIEW":
      return "Exam Controller";
    case "UNIVERSITY_ADMIN_APPROVAL":
      return "University Admin";
    case "RETURNED":
      return "Submitter (Correction Required)";
    default:
      return stage.replaceAll("_", " ");
  }
}

export default function ApprovalWorkflowsPage() {
  const role = useAuthStore((s) => s.role);
  const currentUserId = useAuthStore((s) => s.userId);
  const activeUniversityName = useTenantStore((s) => s.activeUniversityName);
  const canTransition = canTransitionWorkflow(role);
  const { resolveActor } = useUserDirectory();

  const [tab, setTab] = useState<InboxTab>("approvals");
  const [workflows, setWorkflows] = useState<Workflow[]>([]);
  const [filterType, setFilterType] = useState("");
  const [selected, setSelected] = useState<Workflow | null>(null);
  const [history, setHistory] = useState<WorkflowHistory[]>([]);

  const [submitType, setSubmitType] = useState("QUESTION_PAPER");
  const [submitEntityId, setSubmitEntityId] = useState("");
  const [submitRemarks, setSubmitRemarks] = useState("");
  const [remarks, setRemarks] = useState("");

  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const uq = useUnifiedQuery<Workflow>({
    pageKey: "academic-approvals",
    moduleKey: "approvals",
    resourceKey: "academic-approvals",
    endpointBase: "/v1/academic/approvals",
    exportJobBase: "/v1/exports/jobs",
    initialPageSize: 20,
  });

  const didInitTabFilterRef = useRef(false);
  useEffect(() => {
    if (didInitTabFilterRef.current) return;
    didInitTabFilterRef.current = true;
    const inferred = inferTabFromFilters(uq.filters);
    if (inferred) {
      setTab(inferred);
    } else {
      uq.applyFilters(syncApprovalTabFilters(uq.filters, tab, currentUserId));
    }
    const existingType = uq.filters.find((f) => f.field === "entityType" && f.operator === "EQUALS");
    if (existingType && typeof existingType.value === "string") {
      setFilterType(existingType.value);
    }
  }, [uq, tab, currentUserId]);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const { data } = await api.get<Workflow[]>("/v1/academic/approvals", {
        params: {
          entityType: filterType || undefined,
        },
      });
      setWorkflows(data);
    } catch (reason) {
      setError((reason as ApiError).message || "Could not load approval workflows.");
    } finally {
      setLoading(false);
    }
  }, [filterType]);

  useEffect(() => {
    void load();
  }, [load]);

  const inspect = async (wf: Workflow) => {
    setSelected(wf);
    setRemarks("");
    try {
      const { data } = await api.get<WorkflowHistory[]>(`/v1/academic/approvals/${wf.id}/history`);
      setHistory(data);
    } catch (reason) {
      setError((reason as ApiError).message || "Could not load workflow history.");
    }
  };

  const submitNew = async () => {
    if (!submitEntityId.trim()) {
      setError("Enter the target entity UUID.");
      return;
    }
    setBusy(true);
    setError("");
    setSuccess("");
    try {
      await api.post("/v1/academic/approvals", {
        entityType: submitType,
        entityId: submitEntityId.trim(),
        remarks: submitRemarks.trim() || null,
      });
      setSubmitEntityId("");
      setSubmitRemarks("");
      setSuccess("Submitted for multi-stage approval.");
      await Promise.all([load(), uq.refresh()]);
    } catch (reason) {
      setError((reason as ApiError).message || "Could not submit workflow.");
    } finally {
      setBusy(false);
    }
  };

  const transition = async (action: "REVIEWED" | "APPROVED" | "RETURNED" | "REJECTED") => {
    if (!selected) return;
    if ((action === "REJECTED" || action === "RETURNED") && !remarks.trim()) {
      setError(
        action === "REJECTED"
          ? "Remarks are required when rejecting."
          : "A reason is required when returning for correction.",
      );
      return;
    }
    setBusy(true);
    setError("");
    setSuccess("");
    try {
      const { data } = await api.post<Workflow>(`/v1/academic/approvals/${selected.id}/transition`, {
        version: selected.version,
        action,
        remarks: remarks.trim() || null,
      });
      setSuccess(`Workflow moved to ${data.currentStage.replaceAll("_", " ")} (${data.status}).`);
      await Promise.all([load(), uq.refresh()]);
      await inspect(data);
    } catch (reason) {
      setError((reason as ApiError).message || "Could not transition workflow.");
    } finally {
      setBusy(false);
    }
  };

  const counts = useMemo(
    () => ({
      approvals: workflows.filter((w) => ["PENDING", "IN_REVIEW"].includes(w.status)).length,
      submissions: workflows.filter((w) => currentUserId && w.submittedBy === currentUserId).length,
      returned: workflows.filter((w) => ["RETURNED", "CHANGES_REQUESTED"].includes(w.status)).length,
      history: workflows.filter((w) =>
        ["APPROVED", "REJECTED", "CANCELLED", "WITHDRAWN"].includes(w.status),
      ).length,
    }),
    [workflows, currentUserId],
  );

  const selectedTimelineSteps: WorkflowTimelineStep[] = useMemo(() => {
    if (!selected) return [];
    const executed: WorkflowTimelineStep[] = history
      .slice()
      .reverse()
      .map((h, idx) => {
        const actor = resolveActor(h.actorId, h.actorRole);
        return {
          stepNumber: idx + 1,
          stepName: h.toStage.replaceAll("_", " "),
          performedByName: actor?.name ?? h.actorId,
          performedByEmail: actor?.email,
          performedByRole: h.actorRole ? roleDisplayLabel(h.actorRole) : actor?.roleLabel,
          action: h.action,
          timestamp: h.occurredAt,
          comments: h.remarks,
          status:
            h.action === "REJECTED"
              ? "REJECTED"
              : h.action === "RETURNED" || h.action === "CHANGES_REQUESTED"
                ? "RETURNED"
                : "COMPLETED",
        };
      });
    if (["PENDING", "IN_REVIEW"].includes(selected.status)) {
      executed.push({
        stepNumber: executed.length + 1,
        stepName: selected.currentStage.replaceAll("_", " "),
        assignedRole: pendingWithLabel(selected.currentStage, selected.status),
        status: "PENDING",
      });
    }
    return executed;
  }, [selected, history, resolveActor]);

  const selectedSubmitter = resolveActor(selected?.submittedBy);
  const selectedDecider = resolveActor(selected?.decidedBy);
  const latestReview = history.find((h) => h.action === "REVIEWED");
  const selectedReviewer = resolveActor(latestReview?.actorId, latestReview?.actorRole);
  const latestHistory = history[0];

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Stack spacing={3}>
        <Box
          sx={{
            py: { xs: 2.5, sm: 3.5 },
            px: { xs: 2.5, sm: 4 },
            borderRadius: 4,
            border: "none",
            background: "linear-gradient(135deg, #18181B 0%, #450A0A 55%, #991B1B 100%)", color: "#FFFFFF", boxShadow: "0 10px 28px rgba(24,24,27,.16)",
          }}
        >
          <Typography variant="overline" sx={{ color: "#FDE68A", fontWeight: 700, letterSpacing: ".08em" }}>
            My Work · Multi-Stage Governance
          </Typography>
          <Typography variant="h4" component="h1" sx={{ fontWeight: 800, color: "#FFFFFF" }}>
            Approval Workflows &amp; Inbox
          </Typography>
          <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
            Track who created, submitted, reviewed, and approved each record across Department Review → Exam Controller Review → University Admin Approval.
          </Typography>
        </Box>

        <PageGuideCard
          title="How Approval Workflows Work & Who Can Approve"
          purpose="Central inbox to review, return for correction (with mandatory reason), reject (with mandatory remarks), or approve examinations, question papers, blueprints, and academic records."
          rules="Self-approval is strictly prohibited. Workflows progress through Department Review → Exam Controller Review → University Admin Approval with an append-only timeline."
          approvers="Department Admin, Exam Controller, or University Admin (independent of the submitter)."
        />
        {error && (
          <Alert severity="error" onClose={() => setError("")}>
            {error}
          </Alert>
        )}
        {success && (
          <Alert severity="success" onClose={() => setSuccess("")}>
            {success}
          </Alert>
        )}

        <Box sx={{ display: "grid", gap: 1.5, gridTemplateColumns: { xs: "1fr 1fr", md: "repeat(4, 1fr)" } }}>
          {[
            { label: "Pending Approvals", value: counts.approvals, color: "warning.main" },
            { label: "My Submissions", value: counts.submissions, color: "primary.main" },
            { label: "Returned for Correction", value: counts.returned, color: "error.main" },
            { label: "Completed History", value: counts.history, color: "success.main" },
          ].map((card) => (
            <Paper key={card.label} variant="outlined" sx={{ p: 2, borderRadius: 3 }}>
              <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                {card.label}
              </Typography>
              <Typography variant="h4" sx={{ fontWeight: 800, color: card.color, mt: 0.25 }}>
                {card.value}
              </Typography>
            </Paper>
          ))}
        </Box>

        <Paper sx={sectionSx}>
          <Typography variant="h6" sx={{ mb: 2 }}>
            Submit item for approval
          </Typography>
          <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "center" } }}>
            <TextField
              select
              label="Entity type"
              value={submitType}
              sx={{ minWidth: 200 }}
              onChange={(e) => setSubmitType(e.target.value)}
            >
              {ENTITY_TYPES.map((t) => (
                <MenuItem key={t} value={t}>
                  {t}
                </MenuItem>
              ))}
            </TextField>
            <Autocomplete
              freeSolo
              fullWidth
              options={workflows.filter((w) => !submitType || w.entityType === submitType)}
              getOptionLabel={(opt) => (typeof opt === "string" ? opt : opt.entityId)}
              value={workflows.find((w) => w.entityId === submitEntityId) ?? (submitEntityId || null)}
              onInputChange={(_, newInput, reason) => {
                if (reason === "input") setSubmitEntityId(newInput);
                if (reason === "clear") setSubmitEntityId("");
              }}
              onChange={(_, val) => {
                if (typeof val === "string") setSubmitEntityId(val.trim());
                else if (val) setSubmitEntityId(val.entityId);
                else setSubmitEntityId("");
              }}
              renderOption={(props, opt) => {
                const { key, ...rest } = props;
                return (
                  <Box component="li" key={key} {...rest} sx={{ display: "flex", justifyContent: "space-between", gap: 1 }}>
                    <Typography variant="body2" sx={{ fontFamily: "ui-monospace, monospace", fontWeight: 700 }} noWrap>
                      {opt.entityId}
                    </Typography>
                    <Stack direction="row" spacing={0.5}>
                      <Chip size="small" label={opt.currentStage} variant="outlined" />
                      <Chip size="small" label={opt.status} />
                    </Stack>
                  </Box>
                );
              }}
              renderInput={(params) => (
                <TextField
                  {...params}
                  fullWidth
                  label="Entity UUID (select existing or paste new)"
                  placeholder="Select workflow entity or paste UUID"
                />
              )}
            />
            <TextField
              fullWidth
              label="Remarks (optional)"
              value={submitRemarks}
              onChange={(e) => setSubmitRemarks(e.target.value)}
            />
            <Button variant="contained" disabled={busy} onClick={() => void submitNew()}>
              Submit
            </Button>
          </Stack>
        </Paper>

        <Paper sx={sectionSx}>
          <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ mb: 1.5, alignItems: { sm: "center" } }}>
            <Tabs
              value={tab}
              onChange={(_, val: InboxTab) => {
                setTab(val);
                uq.applyFilters(syncApprovalTabFilters(uq.filters, val, currentUserId));
              }}
              variant="scrollable"
              scrollButtons="auto"
              sx={{ flexGrow: 1 }}
            >
              <Tab value="approvals" label={`My Approvals (${counts.approvals})`} />
              <Tab value="submissions" label={`My Submissions (${counts.submissions})`} />
              <Tab value="returned" label={`Returned (${counts.returned})`} />
              <Tab value="history" label={`Approval History (${counts.history})`} />
            </Tabs>
            <TextField
              select
              size="small"
              label="Module / Type"
              value={filterType}
              sx={{ minWidth: 180 }}
              onChange={(e) => {
                const nextType = e.target.value;
                setFilterType(nextType);
                uq.upsertQuickFilter("entityType", "EQUALS", nextType);
              }}
            >
              <MenuItem value="">All</MenuItem>
              {ENTITY_TYPES.map((t) => (
                <MenuItem key={t} value={t}>
                  {t}
                </MenuItem>
              ))}
            </TextField>
            <Button size="small" onClick={() => { void load(); void uq.refresh(); }} disabled={loading}>
              Refresh
            </Button>
          </Stack>

          <Box sx={{ mb: 2 }}>
            <UnifiedFilterToolbar
              metadata={uq.metadata}
              searchInput={uq.searchInput}
              onSearchInputChange={uq.setSearchInput}
              onSearchSubmit={uq.submitSearchNow}
              filters={uq.filters}
              combinator={uq.combinator}
              onApplyFilters={(nextFilters, nextCombinator) => {
                const typeFilter = nextFilters.find((f) => f.field === "entityType" && f.operator === "EQUALS");
                setFilterType(typeof typeFilter?.value === "string" ? typeFilter.value : "");
                uq.applyFilters(nextFilters, nextCombinator);
              }}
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
              onClearAll={() => {
                setFilterType("");
                uq.clearAll();
              }}
              onRefresh={() => {
                void uq.refresh();
                void load();
              }}
              presets={uq.presets}
              activePresetId={uq.activePresetId}
              onApplyPreset={uq.applyPreset}
              onSavePreset={uq.savePreset}
              onDeletePreset={uq.deletePreset}
              onSetDefaultPreset={uq.setDefaultPreset}
              onExport={uq.runExport}
              placeholder="Search approval type, stage, status, entity ID..."
            />
          </Box>

          {uq.loading ? (
            <Box sx={{ py: 3, display: "flex", justifyContent: "center" }}>
              <CircularProgress size={28} />
            </Box>
          ) : uq.rows.length === 0 ? (
            <Typography color="text.secondary">No approval workflows match the current search and filter criteria.</Typography>
          ) : (
            <>
              <Stack spacing={1.25}>
                {uq.rows.map((wf) => {
                  const submitter = resolveActor(wf.submittedBy);
                  return (
                    <Box
                      key={wf.id}
                      sx={{
                        p: 1.75,
                        border: 1,
                        borderRadius: 2,
                        borderColor: selected?.id === wf.id || uq.selectedIds.includes(wf.id) ? "primary.main" : "divider",
                      }}
                    >
                      <Stack
                        direction={{ xs: "column", sm: "row" }}
                        spacing={1}
                        sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}
                      >
                        <Stack direction="row" spacing={1} sx={{ alignItems: "center", minWidth: 0 }}>
                          <Checkbox
                            size="small"
                            checked={uq.selectedIds.includes(wf.id)}
                            onChange={() => uq.toggleSelectId(wf.id)}
                            slotProps={{ input: { "aria-label": `Select workflow ${wf.entityId}` } }}
                          />
                          <Box sx={{ overflowWrap: "anywhere" }}>
                            <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap", mb: 0.5 }}>
                              <Chip size="small" label={wf.entityType} variant="outlined" />
                              <Chip size="small" color="info" label={wf.currentStage.replaceAll("_", " ")} />
                              <Chip
                                size="small"
                                label={wf.status}
                                color={
                                  wf.status === "APPROVED"
                                    ? "success"
                                    : wf.status === "REJECTED" || wf.status === "RETURNED"
                                      ? "error"
                                      : "warning"
                                }
                              />
                            </Stack>
                            <Typography variant="body2">
                              Submitted by <strong>{submitter?.name ?? wf.submittedBy}</strong>
                              {submitter?.roleLabel && submitter.roleLabel !== "—" ? ` (${submitter.roleLabel})` : ""}
                              {" · "}
                              {new Date(wf.submittedAt).toLocaleString()}
                            </Typography>
                            <Typography variant="caption" color="text.secondary">
                              Pending with: <strong>{pendingWithLabel(wf.currentStage, wf.status)}</strong> · Ref: {wf.entityId}
                            </Typography>
                          </Box>
                        </Stack>
                        <Button size="small" variant="outlined" onClick={() => void inspect(wf)}>
                          View details &amp; timeline
                        </Button>
                      </Stack>
                    </Box>
                  );
                })}
              </Stack>
              <PaginationBar
                totalItems={uq.totalElements}
                page={uq.page}
                pageSize={uq.size}
                onPageChange={uq.setPage}
                onPageSizeChange={uq.setSize}
                pageSizeOptions={[10, 20, 50, 100]}
              />
            </>
          )}
        </Paper>

        {selected && (
          <Paper sx={sectionSx}>
            <Stack spacing={2}>
              <Stack direction={{ xs: "column", sm: "row" }} sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
                <Typography variant="h6">
                  {selected.entityType} — {selected.currentStage.replaceAll("_", " ")} ({selected.status})
                </Typography>
                <Button size="small" onClick={() => setSelected(null)}>
                  Close
                </Button>
              </Stack>

              <RecordOwnershipDetails
                universityName={activeUniversityName || undefined}
                currentStatus={selected.status}
                currentStage={selected.currentStage}
                pendingWith={pendingWithLabel(selected.currentStage, selected.status)}
                submittedBy={
                  selectedSubmitter
                    ? { actor: selectedSubmitter, timestamp: selected.submittedAt }
                    : undefined
                }
                reviewedBy={
                  selectedReviewer && latestReview
                    ? {
                        actor: selectedReviewer,
                        timestamp: latestReview.occurredAt,
                        comments: latestReview.remarks,
                      }
                    : undefined
                }
                approvedBy={
                  selectedDecider
                    ? { actor: selectedDecider, timestamp: selected.decidedAt }
                    : undefined
                }
                lastAction={
                  latestHistory
                    ? {
                        action: latestHistory.action,
                        performedBy: resolveActor(latestHistory.actorId, latestHistory.actorRole),
                        timestamp: latestHistory.occurredAt,
                        comments: latestHistory.remarks,
                      }
                    : null
                }
              />

              {["PENDING", "IN_REVIEW", "RETURNED"].includes(selected.status) && canTransition && (
                <>
                  <TextField
                    fullWidth
                    multiline
                    minRows={2}
                    label="Comments / remarks (optional for approve, required for return or reject)"
                    value={remarks}
                    onChange={(e) => setRemarks(e.target.value)}
                  />
                  <Stack direction="row" spacing={1} sx={{ flexWrap: "wrap" }}>
                    {(selected.currentStage === "DEPARTMENT_REVIEW" ||
                      selected.currentStage === "EXAM_CONTROLLER_REVIEW") && (
                      <Button variant="contained" disabled={busy} onClick={() => void transition("REVIEWED")}>
                        Advance review
                      </Button>
                    )}
                    <Button variant="contained" color="success" disabled={busy} onClick={() => void transition("APPROVED")}>
                      Approve &amp; publish
                    </Button>
                    <Button variant="outlined" color="warning" disabled={busy} onClick={() => void transition("RETURNED")}>
                      Return for correction
                    </Button>
                    <Button variant="outlined" color="error" disabled={busy} onClick={() => void transition("REJECTED")}>
                      Reject
                    </Button>
                  </Stack>
                </>
              )}
              {["PENDING", "IN_REVIEW", "RETURNED"].includes(selected.status) && !canTransition && (
                <Alert severity="info">
                  Awaiting action by an authorised approver (Department Admin, Exam Controller, or University Admin).
                </Alert>
              )}

              <WorkflowTimeline
                title="Workflow Approval Journey"
                steps={selectedTimelineSteps}
                currentStatus={selected.status}
                currentStage={selected.currentStage}
                pendingWith={pendingWithLabel(selected.currentStage, selected.status)}
                submittedBy={selectedSubmitter}
                submittedAt={selected.submittedAt}
              />
            </Stack>
          </Paper>
        )}
      </Stack>
    </Container>
  );
}