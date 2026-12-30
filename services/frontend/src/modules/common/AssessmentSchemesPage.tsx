import { useCallback, useEffect, useState } from "react";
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
import { canApproveExams } from "../../shared/roles";
import { useTenantStore } from "../../shared/tenantStore";
import PageGuideCard from "./PageGuideCard";
import PaginationBar from "./PaginationBar";
import ApprovalActionDialog from "./ApprovalActionDialog";
import RecordOwnershipDetails from "./RecordOwnershipDetails";
import { useUserDirectory } from "../../shared/useUserDirectory";
import { UnifiedFilterToolbar } from "../../shared/query/UnifiedFilterToolbar";
import { useUnifiedQuery } from "../../shared/query/useUnifiedQuery";

type Structure = {
  id: string;
  universityId: string;
  universityName: string;
  departmentId: string;
  programmeOfferingId: string;
  programmeName: string;
  specialisationName: string | null;
  structureVersion: number;
  status: string;
};
type Mapping = {
  id: string;
  programmeStructureId: string;
  semesterId: string;
  effectiveSubjectCode: string;
  subjectName: string;
  semesterName: string;
  status: string;
};
type Session = { id: string; universityId: string; sessionCode: string; status: string };
type Scheme = {
  id: string;
  programmeStructureId: string;
  programmeSubjectMappingId: string;
  effectiveSubjectCode: string;
  subjectName: string;
  schemeVersion: number;
  maximumMarks: number;
  passingMarks: number;
  theoryMarks: number;
  practicalMarks: number;
  internalMarks: number;
  externalMarks: number;
  status: string;
  createdBy?: string | null;
  approvedBy?: string | null;
  approvalComment?: string | null;
  approvedAt?: string | null;
  version: number;
};
type ExamSummary = { id: string; code: string; name: string; status: string };
type PageRes<T> = { content: T[] };

const sectionSx = {
  py: { xs: 2.5, sm: 3.5 },
  px: { xs: 2.5, sm: 4 },
  bgcolor: "background.paper",
  border: 1,
  borderColor: "divider",
  borderRadius: 3,
  boxShadow: "0 4px 18px rgba(30,41,59,.045)",
};

export default function AssessmentSchemesPage() {
  const role = useAuthStore((s) => s.role);
  const canApprove = canApproveExams(role);

  const schemesUq = useUnifiedQuery<Scheme>({
    pageKey: "assessment-schemes",
    moduleKey: "academic",
    resourceKey: "assessment-schemes",
    endpointBase: "/v1/academic/assessment-schemes",
    exportJobBase: "/v1/exports/jobs",
    initialPageSize: 10,
  });
  const { users: directoryUsers, resolveActor } = useUserDirectory();
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const [tab, setTab] = useState<"schemes" | "link" | "timeframe">("schemes");
  const [approveSchemeTarget, setApproveSchemeTarget] = useState<Scheme | null>(null);
  const [structures, setStructures] = useState<Structure[]>([]);
  const [mappings, setMappings] = useState<Mapping[]>([]);
  const [sessions, setSessions] = useState<Session[]>([]);
  const [schemes, setSchemes] = useState<Scheme[]>([]);
  const [exams, setExams] = useState<ExamSummary[]>([]);

  // Scheme form
  const [structureId, setStructureId] = useState("");
  const [mappingId, setMappingId] = useState("");
  const [maxMarks, setMaxMarks] = useState("100");
  const [passingMarks, setPassingMarks] = useState("40");
  const [theoryMarks, setTheoryMarks] = useState("70");
  const [practicalMarks, setPracticalMarks] = useState("0");
  const [internalMarks, setInternalMarks] = useState("30");
  const [externalMarks, setExternalMarks] = useState("0");

  // Exam link form
  const [linkExamId, setLinkExamId] = useState("");
  const [linkSessionId, setLinkSessionId] = useState("");
  const [linkStructureId, setLinkStructureId] = useState("");
  const [linkMappingId, setLinkMappingId] = useState("");
  const [linkSchemeId, setLinkSchemeId] = useState("");
  const [linkPaperType, setLinkPaperType] = useState("REGULAR");
  const [generatedCode, setGeneratedCode] = useState("");

  // Timeframe & extra time form
  const [tfExamId, setTfExamId] = useState("");
  const [tfEntryOpen, setTfEntryOpen] = useState("");
  const [tfStart, setTfStart] = useState("");
  const [tfEnd, setTfEnd] = useState("");
  const [tfDeadline, setTfDeadline] = useState("");
  const [tfDuration, setTfDuration] = useState("180");
  const [tfTimezone, setTfTimezone] = useState("Asia/Kolkata");
  const [extraCandidateId, setExtraCandidateId] = useState("");
  const [extraMinutes, setExtraMinutes] = useState("30");
  const [extraReason, setExtraReason] = useState("");

  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const loadAll = useCallback(async () => {
    setLoading(true);
    try {
      const [stRes, mapRes, sesRes, scRes, exRes] = await Promise.all([
        api.get<PageRes<Structure>>("/v1/academic/structures", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Mapping>>("/v1/academic/programme-subject-mappings", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Session>>("/v1/academic/sessions", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Scheme>>("/v1/academic/assessment-schemes", { params: { page: 0, size: 100 } }),
        api.get<PageRes<ExamSummary>>("/v1/exams", { params: { page: 0, size: 100 } }),
      ]);
      setStructures(stRes.data.content);
      setMappings(mapRes.data.content);
      setSessions(sesRes.data.content);
      setSchemes(scRes.data.content);
      setExams(exRes.data.content);
    } catch (reason) {
      setError((reason as ApiError).message || "Assessment data could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadAll();
  }, [loadAll, activeUniversityId]);

  const uniStructures = structures.filter(
    (s) => s.status === "ACTIVE" && (!activeUniversityId || s.universityId === activeUniversityId)
  );
  const uniSessions = sessions.filter(
    (s) => s.status === "ACTIVE" && (!activeUniversityId || s.universityId === activeUniversityId)
  );

  const mutate = async (fn: () => Promise<void>, ok: string) => {
    setBusy(true);
    setError("");
    setSuccess("");
    try {
      await fn();
      setSuccess(ok);
      await loadAll();
    } catch (reason) {
      setError((reason as ApiError).message || "Operation failed.");
    } finally {
      setBusy(false);
    }
  };

  const componentSum =
    Number(theoryMarks || 0) + Number(practicalMarks || 0) + Number(internalMarks || 0) + Number(externalMarks || 0);
  const sumMatches = componentSum === Number(maxMarks || 0);

  const selectedLinkStructure = structures.find((s) => s.id === linkStructureId);
  const linkMappings = mappings.filter((m) => m.status === "ACTIVE" && m.programmeStructureId === linkStructureId);
  const linkSchemes = schemes.filter((s) => s.status === "APPROVED" && s.programmeSubjectMappingId === linkMappingId);

  const toIso = (localDateTime: string) => (localDateTime ? new Date(localDateTime).toISOString() : null);

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Stack spacing={3}>
        <Box sx={{
          py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 4, border: "none",
          background: "linear-gradient(135deg, #18181B 0%, #450A0A 55%, #991B1B 100%)", color: "#FFFFFF", boxShadow: "0 10px 28px rgba(24,24,27,.16)",
        }}>
          <Typography variant="overline" sx={{ color: "#FDE68A", fontWeight: 700, letterSpacing: ".08em" }}>
            Academic Master Data · Phases 6 & 8
          </Typography>
          <Typography variant="h4" component="h1" sx={{ fontWeight: 800, color: "#FFFFFF" }}>Marks Schemes & Exam Timeframes</Typography>
          <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
            Configure versioned marks breakdowns, link examinations to academic masters, generate structured exam codes, and enforce server-side timeframes.
          </Typography>
        </Box>

        <PageGuideCard
          title="How Marks Schemes & Exam Timeframes Work"
          purpose="Define versioned marks distributions (theory, practical, internal, external), link examinations to academic masters, and configure server-side exam timeframes."
          rules="Theory + Practical + Internal + External must equal Maximum Marks before an assessment scheme can be approved."
          approvers="Exam Controller or University Admin."
        />
        {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
        {success && <Alert severity="success" onClose={() => setSuccess("")}>{success}</Alert>}

        <Paper sx={sectionSx}>
          <Tabs value={tab} onChange={(_, v) => setTab(v)} sx={{ mb: 2.5 }}>
            <Tab value="schemes" label="Assessment Schemes" />
            <Tab value="link" label="Exam Academic Link & Code" />
            <Tab value="timeframe" label="Timeframes & Extra Time" />
          </Tabs>

          {loading ? (
            <CircularProgress size={28} />
          ) : tab === "schemes" ? (
            <Stack spacing={2.5}>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                <TextField select fullWidth label="Programme structure" value={structureId}
                  onChange={(e) => { setStructureId(e.target.value); setMappingId(""); }}>
                  {uniStructures.map((s) => (
                    <MenuItem key={s.id} value={s.id}>
                      {s.universityName} · {s.programmeName} (v{s.structureVersion})
                    </MenuItem>
                  ))}
                </TextField>
                <TextField select fullWidth label="Subject mapping" value={mappingId} disabled={!structureId}
                  onChange={(e) => setMappingId(e.target.value)}>
                  {mappings.filter((m) => m.status === "ACTIVE" && m.programmeStructureId === structureId).map((m) => (
                    <MenuItem key={m.id} value={m.id}>
                      {m.semesterName} · {m.subjectName} ({m.effectiveSubjectCode})
                    </MenuItem>
                  ))}
                </TextField>
              </Stack>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                <TextField type="number" label="Max marks" value={maxMarks} onChange={(e) => setMaxMarks(e.target.value)} />
                <TextField type="number" label="Passing marks" value={passingMarks} onChange={(e) => setPassingMarks(e.target.value)} />
                <TextField type="number" label="Theory" value={theoryMarks} onChange={(e) => setTheoryMarks(e.target.value)} />
                <TextField type="number" label="Practical" value={practicalMarks} onChange={(e) => setPracticalMarks(e.target.value)} />
                <TextField type="number" label="Internal" value={internalMarks} onChange={(e) => setInternalMarks(e.target.value)} />
                <TextField type="number" label="External" value={externalMarks} onChange={(e) => setExternalMarks(e.target.value)} />
              </Stack>
              <Stack direction="row" spacing={1.5} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                <Chip
                  size="small"
                  color={sumMatches ? "success" : "warning"}
                  label={`Component sum: ${componentSum} / ${maxMarks || 0}`}
                />
                <Button variant="contained" disabled={busy || !structureId || !mappingId || !sumMatches}
                  onClick={() => void mutate(async () => {
                    await api.post("/v1/academic/assessment-schemes", {
                      programmeStructureId: structureId,
                      programmeSubjectMappingId: mappingId,
                      maximumMarks: Number(maxMarks),
                      passingMarks: Number(passingMarks),
                      theoryMarks: Number(theoryMarks),
                      practicalMarks: Number(practicalMarks),
                      internalMarks: Number(internalMarks),
                      externalMarks: Number(externalMarks),
                    });
                  }, "Draft assessment scheme created.")}>
                  Create scheme
                </Button>
              </Stack>
              <UnifiedFilterToolbar
                metadata={schemesUq.metadata}
                searchInput={schemesUq.searchInput}
                onSearchInputChange={schemesUq.setSearchInput}
                onSearchSubmit={schemesUq.submitSearchNow}
                filters={schemesUq.filters}
                combinator={schemesUq.combinator}
                onApplyFilters={schemesUq.applyFilters}
                dateRange={schemesUq.dateRange}
                onApplyDateRange={schemesUq.applyDateRange}
                sort={schemesUq.sort}
                onApplySort={schemesUq.applySort}
                totalElements={schemesUq.totalElements}
                selectedCount={schemesUq.selectedIds.length}
                loading={schemesUq.loading}
                exporting={schemesUq.exporting}
                error={schemesUq.error}
                notice={schemesUq.notice}
                onDismissError={() => schemesUq.setError("")}
                onDismissNotice={() => schemesUq.setNotice("")}
                onClearAll={schemesUq.clearAll}
                onRefresh={() => void schemesUq.refresh()}
                presets={schemesUq.presets}
                activePresetId={schemesUq.activePresetId}
                onApplyPreset={schemesUq.applyPreset}
                onSavePreset={schemesUq.savePreset}
                onDeletePreset={schemesUq.deletePreset}
                onSetDefaultPreset={schemesUq.setDefaultPreset}
                onExport={schemesUq.runExport}
                placeholder="Search subject, status, version..."
              />
              {schemesUq.rows.map((sc) => (
                <Box key={sc.id} sx={{ p: 1.75, border: 1, borderColor: schemesUq.selectedIds.includes(sc.id) ? "primary.main" : "divider", borderRadius: 2 }}>
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={1}
                    sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}>
                    <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                      <Checkbox
                        size="small"
                        checked={schemesUq.selectedIds.includes(sc.id)}
                        onChange={() => schemesUq.toggleSelectId(sc.id)}
                        slotProps={{ input: { "aria-label": `Select scheme ${sc.effectiveSubjectCode}` } }}
                      />
                      <Box>
                        <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                          <Typography sx={{ fontWeight: 700 }}>
                            {sc.subjectName} ({sc.effectiveSubjectCode}) · v{sc.schemeVersion}
                          </Typography>
                          <Chip size="small" label={sc.status}
                            color={sc.status === "APPROVED" ? "success" : sc.status === "DRAFT" ? "warning" : "default"} />
                        </Stack>
                        <Typography variant="body2" color="text.secondary">
                          Max {sc.maximumMarks} · Pass {sc.passingMarks} · Theory {sc.theoryMarks} · Practical {sc.practicalMarks} · Internal {sc.internalMarks} · External {sc.externalMarks}
                        </Typography>
                      </Box>
                    </Stack>
                    {sc.status === "DRAFT" && canApprove && (
                      <Button size="small" variant="outlined" color="success" disabled={busy}
                        onClick={() => setApproveSchemeTarget(sc)}>
                        Approve
                      </Button>
                    )}
                    {sc.status === "DRAFT" && !canApprove && (
                      <Typography variant="caption" color="text.secondary">
                        Awaiting approval
                      </Typography>
                    )}
                  </Stack>
                </Box>
              ))}
              {schemesUq.rows.length === 0 && !schemesUq.loading && (
                <Typography color="text.secondary">No assessment schemes match the current search and filter criteria.</Typography>
              )}
              <PaginationBar
                totalItems={schemesUq.totalElements}
                page={schemesUq.page}
                pageSize={schemesUq.size}
                onPageChange={schemesUq.setPage}
                onPageSizeChange={schemesUq.setSize}
                pageSizeOptions={[10, 20, 50, 100]}
              />
            </Stack>
          ) : tab === "link" ? (
            <Stack spacing={2.5}>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                <TextField select fullWidth label="Examination" value={linkExamId}
                  onChange={(e) => setLinkExamId(e.target.value)}>
                  {exams.map((ex) => (
                    <MenuItem key={ex.id} value={ex.id}>{ex.name} ({ex.code}) — {ex.status}</MenuItem>
                  ))}
                </TextField>
                <TextField select fullWidth label="Programme structure" value={linkStructureId}
                  onChange={(e) => { setLinkStructureId(e.target.value); setLinkMappingId(""); setLinkSchemeId(""); setLinkSessionId(""); }}>
                  {uniStructures.map((s) => (
                    <MenuItem key={s.id} value={s.id}>
                      {s.universityName} · {s.programmeName} (v{s.structureVersion})
                    </MenuItem>
                  ))}
                </TextField>
              </Stack>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                <TextField select fullWidth label="Academic session" value={linkSessionId} disabled={!linkStructureId}
                  onChange={(e) => setLinkSessionId(e.target.value)}>
                  {uniSessions.filter((s) => !selectedLinkStructure || s.universityId === selectedLinkStructure.universityId).map((s) => (
                    <MenuItem key={s.id} value={s.id}>{s.sessionCode}</MenuItem>
                  ))}
                </TextField>
                <TextField select fullWidth label="Subject mapping" value={linkMappingId} disabled={!linkStructureId}
                  onChange={(e) => { setLinkMappingId(e.target.value); setLinkSchemeId(""); }}>
                  {linkMappings.map((m) => (
                    <MenuItem key={m.id} value={m.id}>{m.semesterName} · {m.subjectName} ({m.effectiveSubjectCode})</MenuItem>
                  ))}
                </TextField>
                <TextField select fullWidth label="Approved scheme (optional)" value={linkSchemeId} disabled={!linkMappingId}
                  onChange={(e) => setLinkSchemeId(e.target.value)}>
                  <MenuItem value="">None</MenuItem>
                  {linkSchemes.map((s) => <MenuItem key={s.id} value={s.id}>v{s.schemeVersion} ({s.maximumMarks} marks)</MenuItem>)}
                </TextField>
              </Stack>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "center" } }}>
                <TextField label="Paper type" value={linkPaperType} onChange={(e) => setLinkPaperType(e.target.value)} />
                <Button variant="outlined" disabled={busy || !linkSessionId || !linkMappingId}
                  onClick={() => void mutate(async () => {
                    const { data } = await api.get<{ examCode: string }>("/v1/academic/exams/generate-code", {
                      params: { academicSessionId: linkSessionId, programmeSubjectMappingId: linkMappingId },
                    });
                    setGeneratedCode(data.examCode);
                  }, "Exam code generated.")}>
                  Generate exam code
                </Button>
                {generatedCode && <Chip label={generatedCode} color="info" />}
                <Button variant="contained" disabled={busy || !linkExamId || !linkSessionId || !linkMappingId || !selectedLinkStructure}
                  onClick={() => void mutate(async () => {
                    const mapped = mappings.find((m) => m.id === linkMappingId);
                    await api.put(`/v1/academic/exams/${linkExamId}/academic-link`, {
                      universityId: selectedLinkStructure!.universityId,
                      departmentId: selectedLinkStructure!.departmentId,
                      academicSessionId: linkSessionId,
                      programmeOfferingId: selectedLinkStructure!.programmeOfferingId,
                      programmeStructureId: linkStructureId,
                      semesterId: mapped!.semesterId,
                      programmeSubjectMappingId: linkMappingId,
                      assessmentSchemeId: linkSchemeId || null,
                      paperType: linkPaperType.trim() || null,
                    });
                  }, "Examination linked to academic master data.")}>
                  Link examination
                </Button>
              </Stack>
            </Stack>
          ) : (
            <Stack spacing={2.5}>
              <TextField select fullWidth label="Examination" value={tfExamId}
                onChange={(e) => setTfExamId(e.target.value)}>
                {exams.map((ex) => (
                  <MenuItem key={ex.id} value={ex.id}>{ex.name} ({ex.code}) — {ex.status}</MenuItem>
                ))}
              </TextField>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                <TextField fullWidth type="datetime-local" label="Entry open at" slotProps={{ inputLabel: { shrink: true } }}
                  value={tfEntryOpen} onChange={(e) => setTfEntryOpen(e.target.value)} />
                <TextField fullWidth type="datetime-local" label="Scheduled start at" slotProps={{ inputLabel: { shrink: true } }}
                  value={tfStart} onChange={(e) => setTfStart(e.target.value)} />
                <TextField fullWidth type="datetime-local" label="Scheduled end at" slotProps={{ inputLabel: { shrink: true } }}
                  value={tfEnd} onChange={(e) => setTfEnd(e.target.value)} />
              </Stack>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "center" } }}>
                <TextField fullWidth type="datetime-local" label="Submission deadline at" slotProps={{ inputLabel: { shrink: true } }}
                  value={tfDeadline} onChange={(e) => setTfDeadline(e.target.value)} />
                <TextField type="number" label="Duration (min)" value={tfDuration} onChange={(e) => setTfDuration(e.target.value)} />
                <TextField label="Timezone" value={tfTimezone} onChange={(e) => setTfTimezone(e.target.value)} />
                <Button variant="contained" disabled={busy || !tfExamId || !tfEntryOpen || !tfStart || !tfEnd || !tfDeadline}
                  onClick={() => void mutate(async () => {
                    await api.put(`/v1/academic/exams/${tfExamId}/timeframe`, {
                      entryOpenAt: toIso(tfEntryOpen),
                      scheduledStartAt: toIso(tfStart),
                      scheduledEndAt: toIso(tfEnd),
                      submissionDeadlineAt: toIso(tfDeadline),
                      durationMinutes: Number(tfDuration),
                      timezone: tfTimezone.trim(),
                    });
                  }, "Server-controlled examination timeframe saved.")}>
                  Save timeframe
                </Button>
              </Stack>
              <Typography variant="subtitle1" sx={{ pt: 1 }}>Grant Approved Extra Time</Typography>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "center" } }}>
                <Autocomplete
                  freeSolo
                  fullWidth
                  options={directoryUsers}
                  getOptionLabel={(opt) =>
                    typeof opt === "string"
                      ? opt
                      : `${opt.fullName || opt.name || opt.email || opt.id}${opt.email ? ` (${opt.email})` : ""}`
                  }
                  value={directoryUsers.find((u) => u.id === extraCandidateId) ?? (extraCandidateId || null)}
                  onInputChange={(_, newInput, reason) => {
                    if (reason === "input") setExtraCandidateId(newInput);
                    if (reason === "clear") setExtraCandidateId("");
                  }}
                  onChange={(_, val) => {
                    if (typeof val === "string") setExtraCandidateId(val.trim());
                    else if (val) setExtraCandidateId(val.id);
                    else setExtraCandidateId("");
                  }}
                  renderOption={(props, opt) => {
                    const { key, ...rest } = props;
                    return (
                      <Box component="li" key={key} {...rest} sx={{ display: "flex", justifyContent: "space-between", gap: 1 }}>
                        <Box sx={{ minWidth: 0 }}>
                          <Typography variant="body2" sx={{ fontWeight: 700 }} noWrap>
                            {opt.fullName || opt.name || opt.email}
                          </Typography>
                          <Typography variant="caption" color="text.secondary" noWrap>
                            {opt.email || opt.id}
                          </Typography>
                        </Box>
                        {opt.role && <Chip size="small" label={opt.role} variant="outlined" />}
                      </Box>
                    );
                  }}
                  renderInput={(params) => (
                    <TextField
                      {...params}
                      fullWidth
                      label="Candidate (search name, email, or UUID)"
                      placeholder="Select candidate or paste UUID"
                    />
                  )}
                />
                <TextField type="number" label="Extra min" value={extraMinutes} sx={{ width: 120 }} onChange={(e) => setExtraMinutes(e.target.value)} />
                <TextField fullWidth label="Approved reason" value={extraReason} onChange={(e) => setExtraReason(e.target.value)} />
                <Button variant="outlined" disabled={busy || !tfExamId || !extraCandidateId.trim() || !extraReason.trim()}
                  onClick={() => void mutate(async () => {
                    await api.post(`/v1/academic/exams/${tfExamId}/extra-time`, {
                      candidateId: extraCandidateId.trim(),
                      extraMinutes: Number(extraMinutes),
                      reason: extraReason.trim(),
                    });
                    setExtraCandidateId(""); setExtraReason("");
                  }, "Extra time grant approved.")}>
                  Grant
                </Button>
              </Stack>
            </Stack>
          )}
        </Paper>
      </Stack>
      <ApprovalActionDialog
        open={Boolean(approveSchemeTarget)}
        config={approveSchemeTarget ? {
          title: `Approve scheme "${approveSchemeTarget.subjectName} (v${approveSchemeTarget.schemeVersion})"`,
          description: "Approve this marks scheme so it can be linked to examinations.",
          confirmLabel: "Approve scheme",
          confirmColor: "success",
          commentLabel: "Approval comments (optional)",
          requireComment: false,
          details: (
            <RecordOwnershipDetails
              compact
              title="Assessment Scheme Ownership"
              currentStatus={approveSchemeTarget.status}
              createdBy={approveSchemeTarget.createdBy ? { actor: resolveActor(approveSchemeTarget.createdBy) } : undefined}
              approvedBy={approveSchemeTarget.approvedBy ? { actor: resolveActor(approveSchemeTarget.approvedBy), timestamp: approveSchemeTarget.approvedAt, comments: approveSchemeTarget.approvalComment } : undefined}
            />
          ),
        } : null}
        busy={busy}
        onClose={() => setApproveSchemeTarget(null)}
        onConfirm={(comment) => {
          const sc = approveSchemeTarget;
          if (!sc) return;
          void mutate(
            () => api.post(`/v1/academic/assessment-schemes/${sc.id}/approve`, {
              version: sc.version,
              ...(comment ? { remarks: comment } : {}),
            }).then(() => { setApproveSchemeTarget(null); }),
            comment
              ? `Assessment scheme v${sc.schemeVersion} approved. Comment: "${comment}"`
              : `Assessment scheme v${sc.schemeVersion} approved.`,
          );
        }}
      />
    </Container>
  );
}