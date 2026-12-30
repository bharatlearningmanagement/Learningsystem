import { useCallback, useEffect, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Checkbox,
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
import SmartCodeAutocomplete from "../../shared/SmartCodeAutocomplete";
import PaginationBar from "./PaginationBar";
import { UnifiedFilterToolbar } from "../../shared/query/UnifiedFilterToolbar";
import { useUnifiedQuery } from "../../shared/query/useUnifiedQuery";

type SubjectType = "THEORY" | "PRACTICAL" | "LABORATORY" | "PROJECT" | "VIVA" | "ELECTIVE";
type AcademicStatus = "ACTIVE" | "INACTIVE";

type University = { id: string; code: string; name: string; status: AcademicStatus };
type Structure = {
  id: string;
  universityId: string;
  universityName: string;
  programmeName: string;
  specialisationName: string | null;
  structureVersion: number;
  status: AcademicStatus;
};
type AcademicYear = { id: string; yearNumber: number; yearName: string };
type Semester = { id: string; academicYearNumber: number; semesterNumber: number; semesterName: string; phaseName: string | null };
type Subject = {
  id: string;
  universityId: string;
  universityName: string;
  subjectCode: string;
  subjectName: string;
  subjectType: SubjectType;
  defaultCredits: number;
  status: AcademicStatus;
  version: number;
};
type Mapping = {
  id: string;
  programmeName: string;
  structureVersion: number;
  academicYearNumber: number;
  semesterName: string;
  phaseName: string | null;
  effectiveSubjectCode: string;
  subjectName: string;
  subjectType: SubjectType;
  credits: number;
  isMandatory: boolean;
  mappingVersion: number;
  status: AcademicStatus;
  version: number;
};
type PageRes<T> = { content: T[] };

const SUBJECT_TYPES: SubjectType[] = ["THEORY", "PRACTICAL", "LABORATORY", "PROJECT", "VIVA", "ELECTIVE"];
const sectionSx = {
  py: { xs: 2.5, sm: 3.5 },
  px: { xs: 2.5, sm: 4 },
  bgcolor: "background.paper",
  border: 1,
  borderColor: "divider",
  borderRadius: 3,
  boxShadow: "0 4px 18px rgba(30,41,59,.045)",
};

export default function SubjectsPage() {
  const role = useAuthStore((s) => s.role);
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const activeUniversityName = useTenantStore((s) => s.activeUniversityName);
  const canSelectUniversity = isPlatformOrMultiUniversityRole(role);

  const [tab, setTab] = useState<"subjects" | "mappings">("mappings");
  const [universities, setUniversities] = useState<University[]>([]);
  const [structures, setStructures] = useState<Structure[]>([]);
  const [subjects, setSubjects] = useState<Subject[]>([]);
  const [mappings, setMappings] = useState<Mapping[]>([]);

  const [subjectForm, setSubjectForm] = useState({
    universityId: "",
    subjectCode: "",
    subjectName: "",
    subjectType: "THEORY" as SubjectType,
    defaultCredits: "4",
    description: "",
  });

  // Dynamic cascading state: Structure -> Course Year -> Semester -> Subject
  const [mapStructureId, setMapStructureId] = useState("");
  const [mapYearNumber, setMapYearNumber] = useState("");
  const [mapSemesterId, setMapSemesterId] = useState("");
  const [mapSubjectId, setMapSubjectId] = useState("");
  const [mapCodeOverride, setMapCodeOverride] = useState("");
  const [mapCredits, setMapCredits] = useState("");
  const [mapMandatory, setMapMandatory] = useState(true);
  const [years, setYears] = useState<AcademicYear[]>([]);
  const [semesters, setSemesters] = useState<Semester[]>([]);

  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const subjectsUq = useUnifiedQuery<Subject>({
    pageKey: "academic-subjects",
    moduleKey: "academic",
    resourceKey: "academic-subjects",
    endpointBase: "/v1/academic/subjects",
    exportJobBase: "/v1/exports/jobs",
    initialPageSize: 10,
    enabled: tab === "subjects",
  });
  const mappingsUq = useUnifiedQuery<Mapping>({
    pageKey: "academic-programme-subject-mappings",
    moduleKey: "academic",
    resourceKey: "academic-programme-subject-mappings",
    endpointBase: "/v1/academic/programme-subject-mappings",
    exportJobBase: "/v1/exports/jobs",
    initialPageSize: 10,
    enabled: tab === "mappings",
  });

  useEffect(() => {
    if (!canSelectUniversity && activeUniversityId) {
      setSubjectForm((prev) => ({ ...prev, universityId: activeUniversityId }));
    }
  }, [canSelectUniversity, activeUniversityId]);

  const loadAll = useCallback(async () => {
    setLoading(true);
    try {
      const [uRes, stRes, subRes, mapRes] = await Promise.all([
        api.get<PageRes<University>>("/v1/academic/universities", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Structure>>("/v1/academic/structures", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Subject>>("/v1/academic/subjects", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Mapping>>("/v1/academic/programme-subject-mappings", { params: { page: 0, size: 100 } }),
      ]);
      setUniversities(uRes.data.content);
      setStructures(stRes.data.content);
      setSubjects(subRes.data.content);
      setMappings(mapRes.data.content);
    } catch (reason) {
      setError((reason as ApiError).message || "Subjects could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  // Structure -> Course Years
  useEffect(() => {
    setMapYearNumber("");
    setMapSemesterId("");
    setYears([]);
    setSemesters([]);
    if (!mapStructureId) return;
    let active = true;
    api
      .get<AcademicYear[]>(`/v1/academic/structures/${mapStructureId}/years`)
      .then((res) => { if (active) setYears(res.data); })
      .catch(() => { if (active) setYears([]); });
    return () => { active = false; };
  }, [mapStructureId]);

  // Structure + Course Year -> Semesters
  useEffect(() => {
    setMapSemesterId("");
    setSemesters([]);
    if (!mapStructureId || !mapYearNumber) return;
    let active = true;
    api
      .get<Semester[]>(`/v1/academic/structures/${mapStructureId}/semesters`, {
        params: { academicYearNumber: Number(mapYearNumber) },
      })
      .then((res) => { if (active) setSemesters(res.data); })
      .catch(() => { if (active) setSemesters([]); });
    return () => { active = false; };
  }, [mapStructureId, mapYearNumber]);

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

  const selectedStructureObj = structures.find((s) => s.id === mapStructureId);
  const universitySubjects = subjects.filter(
    (sub) => sub.status === "ACTIVE" && (!selectedStructureObj || sub.universityId === selectedStructureObj.universityId)
  );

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
            Academic Master Data · Phase 4
          </Typography>
          <Typography variant="h4" component="h1" sx={{ fontWeight: 800, color: "#FFFFFF" }}>
            Subjects & Programme Mapping
          </Typography>
          <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
            Maintain the centralised Subject Master and map subjects to versioned programme structures, semesters, and integrated phases.
          </Typography>
        </Box>

        <PageGuideCard
          title="How Subjects & Programme Mapping Work"
          purpose="Create university subject masters and map subjects to exact programme structures, years, and semesters with credits and mandatory/elective flags."
          rules="Subjects must be mapped to a programme semester before linking them to Question Bank items, Blueprints, or Examinations."
          approvers="University Admin or Exam Controller."
        />
        {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
        {success && <Alert severity="success" onClose={() => setSuccess("")}>{success}</Alert>}

        <Paper sx={sectionSx}>
          <Tabs value={tab} onChange={(_, v) => setTab(v)} sx={{ mb: 2.5 }}>
            <Tab value="mappings" label="Programme-Subject Mapping" />
            <Tab value="subjects" label="Subject Master" />
          </Tabs>

          {loading ? (
            <CircularProgress size={28} aria-label="Loading subjects" />
          ) : tab === "subjects" ? (
            <Stack spacing={2.5}>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "center" } }}>
                {canSelectUniversity ? (
                  <TextField select fullWidth label="University" value={subjectForm.universityId}
                    onChange={(e) => setSubjectForm({ ...subjectForm, universityId: e.target.value })}>
                    {universities.filter((u) => u.status === "ACTIVE").map((u) => (
                      <MenuItem key={u.id} value={u.id}>{u.name} ({u.code})</MenuItem>
                    ))}
                  </TextField>
                ) : activeUniversityName ? (
                  <Chip color="primary" variant="outlined" label={`University: ${activeUniversityName}`} sx={{ alignSelf: "center" }} />
                ) : null}
                <SmartCodeAutocomplete
                  label="Subject code"
                  placeholder="MATH-101"
                  value={subjectForm.subjectCode}
                  maxLength={40}
                  required
                  sx={{ minWidth: { sm: 240 } }}
                  options={subjects.map((s) => ({ id: s.id, code: s.subjectCode, name: s.subjectName }))}
                  onChange={(nextCode) => setSubjectForm({ ...subjectForm, subjectCode: nextCode })}
                />
                <TextField fullWidth label="Subject name" value={subjectForm.subjectName}
                  onChange={(e) => setSubjectForm({ ...subjectForm, subjectName: e.target.value })} />
              </Stack>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "center" } }}>
                <TextField select label="Subject type" value={subjectForm.subjectType} sx={{ minWidth: 180 }}
                  onChange={(e) => setSubjectForm({ ...subjectForm, subjectType: e.target.value as SubjectType })}>
                  {SUBJECT_TYPES.map((t) => <MenuItem key={t} value={t}>{t}</MenuItem>)}
                </TextField>
                <TextField type="number" label="Default credits" slotProps={{ htmlInput: { min: 0, step: 0.5 } }}
                  value={subjectForm.defaultCredits}
                  onChange={(e) => setSubjectForm({ ...subjectForm, defaultCredits: e.target.value })} />
                <Button variant="contained"
                  disabled={busy || !subjectForm.universityId || !subjectForm.subjectCode.trim() || !subjectForm.subjectName.trim()}
                  onClick={() => void mutate(async () => {
                    await api.post("/v1/academic/subjects", {
                      universityId: subjectForm.universityId,
                      subjectCode: subjectForm.subjectCode.trim(),
                      subjectName: subjectForm.subjectName.trim(),
                      description: subjectForm.description.trim() || null,
                      subjectType: subjectForm.subjectType,
                      defaultCredits: Number(subjectForm.defaultCredits),
                    });
                    setSubjectForm({ ...subjectForm, subjectCode: "", subjectName: "", description: "" });
                  }, "Subject created.")}>
                  Add subject
                </Button>
              </Stack>
              <UnifiedFilterToolbar
                metadata={subjectsUq.metadata}
                searchInput={subjectsUq.searchInput}
                onSearchInputChange={subjectsUq.setSearchInput}
                onSearchSubmit={subjectsUq.submitSearchNow}
                filters={subjectsUq.filters}
                combinator={subjectsUq.combinator}
                onApplyFilters={subjectsUq.applyFilters}
                dateRange={subjectsUq.dateRange}
                onApplyDateRange={subjectsUq.applyDateRange}
                sort={subjectsUq.sort}
                onApplySort={subjectsUq.applySort}
                totalElements={subjectsUq.totalElements}
                selectedCount={subjectsUq.selectedIds.length}
                loading={subjectsUq.loading}
                exporting={subjectsUq.exporting}
                error={subjectsUq.error}
                notice={subjectsUq.notice}
                onDismissError={() => subjectsUq.setError("")}
                onDismissNotice={() => subjectsUq.setNotice("")}
                onClearAll={subjectsUq.clearAll}
                onRefresh={() => void subjectsUq.refresh()}
                presets={subjectsUq.presets}
                activePresetId={subjectsUq.activePresetId}
                onApplyPreset={subjectsUq.applyPreset}
                onSavePreset={subjectsUq.savePreset}
                onDeletePreset={subjectsUq.deletePreset}
                onSetDefaultPreset={subjectsUq.setDefaultPreset}
                onExport={subjectsUq.runExport}
                placeholder="Search subject code, name, type, status..."
              />
              {subjectsUq.rows.map((sub) => (
                <Box key={sub.id} sx={{ p: 1.75, border: 1, borderColor: subjectsUq.selectedIds.includes(sub.id) ? "primary.main" : "divider", borderRadius: 2 }}>
                  <Stack direction="row" spacing={1} sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap" }}>
                    <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                      <Checkbox
                        size="small"
                        checked={subjectsUq.selectedIds.includes(sub.id)}
                        onChange={() => subjectsUq.toggleSelectId(sub.id)}
                        slotProps={{ input: { "aria-label": `Select ${sub.subjectCode}` } }}
                      />
                      <Box>
                        <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                          <Typography sx={{ fontWeight: 700 }}>{sub.subjectName} ({sub.subjectCode})</Typography>
                          <Chip size="small" label={sub.subjectType} variant="outlined" />
                          <Chip size="small" label={`${sub.defaultCredits} credits`} />
                        </Stack>
                        <Typography variant="body2" color="text.secondary">{sub.universityName}</Typography>
                      </Box>
                    </Stack>
                    <Button size="small" disabled={busy} onClick={() => void mutate(
                      () => api.post(`/v1/academic/subjects/${sub.id}/status`, {
                        version: sub.version, status: sub.status === "ACTIVE" ? "INACTIVE" : "ACTIVE",
                      }).then(() => undefined),
                      "Subject status updated."
                    ).then(() => void subjectsUq.refresh())}>
                      {sub.status === "ACTIVE" ? "Deactivate" : "Activate"}
                    </Button>
                  </Stack>
                </Box>
              ))}
              {subjectsUq.rows.length === 0 && !subjectsUq.loading && (
                <Typography color="text.secondary">No subjects match the current search and filter criteria.</Typography>
              )}
              <PaginationBar
                totalItems={subjectsUq.totalElements}
                page={subjectsUq.page}
                pageSize={subjectsUq.size}
                onPageChange={subjectsUq.setPage}
                onPageSizeChange={subjectsUq.setSize}
                pageSizeOptions={[10, 20, 50, 100]}
              />
            </Stack>
          ) : (
            <Stack spacing={2.5}>
              <Alert severity="info">
                Dynamic cascade: Programme Structure → Course Year → Semester → Subject.
              </Alert>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                <TextField select fullWidth label="Programme structure" value={mapStructureId}
                  onChange={(e) => setMapStructureId(e.target.value)}>
                  {structures.filter((s) => s.status === "ACTIVE").map((s) => (
                    <MenuItem key={s.id} value={s.id}>
                      {s.universityName} · {s.programmeName}{s.specialisationName ? ` — ${s.specialisationName}` : ""} (v{s.structureVersion})
                    </MenuItem>
                  ))}
                </TextField>
                <TextField select label="Course year" value={mapYearNumber} disabled={!mapStructureId} sx={{ minWidth: 160 }}
                  onChange={(e) => setMapYearNumber(e.target.value)}>
                  {years.map((y) => <MenuItem key={y.id} value={String(y.yearNumber)}>{y.yearName}</MenuItem>)}
                </TextField>
                <TextField select label="Semester" value={mapSemesterId} disabled={!mapYearNumber} sx={{ minWidth: 200 }}
                  onChange={(e) => setMapSemesterId(e.target.value)}>
                  {semesters.map((s) => (
                    <MenuItem key={s.id} value={s.id}>{s.semesterName}{s.phaseName ? ` [${s.phaseName}]` : ""}</MenuItem>
                  ))}
                </TextField>
              </Stack>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "center" } }}>
                <TextField select fullWidth label="Subject" value={mapSubjectId} disabled={!mapSemesterId}
                  onChange={(e) => {
                    setMapSubjectId(e.target.value);
                    const found = subjects.find((s) => s.id === e.target.value);
                    if (found) setMapCredits(String(found.defaultCredits));
                  }}>
                  {universitySubjects.map((s) => (
                    <MenuItem key={s.id} value={s.id}>{s.subjectName} ({s.subjectCode})</MenuItem>
                  ))}
                </TextField>
                <SmartCodeAutocomplete
                  label="Code override"
                  placeholder="Optional override"
                  value={mapCodeOverride}
                  maxLength={30}
                  fullWidth={false}
                  sx={{ minWidth: 210 }}
                  options={mappings.map((m) => ({
                    id: m.id,
                    code: m.effectiveSubjectCode,
                    name: `${m.subjectName} · ${m.programmeName}`,
                  }))}
                  helperText="Optional — flags existing codes"
                  onChange={(nextCode) => setMapCodeOverride(nextCode)}
                />
                <TextField type="number" label="Credits" value={mapCredits} sx={{ width: 120 }}
                  slotProps={{ htmlInput: { min: 0, step: 0.5 } }}
                  onChange={(e) => setMapCredits(e.target.value)} />
                <FormControlLabel
                  control={<Switch checked={mapMandatory} onChange={(e) => setMapMandatory(e.target.checked)} />}
                  label="Mandatory"
                />
                <Button variant="contained"
                  disabled={busy || !mapStructureId || !mapSemesterId || !mapSubjectId}
                  onClick={() => void mutate(async () => {
                    await api.post("/v1/academic/programme-subject-mappings", {
                      programmeStructureId: mapStructureId,
                      semesterId: mapSemesterId,
                      subjectId: mapSubjectId,
                      subjectCodeOverride: mapCodeOverride.trim() || null,
                      credits: mapCredits.trim() ? Number(mapCredits) : null,
                      isMandatory: mapMandatory,
                    });
                    setMapSubjectId("");
                    setMapCodeOverride("");
                  }, "Subject mapped to programme structure.")}>
                  Map subject
                </Button>
              </Stack>

              <UnifiedFilterToolbar
                metadata={mappingsUq.metadata}
                searchInput={mappingsUq.searchInput}
                onSearchInputChange={mappingsUq.setSearchInput}
                onSearchSubmit={mappingsUq.submitSearchNow}
                filters={mappingsUq.filters}
                combinator={mappingsUq.combinator}
                onApplyFilters={mappingsUq.applyFilters}
                dateRange={mappingsUq.dateRange}
                onApplyDateRange={mappingsUq.applyDateRange}
                sort={mappingsUq.sort}
                onApplySort={mappingsUq.applySort}
                totalElements={mappingsUq.totalElements}
                selectedCount={mappingsUq.selectedIds.length}
                loading={mappingsUq.loading}
                exporting={mappingsUq.exporting}
                error={mappingsUq.error}
                notice={mappingsUq.notice}
                onDismissError={() => mappingsUq.setError("")}
                onDismissNotice={() => mappingsUq.setNotice("")}
                onClearAll={mappingsUq.clearAll}
                onRefresh={() => void mappingsUq.refresh()}
                presets={mappingsUq.presets}
                activePresetId={mappingsUq.activePresetId}
                onApplyPreset={mappingsUq.applyPreset}
                onSavePreset={mappingsUq.savePreset}
                onDeletePreset={mappingsUq.deletePreset}
                onSetDefaultPreset={mappingsUq.setDefaultPreset}
                onExport={mappingsUq.runExport}
                placeholder="Search programme, semester, subject code/name..."
              />

              {mappingsUq.rows.length === 0 && !mappingsUq.loading ? (
                <Typography color="text.secondary">No subject mappings match the current search and filter criteria.</Typography>
              ) : (
                <>
                  {mappingsUq.rows.map((m) => (
                    <Box key={m.id} sx={{ p: 1.75, border: 1, borderColor: mappingsUq.selectedIds.includes(m.id) ? "primary.main" : "divider", borderRadius: 2 }}>
                      <Stack direction="row" spacing={1} sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap" }}>
                        <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                          <Checkbox
                            size="small"
                            checked={mappingsUq.selectedIds.includes(m.id)}
                            onChange={() => mappingsUq.toggleSelectId(m.id)}
                            slotProps={{ input: { "aria-label": `Select mapping ${m.effectiveSubjectCode}` } }}
                          />
                          <Box>
                            <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                              <Typography sx={{ fontWeight: 700 }}>
                                {m.subjectName} ({m.effectiveSubjectCode})
                              </Typography>
                              <Chip size="small" label={m.isMandatory ? "Mandatory" : "Elective"}
                                color={m.isMandatory ? "primary" : "default"} />
                              <Chip size="small" label={`${m.credits} cr`} variant="outlined" />
                              {m.phaseName && <Chip size="small" color="info" label={m.phaseName} />}
                            </Stack>
                            <Typography variant="body2" color="text.secondary">
                              {m.programmeName} (v{m.structureVersion}) → Year {m.academicYearNumber} · {m.semesterName}
                            </Typography>
                          </Box>
                        </Stack>
                        <Button size="small" disabled={busy} onClick={() => void mutate(
                          () => api.post(`/v1/academic/programme-subject-mappings/${m.id}/status`, {
                            version: m.version, status: m.status === "ACTIVE" ? "INACTIVE" : "ACTIVE",
                          }).then(() => undefined),
                          "Mapping status updated."
                        ).then(() => void mappingsUq.refresh())}>
                          {m.status === "ACTIVE" ? "Deactivate" : "Activate"}
                        </Button>
                      </Stack>
                    </Box>
                  ))}
                  <PaginationBar
                    totalItems={mappingsUq.totalElements}
                    page={mappingsUq.page}
                    pageSize={mappingsUq.size}
                    onPageChange={mappingsUq.setPage}
                    onPageSizeChange={mappingsUq.setSize}
                    pageSizeOptions={[10, 20, 50, 100]}
                  />
                </>
              )}
            </Stack>
          )}
        </Paper>
      </Stack>
    </Container>
  );
}