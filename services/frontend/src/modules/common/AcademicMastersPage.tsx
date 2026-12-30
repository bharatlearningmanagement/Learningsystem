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
import SmartCodeAutocomplete from "../../shared/SmartCodeAutocomplete";
import { UnifiedFilterToolbar } from "../../shared/query/UnifiedFilterToolbar";
import { useUnifiedQuery } from "../../shared/query/useUnifiedQuery";

type AcademicStatus = "ACTIVE" | "INACTIVE";
type DegreeLevel =
  | "CERTIFICATE"
  | "DIPLOMA"
  | "UNDERGRADUATE"
  | "POSTGRADUATE"
  | "INTEGRATED"
  | "DOCTORAL"
  | "OTHER";

type University = { id: string; code: string; name: string; status: AcademicStatus };
type Department = {
  id: string;
  universityId: string;
  universityName: string;
  code: string;
  name: string;
  description: string | null;
  status: AcademicStatus;
  version: number;
};
type ProgrammeType = {
  id: string;
  code: string;
  name: string;
  description: string | null;
  isIntegrated: boolean;
  status: AcademicStatus;
  version: number;
};
type Degree = {
  id: string;
  code: string;
  name: string;
  degreeLevel: DegreeLevel;
  description: string | null;
  status: AcademicStatus;
  version: number;
};
type Programme = {
  id: string;
  degreeId: string;
  degreeName: string;
  programmeTypeId: string;
  programmeTypeName: string;
  isIntegrated: boolean;
  code: string;
  name: string;
  description: string | null;
  status: AcademicStatus;
  version: number;
};
type Specialisation = {
  id: string;
  code: string;
  name: string;
  description: string | null;
  status: AcademicStatus;
  version: number;
};
type Offering = {
  id: string;
  universityId: string;
  universityName: string;
  departmentId: string;
  departmentName: string;
  degreeId: string;
  degreeName: string;
  programmeId: string;
  programmeName: string;
  programmeTypeName: string;
  isIntegrated: boolean;
  specialisationId: string | null;
  specialisationName: string | null;
  effectiveFrom: string | null;
  effectiveTo: string | null;
  status: AcademicStatus;
  version: number;
};
type PageRes<T> = { content: T[] };

const DEGREE_LEVELS: DegreeLevel[] = [
  "CERTIFICATE",
  "DIPLOMA",
  "UNDERGRADUATE",
  "POSTGRADUATE",
  "INTEGRATED",
  "DOCTORAL",
  "OTHER",
];

const sectionSx = {
  py: { xs: 2.5, sm: 3.5 },
  px: { xs: 2.5, sm: 4 },
  bgcolor: "background.paper",
  border: 1,
  borderColor: "divider",
  borderRadius: 3,
  boxShadow: "0 4px 18px rgba(30,41,59,.045)",
};

export default function AcademicMastersPage() {
  const role = useAuthStore((s) => s.role);
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const activeUniversityName = useTenantStore((s) => s.activeUniversityName);
  const canSelectUniversity = isPlatformOrMultiUniversityRole(role);

  const [tab, setTab] = useState<
    "departments" | "types" | "degrees" | "programmes" | "specialisations" | "offerings"
  >("offerings");

  const [universities, setUniversities] = useState<University[]>([]);
  const [departments, setDepartments] = useState<Department[]>([]);
  const [programmeTypes, setProgrammeTypes] = useState<ProgrammeType[]>([]);
  const [degrees, setDegrees] = useState<Degree[]>([]);
  const [programmes, setProgrammes] = useState<Programme[]>([]);
  const [specialisations, setSpecialisations] = useState<Specialisation[]>([]);
  const [offerings, setOfferings] = useState<Offering[]>([]);

  // Cascading dropdown state for Programme Offerings
  const [offUniversityId, setOffUniversityId] = useState("");
  const [offDepartmentId, setOffDepartmentId] = useState("");
  const [offDegreeId, setOffDegreeId] = useState("");
  const [offProgrammeId, setOffProgrammeId] = useState("");
  const [offSpecialisationId, setOffSpecialisationId] = useState("");
  const [offFrom, setOffFrom] = useState("");
  const [offTo, setOffTo] = useState("");
  const [offDepartments, setOffDepartments] = useState<Department[]>([]);
  const [offProgrammes, setOffProgrammes] = useState<Programme[]>([]);

  // Form states for master creation
  const [deptForm, setDeptForm] = useState({ universityId: "", code: "", name: "", description: "" });
  const [typeForm, setTypeForm] = useState({ code: "", name: "", description: "", isIntegrated: false });
  const [degreeForm, setDegreeForm] = useState({
    code: "", name: "", degreeLevel: "UNDERGRADUATE" as DegreeLevel, description: "",
  });
  const [progForm, setProgForm] = useState({ degreeId: "", programmeTypeId: "", code: "", name: "", description: "" });
  const [specForm, setSpecForm] = useState({ code: "", name: "", description: "" });

  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const loadAll = useCallback(async () => {
    setLoading(true);
    try {
      const [uRes, dRes, tRes, dgRes, pRes, sRes, oRes] = await Promise.all([
        api.get<PageRes<University>>("/v1/academic/universities", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Department>>("/v1/academic/departments", { params: { page: 0, size: 100 } }),
        api.get<PageRes<ProgrammeType>>("/v1/academic/programme-types", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Degree>>("/v1/academic/degrees", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Programme>>("/v1/academic/programmes", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Specialisation>>("/v1/academic/specialisations", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Offering>>("/v1/academic/programme-offerings", { params: { page: 0, size: 100 } }),
      ]);
      setUniversities(uRes.data.content);
      setDepartments(dRes.data.content);
      setProgrammeTypes(tRes.data.content);
      setDegrees(dgRes.data.content);
      setProgrammes(pRes.data.content);
      setSpecialisations(sRes.data.content);
      setOfferings(oRes.data.content);
    } catch (reason) {
      setError((reason as ApiError).message || "Academic masters could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  useEffect(() => {
    if (!canSelectUniversity && activeUniversityId) {
      setOffUniversityId(activeUniversityId);
      setDeptForm((prev) => ({ ...prev, universityId: activeUniversityId }));
    }
  }, [canSelectUniversity, activeUniversityId]);

  // Dynamic dependent reload: University -> Departments
  useEffect(() => {
    setOffDepartmentId("");
    setOffDepartments([]);
    if (!offUniversityId) return;
    let active = true;
    api
      .get<PageRes<Department>>("/v1/academic/departments", {
        params: { universityId: offUniversityId, status: "ACTIVE", page: 0, size: 100 },
      })
      .then((res) => { if (active) setOffDepartments(res.data.content); })
      .catch(() => { if (active) setOffDepartments([]); });
    return () => { active = false; };
  }, [offUniversityId]);

  // Dynamic dependent reload: Degree -> Programmes
  useEffect(() => {
    setOffProgrammeId("");
    setOffSpecialisationId("");
    setOffProgrammes([]);
    if (!offDegreeId) return;
    let active = true;
    api
      .get<PageRes<Programme>>("/v1/academic/programmes", {
        params: { degreeId: offDegreeId, status: "ACTIVE", page: 0, size: 100 },
      })
      .then((res) => { if (active) setOffProgrammes(res.data.content); })
      .catch(() => { if (active) setOffProgrammes([]); });
    return () => { active = false; };
  }, [offDegreeId]);

  const mutate = async (action: () => Promise<void>, okMsg: string) => {
    setBusy(true);
    setError("");
    setSuccess("");
    try {
      await action();
      setSuccess(okMsg);
      await loadAll();
    } catch (reason) {
      setError((reason as ApiError).message || "Operation failed.");
    } finally {
      setBusy(false);
    }
  };

  const toggleStatus = (resource: string, id: string, version: number, status: AcademicStatus) => {
    const next: AcademicStatus = status === "ACTIVE" ? "INACTIVE" : "ACTIVE";
    return mutate(
      () => api.post(`/v1/academic/${resource}/${id}/status`, { version, status: next }).then(() => undefined),
      `Status updated to ${next}.`
    );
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
          <Typography
            variant="overline"
            sx={{ color: "#FDE68A", fontWeight: 700, letterSpacing: ".08em" }}
          >
            Academic Master Data · Phase 2
          </Typography>
          <Typography variant="h4" component="h1" sx={{ fontWeight: 800, color: "#FFFFFF" }}>
            Academic Masters
          </Typography>
          <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
            Manage departments, programme types, degrees, programmes, reusable specialisations, and programme offerings.
          </Typography>
        </Box>

        <PageGuideCard
          title="How Academic Masters Work"
          purpose="Configure university departments, programme types, degrees, programmes, reusable specialisations, and programme offerings in one cascading hierarchy."
          rules="Follow the cascade: Department → Degree → Programme → Specialisation → Programme Offering. Changing a parent clears dependent selections."
          approvers="University Admin (for own university academic configuration)."
        />
        {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
        {success && <Alert severity="success" onClose={() => setSuccess("")}>{success}</Alert>}

        <Paper sx={sectionSx}>
          <Tabs
            value={tab}
            onChange={(_, v) => setTab(v)}
            variant="scrollable"
            scrollButtons="auto"
            sx={{ mb: 2 }}
          >
            <Tab value="offerings" label="Programme Offerings" />
            <Tab value="departments" label="Departments" />
            <Tab value="types" label="Programme Types" />
            <Tab value="degrees" label="Degrees" />
            <Tab value="programmes" label="Programmes" />
            <Tab value="specialisations" label="Specialisations" />
          </Tabs>
          <AcademicMastersUnifiedToolbar tab={tab} />

          {loading ? (
            <CircularProgress size={28} aria-label="Loading academic masters" />
          ) : tab === "departments" ? (
            <Stack spacing={2.5}>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "center" } }}>
                {canSelectUniversity ? (
                  <TextField select fullWidth label="University" value={deptForm.universityId}
                    onChange={(e) => setDeptForm({ ...deptForm, universityId: e.target.value })}>
                    {universities.filter((u) => u.status === "ACTIVE").map((u) => (
                      <MenuItem key={u.id} value={u.id}>{u.name} ({u.code})</MenuItem>
                    ))}
                  </TextField>
                ) : activeUniversityName ? (
                  <Chip color="primary" variant="outlined" label={`University: ${activeUniversityName}`} sx={{ alignSelf: "center" }} />
                ) : null}
                <SmartCodeAutocomplete
                  label="Code"
                  value={deptForm.code}
                  maxLength={20}
                  required
                  sx={{ minWidth: { sm: 220 } }}
                  options={departments.map((d) => ({ id: d.id, code: d.code, name: d.name }))}
                  onChange={(nextCode) => setDeptForm({ ...deptForm, code: nextCode })}
                />
                <TextField fullWidth label="Department name" value={deptForm.name}
                  onChange={(e) => setDeptForm({ ...deptForm, name: e.target.value })} />
                <Button variant="contained" disabled={busy || !deptForm.universityId || !deptForm.code.trim() || !deptForm.name.trim()}
                  onClick={() => void mutate(async () => {
                    await api.post("/v1/academic/departments", {
                      universityId: deptForm.universityId, code: deptForm.code.trim(),
                      name: deptForm.name.trim(), description: deptForm.description.trim() || null,
                    });
                    setDeptForm({ universityId: deptForm.universityId, code: "", name: "", description: "" });
                  }, "Department created.")}>
                  Add
                </Button>
              </Stack>
              {departments.map((d) => (
                <Box key={d.id} sx={{ p: 1.75, border: 1, borderColor: "divider", borderRadius: 2 }}>
                  <Stack direction="row" spacing={1} sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap" }}>
                    <Box>
                      <Typography sx={{ fontWeight: 700 }}>{d.name} ({d.code})</Typography>
                      <Typography variant="body2" color="text.secondary">{d.universityName}</Typography>
                    </Box>
                    <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                      <Chip size="small" color={d.status === "ACTIVE" ? "success" : "default"} label={d.status} />
                      <Button size="small" disabled={busy} onClick={() => void toggleStatus("departments", d.id, d.version, d.status)}>
                        {d.status === "ACTIVE" ? "Deactivate" : "Activate"}
                      </Button>
                    </Stack>
                  </Stack>
                </Box>
              ))}
            </Stack>
          ) : tab === "types" ? (
            <Stack spacing={2.5}>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "center" } }}>
                <SmartCodeAutocomplete
                  label="Code"
                  placeholder="INTEGRATED"
                  value={typeForm.code}
                  maxLength={30}
                  required
                  sx={{ minWidth: { sm: 220 } }}
                  options={programmeTypes.map((pt) => ({ id: pt.id, code: pt.code, name: pt.name }))}
                  onChange={(nextCode) => setTypeForm({ ...typeForm, code: nextCode })}
                />
                <TextField fullWidth label="Programme type name" placeholder="Integrated Dual Degree" value={typeForm.name}
                  onChange={(e) => setTypeForm({ ...typeForm, name: e.target.value })} />
                <FormControlLabel
                  control={<Switch checked={typeForm.isIntegrated}
                    onChange={(e) => setTypeForm({ ...typeForm, isIntegrated: e.target.checked })} />}
                  label="Integrated"
                />
                <Button variant="contained" disabled={busy || !typeForm.code.trim() || !typeForm.name.trim()}
                  onClick={() => void mutate(async () => {
                    await api.post("/v1/academic/programme-types", {
                      code: typeForm.code.trim(), name: typeForm.name.trim(),
                      description: typeForm.description.trim() || null, isIntegrated: typeForm.isIntegrated,
                    });
                    setTypeForm({ code: "", name: "", description: "", isIntegrated: false });
                  }, "Programme type created.")}>
                  Add
                </Button>
              </Stack>
              {programmeTypes.map((pt) => (
                <Box key={pt.id} sx={{ p: 1.75, border: 1, borderColor: "divider", borderRadius: 2 }}>
                  <Stack direction="row" spacing={1} sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap" }}>
                    <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                      <Typography sx={{ fontWeight: 700 }}>{pt.name} ({pt.code})</Typography>
                      {pt.isIntegrated && <Chip size="small" color="info" label="Integrated" />}
                    </Stack>
                    <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                      <Chip size="small" color={pt.status === "ACTIVE" ? "success" : "default"} label={pt.status} />
                      <Button size="small" disabled={busy} onClick={() => void toggleStatus("programme-types", pt.id, pt.version, pt.status)}>
                        {pt.status === "ACTIVE" ? "Deactivate" : "Activate"}
                      </Button>
                    </Stack>
                  </Stack>
                </Box>
              ))}
            </Stack>
          ) : tab === "degrees" ? (
            <Stack spacing={2.5}>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                <SmartCodeAutocomplete
                  label="Code"
                  placeholder="BSC"
                  value={degreeForm.code}
                  maxLength={30}
                  required
                  sx={{ minWidth: { sm: 220 } }}
                  options={degrees.map((dg) => ({ id: dg.id, code: dg.code, name: dg.name }))}
                  onChange={(nextCode) => setDegreeForm({ ...degreeForm, code: nextCode })}
                />
                <TextField fullWidth label="Degree name" placeholder="Bachelor of Science" value={degreeForm.name}
                  onChange={(e) => setDegreeForm({ ...degreeForm, name: e.target.value })} />
                <TextField select label="Level" value={degreeForm.degreeLevel} sx={{ minWidth: 190 }}
                  onChange={(e) => setDegreeForm({ ...degreeForm, degreeLevel: e.target.value as DegreeLevel })}>
                  {DEGREE_LEVELS.map((lvl) => <MenuItem key={lvl} value={lvl}>{lvl}</MenuItem>)}
                </TextField>
                <Button variant="contained" disabled={busy || !degreeForm.code.trim() || !degreeForm.name.trim()}
                  onClick={() => void mutate(async () => {
                    await api.post("/v1/academic/degrees", {
                      code: degreeForm.code.trim(), name: degreeForm.name.trim(),
                      degreeLevel: degreeForm.degreeLevel, description: degreeForm.description.trim() || null,
                    });
                    setDegreeForm({ code: "", name: "", degreeLevel: "UNDERGRADUATE", description: "" });
                  }, "Degree created.")}>
                  Add
                </Button>
              </Stack>
              {degrees.map((dg) => (
                <Box key={dg.id} sx={{ p: 1.75, border: 1, borderColor: "divider", borderRadius: 2 }}>
                  <Stack direction="row" spacing={1} sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap" }}>
                    <Box>
                      <Typography sx={{ fontWeight: 700 }}>{dg.name} ({dg.code})</Typography>
                      <Typography variant="body2" color="text.secondary">{dg.degreeLevel}</Typography>
                    </Box>
                    <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                      <Chip size="small" color={dg.status === "ACTIVE" ? "success" : "default"} label={dg.status} />
                      <Button size="small" disabled={busy} onClick={() => void toggleStatus("degrees", dg.id, dg.version, dg.status)}>
                        {dg.status === "ACTIVE" ? "Deactivate" : "Activate"}
                      </Button>
                    </Stack>
                  </Stack>
                </Box>
              ))}
            </Stack>
          ) : tab === "programmes" ? (
            <Stack spacing={2.5}>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                <TextField select fullWidth label="Degree" value={progForm.degreeId}
                  onChange={(e) => setProgForm({ ...progForm, degreeId: e.target.value })}>
                  {degrees.filter((d) => d.status === "ACTIVE").map((d) => (
                    <MenuItem key={d.id} value={d.id}>{d.name} ({d.code})</MenuItem>
                  ))}
                </TextField>
                <TextField select fullWidth label="Programme type" value={progForm.programmeTypeId}
                  onChange={(e) => setProgForm({ ...progForm, programmeTypeId: e.target.value })}>
                  {programmeTypes.filter((t) => t.status === "ACTIVE").map((t) => (
                    <MenuItem key={t.id} value={t.id}>{t.name}</MenuItem>
                  ))}
                </TextField>
              </Stack>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                <SmartCodeAutocomplete
                  label="Code"
                  placeholder="BSC-MATH"
                  value={progForm.code}
                  maxLength={40}
                  required
                  sx={{ minWidth: { sm: 220 } }}
                  options={programmes.map((p) => ({ id: p.id, code: p.code, name: p.name }))}
                  onChange={(nextCode) => setProgForm({ ...progForm, code: nextCode })}
                />
                <TextField fullWidth label="Programme name" value={progForm.name}
                  onChange={(e) => setProgForm({ ...progForm, name: e.target.value })} />
                <Button variant="contained"
                  disabled={busy || !progForm.degreeId || !progForm.programmeTypeId || !progForm.code.trim() || !progForm.name.trim()}
                  onClick={() => void mutate(async () => {
                    await api.post("/v1/academic/programmes", {
                      degreeId: progForm.degreeId, programmeTypeId: progForm.programmeTypeId,
                      code: progForm.code.trim(), name: progForm.name.trim(),
                      description: progForm.description.trim() || null,
                    });
                    setProgForm({ ...progForm, code: "", name: "", description: "" });
                  }, "Programme created.")}>
                  Add
                </Button>
              </Stack>
              {programmes.map((p) => (
                <Box key={p.id} sx={{ p: 1.75, border: 1, borderColor: "divider", borderRadius: 2 }}>
                  <Stack direction="row" spacing={1} sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap" }}>
                    <Box>
                      <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                        <Typography sx={{ fontWeight: 700 }}>{p.name} ({p.code})</Typography>
                        {p.isIntegrated && <Chip size="small" color="info" label="Integrated" />}
                      </Stack>
                      <Typography variant="body2" color="text.secondary">
                        {p.degreeName} · {p.programmeTypeName}
                      </Typography>
                    </Box>
                    <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                      <Chip size="small" color={p.status === "ACTIVE" ? "success" : "default"} label={p.status} />
                      <Button size="small" disabled={busy} onClick={() => void toggleStatus("programmes", p.id, p.version, p.status)}>
                        {p.status === "ACTIVE" ? "Deactivate" : "Activate"}
                      </Button>
                    </Stack>
                  </Stack>
                </Box>
              ))}
            </Stack>
          ) : tab === "specialisations" ? (
            <Stack spacing={2.5}>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                <SmartCodeAutocomplete
                  label="Code"
                  placeholder="MATH"
                  value={specForm.code}
                  maxLength={40}
                  required
                  sx={{ minWidth: { sm: 220 } }}
                  options={specialisations.map((s) => ({ id: s.id, code: s.code, name: s.name }))}
                  onChange={(nextCode) => setSpecForm({ ...specForm, code: nextCode })}
                />
                <TextField fullWidth label="Specialisation name" placeholder="Mathematics" value={specForm.name}
                  onChange={(e) => setSpecForm({ ...specForm, name: e.target.value })} />
                <Button variant="contained" disabled={busy || !specForm.code.trim() || !specForm.name.trim()}
                  onClick={() => void mutate(async () => {
                    await api.post("/v1/academic/specialisations", {
                      code: specForm.code.trim(), name: specForm.name.trim(),
                      description: specForm.description.trim() || null,
                    });
                    setSpecForm({ code: "", name: "", description: "" });
                  }, "Specialisation created.")}>
                  Add
                </Button>
              </Stack>
              {specialisations.map((s) => (
                <Box key={s.id} sx={{ p: 1.75, border: 1, borderColor: "divider", borderRadius: 2 }}>
                  <Stack direction="row" spacing={1} sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap" }}>
                    <Typography sx={{ fontWeight: 700 }}>{s.name} ({s.code})</Typography>
                    <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                      <Chip size="small" color={s.status === "ACTIVE" ? "success" : "default"} label={s.status} />
                      <Button size="small" disabled={busy} onClick={() => void toggleStatus("specialisations", s.id, s.version, s.status)}>
                        {s.status === "ACTIVE" ? "Deactivate" : "Activate"}
                      </Button>
                    </Stack>
                  </Stack>
                </Box>
              ))}
            </Stack>
          ) : (
            <Stack spacing={2.5}>
              <Alert severity="info">
                Dynamic cascade: University → Department → Degree → Programme → Specialisation. Changing a parent resets dependent selections.
              </Alert>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "center" } }}>
                {canSelectUniversity ? (
                  <TextField select fullWidth label="University" value={offUniversityId}
                    onChange={(e) => setOffUniversityId(e.target.value)}>
                    {universities.filter((u) => u.status === "ACTIVE").map((u) => (
                      <MenuItem key={u.id} value={u.id}>{u.name} ({u.code})</MenuItem>
                    ))}
                  </TextField>
                ) : activeUniversityName ? (
                  <Chip color="primary" variant="outlined" label={`University: ${activeUniversityName}`} sx={{ alignSelf: "center" }} />
                ) : null}
                <TextField select fullWidth label="Department" value={offDepartmentId} disabled={!offUniversityId}
                  onChange={(e) => setOffDepartmentId(e.target.value)}>
                  {offDepartments.map((d) => (
                    <MenuItem key={d.id} value={d.id}>{d.name} ({d.code})</MenuItem>
                  ))}
                </TextField>
              </Stack>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
                <TextField select fullWidth label="Degree" value={offDegreeId}
                  onChange={(e) => setOffDegreeId(e.target.value)}>
                  {degrees.filter((d) => d.status === "ACTIVE").map((d) => (
                    <MenuItem key={d.id} value={d.id}>{d.name} ({d.code})</MenuItem>
                  ))}
                </TextField>
                <TextField select fullWidth label="Programme" value={offProgrammeId} disabled={!offDegreeId}
                  onChange={(e) => setOffProgrammeId(e.target.value)}>
                  {offProgrammes.map((p) => (
                    <MenuItem key={p.id} value={p.id}>{p.name} ({p.code})</MenuItem>
                  ))}
                </TextField>
                <TextField select fullWidth label="Specialisation (optional)" value={offSpecialisationId}
                  disabled={!offProgrammeId} onChange={(e) => setOffSpecialisationId(e.target.value)}>
                  <MenuItem value="">General (no specialisation)</MenuItem>
                  {specialisations.filter((s) => s.status === "ACTIVE").map((s) => (
                    <MenuItem key={s.id} value={s.id}>{s.name} ({s.code})</MenuItem>
                  ))}
                </TextField>
              </Stack>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "center" } }}>
                <TextField type="date" label="Effective from" slotProps={{ inputLabel: { shrink: true } }}
                  value={offFrom} onChange={(e) => setOffFrom(e.target.value)} />
                <TextField type="date" label="Effective to" slotProps={{ inputLabel: { shrink: true } }}
                  value={offTo} onChange={(e) => setOffTo(e.target.value)} />
                <Button variant="contained"
                  disabled={busy || !offUniversityId || !offDepartmentId || !offProgrammeId}
                  onClick={() => void mutate(async () => {
                    await api.post("/v1/academic/programme-offerings", {
                      universityId: offUniversityId,
                      departmentId: offDepartmentId,
                      programmeId: offProgrammeId,
                      specialisationId: offSpecialisationId || null,
                      effectiveFrom: offFrom || null,
                      effectiveTo: offTo || null,
                    });
                    setOffSpecialisationId("");
                    setOffFrom("");
                    setOffTo("");
                  }, "Programme offering created.")}>
                  Create offering
                </Button>
              </Stack>

              {offerings.length === 0 ? (
                <Typography color="text.secondary">No programme offerings created yet.</Typography>
              ) : (
                offerings.map((o) => (
                  <Box key={o.id} sx={{ p: 1.75, border: 1, borderColor: "divider", borderRadius: 2 }}>
                    <Stack direction={{ xs: "column", sm: "row" }} spacing={1}
                      sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}>
                      <Box>
                        <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                          <Typography sx={{ fontWeight: 700 }}>
                            {o.programmeName}{o.specialisationName ? ` — ${o.specialisationName}` : ""}
                          </Typography>
                          {o.isIntegrated && <Chip size="small" color="info" label="Integrated" />}
                        </Stack>
                        <Typography variant="body2" color="text.secondary">
                          {o.universityName} → {o.departmentName} → {o.degreeName} · {o.programmeTypeName}
                        </Typography>
                      </Box>
                      <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                        <Chip size="small" color={o.status === "ACTIVE" ? "success" : "default"} label={o.status} />
                        <Button size="small" disabled={busy}
                          onClick={() => void toggleStatus("programme-offerings", o.id, o.version, o.status)}>
                          {o.status === "ACTIVE" ? "Deactivate" : "Activate"}
                        </Button>
                      </Stack>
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

const MASTER_RESOURCE_MAP: Record<string, { resourceKey: string; endpointBase: string; label: string }> = {
  offerings: { resourceKey: "academic-programme-offerings", endpointBase: "/v1/academic/programme-offerings", label: "programme offerings" },
  departments: { resourceKey: "departments", endpointBase: "/v1/departments", label: "departments" },
  types: { resourceKey: "academic-programme-types", endpointBase: "/v1/academic/programme-types", label: "programme types" },
  degrees: { resourceKey: "academic-degrees", endpointBase: "/v1/academic/degrees", label: "degrees" },
  programmes: { resourceKey: "academic-programmes", endpointBase: "/v1/academic/programmes", label: "programmes" },
  specialisations: { resourceKey: "academic-specialisations", endpointBase: "/v1/academic/specialisations", label: "specialisations" },
};

function AcademicMastersUnifiedToolbar({ tab }: { tab: string }) {
  const cfg = MASTER_RESOURCE_MAP[tab] ?? MASTER_RESOURCE_MAP.offerings;
  const uq = useUnifiedQuery<Record<string, any>>({
    pageKey: `academic-masters-${cfg.resourceKey}`,
    moduleKey: "academic",
    resourceKey: cfg.resourceKey,
    endpointBase: cfg.endpointBase,
    exportJobBase: tab !== "departments" ? "/v1/exports/jobs" : undefined,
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
        placeholder={`Search ${cfg.label}, code, status...`}
      />
    </Box>
  );
}