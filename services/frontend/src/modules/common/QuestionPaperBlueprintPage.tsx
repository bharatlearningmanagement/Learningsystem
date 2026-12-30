import { useCallback, useEffect, useState } from "react";
import {
  Alert, Box, Button, Card, Checkbox, Chip, Container, MenuItem, Stack, Step, StepLabel, Stepper,
  Table, TableBody, TableCell, TableHead, TableRow, TextField, Tooltip, Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useAuthStore } from "../../shared/authStore";
import { canApproveExams } from "../../shared/roles";
import { useTenantStore } from "../../shared/tenantStore";
import PaginationBar from "./PaginationBar";
import PageGuideCard from "./PageGuideCard";
import SmartCodeAutocomplete from "../../shared/SmartCodeAutocomplete";
import ApprovalActionDialog from "./ApprovalActionDialog";
import RecordOwnershipDetails from "./RecordOwnershipDetails";
import { useUserDirectory } from "../../shared/useUserDirectory";
import { UnifiedFilterToolbar } from "../../shared/query/UnifiedFilterToolbar";
import { useUnifiedQuery } from "../../shared/query/useUnifiedQuery";

type SectionDraft = {
  sectionName: string;
  sequenceNo: number;
  questionType: string;
  questionQuantity: number;
  requiredAnswerCount: number;
  marksPerQuestion: number;
  descriptiveWordLimit: string;
  mandatory: boolean;
};

type BlueprintView = {
  id: string;
  blueprintCode: string;
  title: string;
  blueprintVersion: number;
  maximumMarks: number;
  totalAttemptableMarks: number;
  durationMinutes: number;
  status: string;
  createdBy?: string | null;
  approvedBy?: string | null;
  approvalComment?: string | null;
  approvedAt?: string | null;
  sections: {
    id: string;
    sectionName: string;
    sequenceNo: number;
    questionType: string;
    questionQuantity: number;
    requiredAnswerCount: number;
    marksPerQuestion: number;
    descriptiveWordLimit: number | null;
    sectionTotalMarks: number;
  }[];
};

const WORD_LIMIT_PRESETS = ["50", "100", "150", "200", "250", "300", "500"];
const QUESTION_TYPES = [
  "SINGLE_CHOICE", "MULTIPLE_CHOICE", "MCQ", "TRUE_FALSE",
  "SHORT_ANSWER", "LONG_ANSWER", "DESCRIPTIVE", "NUMERICAL", "CODING",
];

const emptySection = (seq: number): SectionDraft => ({
  sectionName: `Section ${String.fromCharCode(64 + seq)}`,
  sequenceNo: seq,
  questionType: "MCQ",
  questionQuantity: 10,
  requiredAnswerCount: 10,
  marksPerQuestion: 2,
  descriptiveWordLimit: "",
  mandatory: true,
});

export default function QuestionPaperBlueprintPage() {
  const role = useAuthStore((s) => s.role);
  const canApprove = canApproveExams(role);
  const { resolveActor } = useUserDirectory();
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const [blueprints, setBlueprints] = useState<BlueprintView[]>([]);
  const [code, setCode] = useState("");

  const uq = useUnifiedQuery<BlueprintView>({
    pageKey: "question-paper-blueprints",
    moduleKey: "question-bank",
    resourceKey: "question-paper-blueprints",
    endpointBase: "/v1/question-paper-blueprints",
    exportJobBase: "/v1/exports/jobs",
    initialPageSize: 10,
  });
  const [title, setTitle] = useState("");
  const [maxMarks, setMaxMarks] = useState("100");
  const [duration, setDuration] = useState("120");
  const [sections, setSections] = useState<SectionDraft[]>([emptySection(1)]);
  const [busy, setBusy] = useState(false);
  const [approveTarget, setApproveTarget] = useState<BlueprintView | null>(null);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const load = useCallback(async () => {
    try {
      const { data } = await api.get<BlueprintView[]>("/v1/question-paper-blueprints", {
        params: { universityId: activeUniversityId || undefined },
      });
      setBlueprints(data);
    } catch (reason) {
      setError((reason as ApiError).message || "Blueprints could not be loaded.");
    }
  }, [activeUniversityId]);

  useEffect(() => {
    void load();
  }, [load]);

  const grandTotal = sections.reduce(
    (sum, s) => sum + Number(s.marksPerQuestion || 0) * Number(s.requiredAnswerCount || 0),
    0
  );
  const exceedsMax = grandTotal > Number(maxMarks || 0);

  const createBlueprint = async () => {
    if (!code.trim() || !title.trim()) { setError("Enter blueprint code and title."); return; }
    if (exceedsMax) {
      setError(`Cannot save blueprint. Maximum marks exceeded. Max: ${maxMarks}, Total: ${grandTotal}.`);
      return;
    }
    setBusy(true); setError(""); setSuccess("");
    try {
      await api.post("/v1/question-paper-blueprints", {
        universityId: activeUniversityId || undefined,
        blueprintCode: code.trim(),
        title: title.trim(),
        maximumMarks: Number(maxMarks),
        durationMinutes: Number(duration),
        sections: sections.map((s) => ({
          sectionName: s.sectionName,
          sequenceNo: s.sequenceNo,
          questionType: s.questionType,
          questionQuantity: Number(s.questionQuantity),
          requiredAnswerCount: Number(s.requiredAnswerCount),
          marksPerQuestion: Number(s.marksPerQuestion),
          descriptiveWordLimit: s.descriptiveWordLimit ? Number(s.descriptiveWordLimit) : null,
          mandatory: s.mandatory,
        })),
      });
      setCode(""); setTitle(""); setSections([emptySection(1)]);
      setSuccess(
        "Blueprint draft saved! Next step: Independent approval required. Authorised approvers: Exam Controller or University Admin (self-approval is not permitted)."
      );
      await load();
    } catch (reason) {
      setError((reason as ApiError).message || "Could not create blueprint.");
    } finally { setBusy(false); }
  };

  const approveBlueprint = async (id: string, comment: string) => {
    setBusy(true); setError(""); setSuccess("");
    try {
      await api.post(`/v1/question-paper-blueprints/${id}/approve`, comment ? { comment } : undefined);
      setSuccess(comment
        ? `Blueprint approved and locked as immutable authority. Comment: "${comment}"`
        : "Blueprint approved and locked as immutable authority.");
      setApproveTarget(null);
      await load();
    } catch (reason) {
      setError((reason as ApiError).message || "Could not approve blueprint.");
    } finally { setBusy(false); }
  };

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Stack spacing={3}>
        <Box sx={{
          py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 4, border: "none",
          background: "linear-gradient(135deg, #18181B 0%, #450A0A 55%, #991B1B 100%)", color: "#FFFFFF", boxShadow: "0 10px 28px rgba(24,24,27,.16)",
        }}>
          <Typography variant="overline" sx={{ color: "#FDE68A", fontWeight: 700, letterSpacing: ".08em" }}>
            Examination Structure Authority
          </Typography>
          <Typography variant="h4" component="h1" sx={{ fontWeight: 800, color: "#FFFFFF" }}>Question Paper Blueprints</Typography>
          <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
            Define immutable exam structure, section quantities, marks per question, and descriptive word limits before building papers.
          </Typography>
        </Box>

        <Box sx={{
          py: { xs: 2.5, sm: 3 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3.5, border: "1px solid #DCE5EE",
          bgcolor: "background.paper", boxShadow: "0 4px 18px rgba(30,41,59,.045)",
        }}>
          <Stack spacing={1.5}>
            <Box>
              <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                <Box sx={{
                  width: 30, height: 30, borderRadius: 2, display: "grid", placeItems: "center",
                  bgcolor: "secondary.light", color: "secondary.dark", fontWeight: 800,
                }}>✦</Box>
                <Typography variant="h6">Configure a blueprint in 4 steps</Typography>
              </Stack>
              <Typography variant="body2" color="text.secondary">
                Approved blueprints become the immutable structure authority for Question Papers.
              </Typography>
            </Box>
            <Stepper alternativeLabel activeStep={-1} sx={{
              overflowX: "auto", px: { xs: 0, sm: 1 },
              "& .MuiStepLabel-label": { typography: "caption", mt: 0.5 },
              "& .MuiStepIcon-root": { color: "#B8C9D9" },
              "& .MuiStepConnector-line": { borderColor: "#DCE5EE" },
            }}>
              {[
                { label: "Blueprint Details", tip: "Set blueprint code, title, maximum marks, and exam duration." },
                { label: "Add Sections", tip: "Configure question type, total quantity, attempt count, marks, and word limits." },
                { label: "Verify Marks Total", tip: "Ensure total attemptable marks do not exceed maximum marks." },
                { label: "Save & Approve", tip: "Save draft and approve to lock the blueprint as immutable." },
              ].map((s) => (
                <Step key={s.label}>
                  <Tooltip title={s.tip}><StepLabel>{s.label}</StepLabel></Tooltip>
                </Step>
              ))}
            </Stepper>
            <PageGuideCard
              title="How Question Paper Blueprints Work & Who Can Approve"
              purpose="Define exact section layout, question types, quantities, attempt count, marks per question, and descriptive word limits before anyone builds a Question Paper."
              rules="Question Papers cannot exceed the blueprint's marks or question limits. Once approved, a blueprint is locked and immutable."
              approvers="Exam Controller or University Admin. Draft creators cannot approve their own blueprints."
            />
          </Stack>
        </Box>

        {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
        {success && <Alert severity="success" onClose={() => setSuccess("")}>{success}</Alert>}

        <Card sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3 }}>
          <Stack spacing={2}>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
              <Typography variant="h6">Create Blueprint</Typography>
              <Chip
                color={exceedsMax ? "error" : grandTotal === Number(maxMarks) ? "success" : "primary"}
                label={`Section Total: ${grandTotal} / ${maxMarks} Marks`}
              />
            </Stack>

            <Box sx={{ display: "grid", gap: 1.5, gridTemplateColumns: { xs: "1fr", sm: "1fr 2fr 1fr 1fr" } }}>
              <SmartCodeAutocomplete
                size="small"
                label="Blueprint code"
                value={code}
                maxLength={50}
                required
                options={blueprints.map((b) => ({ id: b.id, code: b.blueprintCode, name: b.title }))}
                onChange={setCode}
              />
              <TextField size="small" label="Blueprint title" value={title} onChange={(e) => setTitle(e.target.value)} required />
              <TextField size="small" type="number" label="Max marks" value={maxMarks} onChange={(e) => setMaxMarks(e.target.value)} />
              <TextField size="small" type="number" label="Duration (min)" value={duration} onChange={(e) => setDuration(e.target.value)} />
            </Box>

            {sections.map((sec, idx) => (
              <Box key={idx} sx={{ p: 2, border: 1, borderColor: "divider", borderRadius: 2.5, bgcolor: "#F8FAFC" }}>
                <Box sx={{ display: "grid", gap: 1.25, gridTemplateColumns: { xs: "1fr", sm: "1.4fr 1.2fr 0.8fr 0.8fr 0.8fr 1fr" } }}>
                  <TextField size="small" label="Section name" value={sec.sectionName}
                    onChange={(e) => setSections(sections.map((s, i) => i === idx ? { ...s, sectionName: e.target.value } : s))} />
                  <TextField select size="small" label="Question type" value={sec.questionType}
                    onChange={(e) => setSections(sections.map((s, i) => i === idx ? { ...s, questionType: e.target.value } : s))}>
                    {QUESTION_TYPES.map((t) => <MenuItem key={t} value={t}>{t.replaceAll("_", " ")}</MenuItem>)}
                  </TextField>
                  <TextField size="small" type="number" label="Qty" value={sec.questionQuantity}
                    onChange={(e) => {
                      const q = Number(e.target.value);
                      setSections(sections.map((s, i) => i === idx ? { ...s, questionQuantity: q, requiredAnswerCount: Math.min(s.requiredAnswerCount, q || 1) } : s));
                    }} />
                  <TextField size="small" type="number" label="Attempt" value={sec.requiredAnswerCount}
                    onChange={(e) => setSections(sections.map((s, i) => i === idx ? { ...s, requiredAnswerCount: Number(e.target.value) } : s))} />
                  <TextField size="small" type="number" label="Marks/Q" value={sec.marksPerQuestion}
                    onChange={(e) => setSections(sections.map((s, i) => i === idx ? { ...s, marksPerQuestion: Number(e.target.value) } : s))} />
                  <TextField select size="small" label="Word limit" value={sec.descriptiveWordLimit}
                    onChange={(e) => setSections(sections.map((s, i) => i === idx ? { ...s, descriptiveWordLimit: e.target.value } : s))}>
                    <MenuItem value="">N/A</MenuItem>
                    {WORD_LIMIT_PRESETS.map((w) => <MenuItem key={w} value={w}>{w} Words</MenuItem>)}
                  </TextField>
                </Box>
                <Stack direction="row" sx={{ mt: 1, justifyContent: "space-between", alignItems: "center" }}>
                  <Typography variant="caption" color="text.secondary">
                    Section Attemptable Total: <strong>{sec.marksPerQuestion * sec.requiredAnswerCount} marks</strong>
                  </Typography>
                  <Button size="small" color="error" disabled={sections.length <= 1}
                    onClick={() => setSections(sections.filter((_, i) => i !== idx))}>
                    Remove section
                  </Button>
                </Stack>
              </Box>
            ))}

            <Stack direction="row" spacing={1}>
              <Button variant="outlined" onClick={() => setSections([...sections, emptySection(sections.length + 1)])}>
                + Add section
              </Button>
              <Button variant="contained" disabled={busy || exceedsMax} onClick={() => void createBlueprint()}>
                Save blueprint draft
              </Button>
            </Stack>
          </Stack>
        </Card>

        <Stack spacing={2}>
          <UnifiedFilterToolbar
            metadata={uq.metadata}
            searchInput={uq.searchInput}
            onSearchInputChange={uq.setSearchInput}
            onSearchSubmit={uq.submitSearchNow}
            filters={uq.filters}
            combinator={uq.combinator}
            onApplyFilters={uq.applyFilters}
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
            onClearAll={uq.clearAll}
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
            placeholder="Search blueprint title, code, status..."
          />
          <Card variant="outlined">
            <Table size="small">
              <TableHead>
                <TableRow>
                  <TableCell padding="checkbox">
                    <Checkbox
                      size="small"
                      checked={uq.rows.length > 0 && uq.rows.every((bp) => uq.selectedIds.includes(bp.id))}
                      onChange={() => uq.toggleSelectAllOnPage(uq.rows.map((bp) => bp.id))}
                    />
                  </TableCell>
                  <TableCell>Blueprint</TableCell>
                  <TableCell>Version</TableCell>
                  <TableCell>Marks</TableCell>
                  <TableCell>Sections</TableCell>
                  <TableCell>Status</TableCell>
                  <TableCell>Approver / Next Step</TableCell>
                  <TableCell align="right">Action</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {uq.rows.map((bp) => {
                  const full = blueprints.find((x) => x.id === bp.id);
                  const secCount = Array.isArray(bp.sections) ? bp.sections.length : full?.sections.length ?? 0;
                  const attemptMarks = bp.totalAttemptableMarks ?? full?.totalAttemptableMarks ?? bp.maximumMarks;
                  return (
                    <TableRow key={bp.id} hover selected={uq.selectedIds.includes(bp.id)}>
                      <TableCell padding="checkbox">
                        <Checkbox size="small" checked={uq.selectedIds.includes(bp.id)} onChange={() => uq.toggleSelectId(bp.id)} />
                      </TableCell>
                      <TableCell>
                        <Typography sx={{ fontWeight: 600 }}>{bp.title}</Typography>
                        <Typography variant="caption" color="text.secondary">{bp.blueprintCode}</Typography>
                      </TableCell>
                      <TableCell>v{bp.blueprintVersion}</TableCell>
                      <TableCell>{attemptMarks} / {bp.maximumMarks}</TableCell>
                      <TableCell>{secCount}</TableCell>
                      <TableCell>
                        <Chip size="small" label={bp.status} color={bp.status === "APPROVED" ? "success" : "default"} />
                      </TableCell>
                      <TableCell>
                        <Typography variant="caption" color="text.secondary">
                          {bp.status === "DRAFT"
                            ? "Approve by: Exam Controller or University Admin"
                            : "Locked & immutable · Ready for Question Paper"}
                        </Typography>
                      </TableCell>
                      <TableCell align="right">
                        {bp.status === "DRAFT" && canApprove && (
                          <Button size="small" variant="contained" disabled={busy} onClick={() => setApproveTarget(full ?? bp)}>
                            Approve
                          </Button>
                        )}
                        {bp.status === "DRAFT" && !canApprove && (
                          <Typography variant="caption" color="text.secondary">
                            Awaiting approver
                          </Typography>
                        )}
                      </TableCell>
                    </TableRow>
                  );
                })}
                {uq.rows.length === 0 && !uq.loading && (
                  <TableRow><TableCell colSpan={8} align="center">No blueprints match the current search and filter criteria.</TableCell></TableRow>
                )}
              </TableBody>
            </Table>
            <Box sx={{ px: 2, pb: 1.5 }}>
              <PaginationBar totalItems={uq.totalElements} page={uq.page} pageSize={uq.size}
                onPageChange={uq.setPage} onPageSizeChange={uq.setSize} pageSizeOptions={[10, 20, 50, 100]} />
            </Box>
          </Card>
        </Stack>
      </Stack>
      <ApprovalActionDialog
        open={Boolean(approveTarget)}
        config={approveTarget ? {
          title: `Approve blueprint "${approveTarget.title}"`,
          description: "Once approved, this blueprint becomes locked and immutable as the structure authority for Question Papers.",
          confirmLabel: "Approve blueprint",
          confirmColor: "success",
          commentLabel: "Approval comments (optional)",
          requireComment: false,
          details: (
            <RecordOwnershipDetails
              compact
              title="Blueprint Ownership"
              currentStatus={approveTarget.status}
              createdBy={approveTarget.createdBy ? { actor: resolveActor(approveTarget.createdBy) } : undefined}
              approvedBy={approveTarget.approvedBy ? { actor: resolveActor(approveTarget.approvedBy), timestamp: approveTarget.approvedAt, comments: approveTarget.approvalComment } : undefined}
            />
          ),
        } : null}
        busy={busy}
        onClose={() => setApproveTarget(null)}
        onConfirm={(comment) => {
          if (approveTarget) void approveBlueprint(approveTarget.id, comment);
        }}
      />
    </Container>
  );
}