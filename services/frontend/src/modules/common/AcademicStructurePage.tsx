import { useCallback, useEffect, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Container,
  FormControlLabel,
  MenuItem,
  Paper,
  Stack,
  Switch,
  Tab,
  Tabs,
  TextField,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useAuthStore } from "../../shared/authStore";
import { useTenantStore } from "../../shared/tenantStore";
import { isPlatformOrMultiUniversityRole } from "./navigationItems";
import PageGuideCard from "./PageGuideCard";
import { UnifiedFilterToolbar } from "../../shared/query/UnifiedFilterToolbar";
import { useUnifiedQuery } from "../../shared/query/useUnifiedQuery";

type AcademicPattern = "SEMESTER" | "ANNUAL" | "TRIMESTER" | "CUSTOM";
type AcademicStatus = "ACTIVE" | "INACTIVE";

type University = { id: string; code: string; name: string; status: AcademicStatus };
type Degree = { id: string; code: string; name: string; status: AcademicStatus };
type Offering = {
  id: string;
  universityName: string;
  departmentName: string;
  degreeName: string;
  programmeName: string;
  specialisationName: string | null;
  isIntegrated: boolean;
  status: AcademicStatus;
};
type Structure = {
  id: string;
  programmeOfferingId: string;
  universityName: string;
  departmentName: string;
  programmeName: string;
  specialisationName: string | null;
  structureVersion: number;
  totalDurationYears: number;
  totalSemesters: number;
  academicPattern: AcademicPattern;
  status: AcademicStatus;
  version: number;
};
type Phase = {
  id: string;
  sequenceNo: number;
  phaseName: string;
  qualificationName: string | null;
  startYear: number;
  endYear: number;
  startSemester: number;
  endSemester: number;
  exitQualificationAllowed: boolean;
};
type AcademicYear = { id: string; yearNumber: number; yearName: string; phaseName: string | null };
type Semester = {
  id: string;
  academicYearNumber: number;
  semesterNumber: number;
  semesterName: string;
  phaseName: string | null;
};
type Session = {
  id: string;
  universityId: string;
  universityName: string;
  sessionCode: string;
  sessionName: string;
  startDate: string;
  endDate: string;
  isCurrent: boolean;
  status: AcademicStatus;
  version: number;
};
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

export default function AcademicStructurePage() {
  const role = useAuthStore((s) => s.role);
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const activeUniversityName = useTenantStore((s) => s.activeUniversityName);
  const canSelectUniversity = isPlatformOrMultiUniversityRole(role);

  const [tab, setTab] = useState<"structures" | "sessions">("structures");
  const [universities, setUniversities] = useState<University[]>([]);
  const [degrees, setDegrees] = useState<Degree[]>([]);
  const [offerings, setOfferings] = useState<Offering[]>([]);
  const [structures, setStructures] = useState<Structure[]>([]);
  const [sessions, setSessions] = useState<Session[]>([]);

  const [selectedStructure, setSelectedStructure] = useState<Structure | null>(null);
  const [phases, setPhases] = useState<Phase[]>([]);
  const [years, setYears] = useState<AcademicYear[]>([]);
  const [semesters, setSemesters] = useState<Semester[]>([]);
  const [selectedYearFilter, setSelectedYearFilter] = useState<string>("");

  const [structForm, setStructForm] = useState({
    programmeOfferingId: "",
    totalDurationYears: "3",
    totalSemesters: "6",
    academicPattern: "SEMESTER" as AcademicPattern,
    autoGenerateTerms: true,
  });

  const [phaseForm, setPhaseForm] = useState({
    sequenceNo: "1",
    phaseName: "",
    qualificationId: "",
    startYear: "1",
    endYear: "3",
    startSemester: "1",
    endSemester: "6",
    exitQualificationAllowed: false,
  });

  const [genSessionForm, setGenSessionForm] = useState({
    universityId: "",
    startYear: String(new Date().getFullYear()),
    count: "5",
  });

  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const loadBase = useCallback(async () => {
    setLoading(true);
    try {
      const [uRes, dRes, oRes, sRes, sesRes] = await Promise.all([
        api.get<PageRes<University>>("/v1/academic/universities", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Degree>>("/v1/academic/degrees", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Offering>>("/v1/academic/programme-offerings", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Structure>>("/v1/academic/structures", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Session>>("/v1/academic/sessions", { params: { page: 0, size: 100 } }),
      ]);
      setUniversities(uRes.data.content);
      setDegrees(dRes.data.content);
      setOfferings(oRes.data.content);
      setStructures(sRes.data.content);
      setSessions(sesRes.data.content);
    } catch (reason) {
      setError((reason as ApiError).message || "Academic structure data could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadBase();
  }, [loadBase, activeUniversityId]);

  useEffect(() => {
    if (!canSelectUniversity && activeUniversityId) {
      setGenSessionForm((prev) => ({ ...prev, universityId: activeUniversityId }));
    }
  }, [canSelectUniversity, activeUniversityId]);

  const loadStructureDetails = useCallback(async (structureId: string, yearNum?: string) => {
    try {
      const [pRes, yRes, semRes] = await Promise.all([
        api.get<Phase[]>(`/v1/academic/structures/${structureId}/phases`),
        api.get<AcademicYear[]>(`/v1/academic/structures/${structureId}/years`),
        api.get<Semester[]>(`/v1/academic/structures/${structureId}/semesters`, {
          params: yearNum ? { academicYearNumber: Number(yearNum) } : undefined,
        }),
      ]);
      setPhases(pRes.data);
      setYears(yRes.data);
      setSemesters(semRes.data);
    } catch (reason) {
      setError((reason as ApiError).message || "Structure details could not be loaded.");
    }
  }, []);

  const openStructure = (st: Structure) => {
    setSelectedStructure(st);
    setSelectedYearFilter("");
    setPhaseForm((prev) => ({ ...prev, sequenceNo: "1" }));
    void loadStructureDetails(st.id);
  };

  const mutate = async (fn: () => Promise<void>, ok: string) => {
    setBusy(true);
    setError("");
    setSuccess("");
    try {
      await fn();
      setSuccess(ok);
      await loadBase();
    } catch (reason) {
      setError((reason as ApiError).message || "Operation failed.");
    } finally {
      setBusy(false);
    }
  };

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
            Academic Master Data · Phase 3
          </Typography>
          <Typography variant="h4" component="h1" sx={{ fontWeight: 800, color: "#FFFFFF" }}>
            Academic Structure & Sessions
          </Typography>
          <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
            Configure versioned programme durations, integrated qualification phases, dynamic course years/semesters, and academic sessions.
          </Typography>
        </Box>

        <PageGuideCard
          title="How Academic Structure & Sessions Work"
          purpose="Define versioned programme durations, auto-generated academic years/semesters, integrated phases, and academic sessions."
          rules="Semester pattern automatically enforces 2 semesters per year (e.g., 3 years = 6 semesters, 4 years = 8 semesters)."
          approvers="University Admin."
        />
        {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
        {success && <Alert severity="success" onClose={() => setSuccess("")}>{success}</Alert>}

        <Paper sx={sectionSx}>
          <Tabs value={tab} onChange={(_, v) => setTab(v)} sx={{ mb: 2 }}>
            <Tab value="structures" label="Structures, Years & Phases" />
            <Tab value="sessions" label="Academic Sessions" />
          </Tabs>
          <AcademicStructureUnifiedToolbar tab={tab} />

          {loading ? (
            <CircularProgress size={28} aria-label="Loading academic structure" />
          ) : tab === "structures" ? (
            <Stack spacing={2.5}>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                <TextField
                  select
                  fullWidth
                  label="Programme offering"
                  value={structForm.programmeOfferingId}
                  onChange={(e) => setStructForm({ ...structForm, programmeOfferingId: e.target.value })}
                >
                  {offerings.filter((o) => o.status === "ACTIVE").map((o) => (
                    <MenuItem key={o.id} value={o.id}>
                      {o.universityName} · {o.programmeName}{o.specialisationName ? ` — ${o.specialisationName}` : ""}
                    </MenuItem>
                  ))}
                </TextField>
                <TextField
                  select
                  label="Pattern"
                  value={structForm.academicPattern}
                  sx={{ minWidth: 160 }}
                  onChange={(e) => {
                    const pattern = e.target.value as AcademicPattern;
                    const yearsNum = Math.max(1, Number(structForm.totalDurationYears) || 1);
                    const autoTerms = pattern === "SEMESTER"
                      ? String(yearsNum * 2)
                      : pattern === "ANNUAL"
                        ? String(yearsNum)
                        : pattern === "TRIMESTER"
                          ? String(yearsNum * 3)
                          : structForm.totalSemesters;
                    setStructForm({ ...structForm, academicPattern: pattern, totalSemesters: autoTerms });
                  }}
                >
                  {(["SEMESTER", "ANNUAL", "TRIMESTER", "CUSTOM"] as AcademicPattern[]).map((p) => (
                    <MenuItem key={p} value={p}>{p}</MenuItem>
                  ))}
                </TextField>
              </Stack>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "flex-start" }, flexWrap: "wrap" }}>
                <TextField
                  type="number"
                  label="Duration (years)"
                  sx={{ minWidth: 150 }}
                  slotProps={{ htmlInput: { min: 1, max: 12 } }}
                  value={structForm.totalDurationYears}
                  onChange={(e) => {
                    const val = e.target.value;
                    const yearsNum = Math.max(1, Number(val) || 1);
                    const autoTerms = structForm.academicPattern === "SEMESTER"
                      ? String(yearsNum * 2)
                      : structForm.academicPattern === "ANNUAL"
                        ? String(yearsNum)
                        : structForm.academicPattern === "TRIMESTER"
                          ? String(yearsNum * 3)
                          : structForm.totalSemesters;
                    setStructForm({
                      ...structForm,
                      totalDurationYears: val,
                      totalSemesters: val ? autoTerms : structForm.totalSemesters,
                    });
                  }}
                  helperText="e.g. 3 yrs = 6 sems, 4 yrs = 8 sems"
                />
                <TextField
                  type="number"
                  label="Total semesters"
                  sx={{ minWidth: 170 }}
                  slotProps={{ htmlInput: { min: 1, max: 30 } }}
                  value={structForm.totalSemesters}
                  onChange={(e) => setStructForm({ ...structForm, totalSemesters: e.target.value })}
                  helperText={structForm.academicPattern === "SEMESTER" ? "Auto: 2 semesters per year" : "Manual term count"}
                />
                <FormControlLabel
                  control={
                    <Switch
                      checked={structForm.autoGenerateTerms}
                      onChange={(e) => setStructForm({ ...structForm, autoGenerateTerms: e.target.checked })}
                    />
                  }
                  label="Auto-generate years & semesters"
                />
                <Button
                  variant="contained"
                  disabled={busy || !structForm.programmeOfferingId}
                  onClick={() => void mutate(async () => {
                    const { data } = await api.post<Structure>("/v1/academic/structures", {
                      programmeOfferingId: structForm.programmeOfferingId,
                      totalDurationYears: Number(structForm.totalDurationYears),
                      totalSemesters: Number(structForm.totalSemesters),
                      academicPattern: structForm.academicPattern,
                      autoGenerateTerms: structForm.autoGenerateTerms,
                    });
                    openStructure(data);
                  }, "Academic structure created.")}
                >
                  Create structure
                </Button>
              </Stack>

              {structures.map((st) => (
                <Box
                  key={st.id}
                  sx={{
                    p: 1.75,
                    border: 1,
                    borderColor: selectedStructure?.id === st.id ? "primary.main" : "divider",
                    borderRadius: 2,
                  }}
                >
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={1}
                    sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}>
                    <Box>
                      <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                        <Typography sx={{ fontWeight: 700 }}>
                          {st.programmeName}{st.specialisationName ? ` — ${st.specialisationName}` : ""}
                        </Typography>
                        <Chip size="small" label={`v${st.structureVersion}`} variant="outlined" />
                        <Chip size="small" label={`${st.totalDurationYears}Y / ${st.totalSemesters} terms`} />
                        <Chip size="small" label={st.academicPattern} />
                      </Stack>
                      <Typography variant="body2" color="text.secondary">
                        {st.universityName} → {st.departmentName}
                      </Typography>
                    </Box>
                    <Button size="small" onClick={() => openStructure(st)}>Inspect & phases</Button>
                  </Stack>
                </Box>
              ))}

              {selectedStructure && (
                <Box sx={{ p: 2, border: 1, borderColor: "primary.light", borderRadius: 2.5, bgcolor: "#F8FAFC" }}>
                  <Stack spacing={2}>
                    <Stack direction="row" sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap", gap: 1 }}>
                      <Typography variant="h6">
                        {selectedStructure.programmeName} (v{selectedStructure.structureVersion}) — Years, Semesters & Phases
                      </Typography>
                      <Button size="small" disabled={busy} onClick={() => void mutate(async () => {
                        await api.post(`/v1/academic/structures/${selectedStructure.id}/generate-terms`);
                        await loadStructureDetails(selectedStructure.id, selectedYearFilter);
                      }, "Years and semesters regenerated.")}>
                        Sync terms
                      </Button>
                    </Stack>

                    <Stack direction="row" spacing={1} sx={{ flexWrap: "wrap" }}>
                      <Chip label="All years" color={selectedYearFilter === "" ? "primary" : "default"}
                        onClick={() => {
                          setSelectedYearFilter("");
                          void loadStructureDetails(selectedStructure.id);
                        }} />
                      {years.map((y) => (
                        <Chip
                          key={y.id}
                          label={`${y.yearName}${y.phaseName ? ` (${y.phaseName})` : ""}`}
                          color={selectedYearFilter === String(y.yearNumber) ? "primary" : "default"}
                          onClick={() => {
                            const next = String(y.yearNumber);
                            setSelectedYearFilter(next);
                            void loadStructureDetails(selectedStructure.id, next);
                          }}
                        />
                      ))}
                    </Stack>

                    <Stack direction="row" spacing={1} sx={{ flexWrap: "wrap" }}>
                      {semesters.map((sem) => (
                        <Chip
                          key={sem.id}
                          variant="outlined"
                          label={`Y${sem.academicYearNumber} · ${sem.semesterName}${sem.phaseName ? ` [${sem.phaseName}]` : ""}`}
                        />
                      ))}
                    </Stack>

                    <Typography variant="subtitle2">Integrated / Multi-phase Qualifications</Typography>
                    {phases.map((p) => (
                      <Typography key={p.id} variant="body2">
                        Phase {p.sequenceNo}: <strong>{p.phaseName}</strong>
                        {p.qualificationName ? ` (${p.qualificationName})` : ""} · Year {p.startYear}–{p.endYear} · Semester {p.startSemester}–{p.endSemester}
                        {p.exitQualificationAllowed ? " · Exit allowed" : ""}
                      </Typography>
                    ))}
                    <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                      <TextField label="Seq #" type="number" sx={{ width: 90 }} value={phaseForm.sequenceNo}
                        onChange={(e) => setPhaseForm({ ...phaseForm, sequenceNo: e.target.value })} />
                      <TextField fullWidth label="Phase name" placeholder="e.g., B.Sc. Phase" value={phaseForm.phaseName}
                        onChange={(e) => setPhaseForm({ ...phaseForm, phaseName: e.target.value })} />
                      <TextField select fullWidth label="Qualification (optional)" value={phaseForm.qualificationId}
                        onChange={(e) => setPhaseForm({ ...phaseForm, qualificationId: e.target.value })}>
                        <MenuItem value="">None</MenuItem>
                        {degrees.filter((d) => d.status === "ACTIVE").map((d) => (
                          <MenuItem key={d.id} value={d.id}>{d.name} ({d.code})</MenuItem>
                        ))}
                      </TextField>
                    </Stack>
                    <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "center" } }}>
                      <TextField label="Start Year" type="number" value={phaseForm.startYear}
                        onChange={(e) => setPhaseForm({ ...phaseForm, startYear: e.target.value })} />
                      <TextField label="End Year" type="number" value={phaseForm.endYear}
                        onChange={(e) => setPhaseForm({ ...phaseForm, endYear: e.target.value })} />
                      <TextField label="Start Sem" type="number" value={phaseForm.startSemester}
                        onChange={(e) => setPhaseForm({ ...phaseForm, startSemester: e.target.value })} />
                      <TextField label="End Sem" type="number" value={phaseForm.endSemester}
                        onChange={(e) => setPhaseForm({ ...phaseForm, endSemester: e.target.value })} />
                      <FormControlLabel
                        control={
                          <Switch
                            checked={phaseForm.exitQualificationAllowed}
                            onChange={(e) => setPhaseForm({ ...phaseForm, exitQualificationAllowed: e.target.checked })}
                          />
                        }
                        label="Exit allowed"
                      />
                      <Button variant="outlined" disabled={busy || !phaseForm.phaseName.trim()}
                        onClick={() => void mutate(async () => {
                          await api.post(`/v1/academic/structures/${selectedStructure.id}/phases`, {
                            sequenceNo: Number(phaseForm.sequenceNo),
                            phaseName: phaseForm.phaseName.trim(),
                            qualificationId: phaseForm.qualificationId || null,
                            startYear: Number(phaseForm.startYear),
                            endYear: Number(phaseForm.endYear),
                            startSemester: Number(phaseForm.startSemester),
                            endSemester: Number(phaseForm.endSemester),
                            exitQualificationAllowed: phaseForm.exitQualificationAllowed,
                          });
                          setPhaseForm((prev) => ({
                            ...prev,
                            sequenceNo: String(Number(prev.sequenceNo) + 1),
                            phaseName: "",
                          }));
                          await loadStructureDetails(selectedStructure.id, selectedYearFilter);
                        }, "Programme phase added.")}>
                        Add phase
                      </Button>
                    </Stack>
                  </Stack>
                </Box>
              )}
            </Stack>
          ) : (
            <Stack spacing={2.5}>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "center" } }}>
                {canSelectUniversity ? (
                  <TextField select fullWidth label="University" value={genSessionForm.universityId}
                    onChange={(e) => setGenSessionForm({ ...genSessionForm, universityId: e.target.value })}>
                    {universities.filter((u) => u.status === "ACTIVE").map((u) => (
                      <MenuItem key={u.id} value={u.id}>{u.name} ({u.code})</MenuItem>
                    ))}
                  </TextField>
                ) : activeUniversityName ? (
                  <Chip color="primary" variant="outlined" label={`University: ${activeUniversityName}`} sx={{ alignSelf: "center" }} />
                ) : null}
                <TextField type="number" label="Starting year" value={genSessionForm.startYear}
                  onChange={(e) => setGenSessionForm({ ...genSessionForm, startYear: e.target.value })} />
                <TextField type="number" label="Count (1–10)" value={genSessionForm.count}
                  slotProps={{ htmlInput: { min: 1, max: 10 } }}
                  onChange={(e) => setGenSessionForm({ ...genSessionForm, count: e.target.value })} />
                <Button variant="contained" disabled={busy || !genSessionForm.universityId}
                  onClick={() => void mutate(async () => {
                    await api.post("/v1/academic/sessions/generate", {
                      universityId: genSessionForm.universityId,
                      startYear: Number(genSessionForm.startYear),
                      startMonth: 7,
                      startDay: 1,
                      count: Number(genSessionForm.count),
                    });
                  }, "Academic sessions generated.")}>
                  Generate sessions
                </Button>
              </Stack>

              {sessions.length === 0 ? (
                <Typography color="text.secondary">No academic sessions created yet.</Typography>
              ) : (
                sessions.map((ses) => (
                  <Box key={ses.id} sx={{ p: 1.75, border: 1, borderColor: "divider", borderRadius: 2 }}>
                    <Stack direction="row" spacing={1} sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap" }}>
                      <Box>
                        <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                          <Typography sx={{ fontWeight: 700 }}>{ses.sessionCode}</Typography>
                          {ses.isCurrent && <Chip size="small" color="primary" label="Current" />}
                        </Stack>
                        <Typography variant="body2" color="text.secondary">
                          {ses.universityName} · {ses.startDate} → {ses.endDate}
                        </Typography>
                      </Box>
                      {!ses.isCurrent && ses.status === "ACTIVE" && (
                        <Button size="small" disabled={busy} onClick={() => void mutate(
                          () => api.post(`/v1/academic/sessions/${ses.id}/set-current`, { version: ses.version }).then(() => undefined),
                          `${ses.sessionCode} marked as current session.`
                        )}>
                          Set current
                        </Button>
                      )}
                    </Stack>
                  </Box>
                ))
              )}
            </Stack>
          )}
        </Paper>
      </Stack>
    </Container>
  );
}

function AcademicStructureUnifiedToolbar({ tab }: { tab: string }) {
  const isSessions = tab === "sessions";
  const uq = useUnifiedQuery<Record<string, any>>({
    pageKey: isSessions ? "academic-sessions" : "academic-structures",
    moduleKey: "academic",
    resourceKey: isSessions ? "academic-sessions" : "academic-structures",
    endpointBase: isSessions ? "/v1/academic/sessions" : "/v1/academic/structures",
    exportJobBase: "/v1/exports/jobs",
    initialPageSize: 10,
  });
  return (
    <Box sx={{ mb: 2.5 }}>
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
        onRefresh={() => void uq.refresh()}
        presets={uq.presets}
        activePresetId={uq.activePresetId}
        onApplyPreset={uq.applyPreset}
        onSavePreset={uq.savePreset}
        onDeletePreset={uq.deletePreset}
        onSetDefaultPreset={uq.setDefaultPreset}
        onExport={uq.runExport}
        placeholder={isSessions ? "Search session code, status..." : "Search programme structure, pattern, status..."}
      />
    </Box>
  );
}