import { useEffect, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Container,
  Divider,
  LinearProgress,
  MenuItem,
  Paper,
  Stack,
  Step,
  StepLabel,
  Stepper,
  TextField,
  Tooltip,
  Typography,
} from "@mui/material";
import SmartCodeAutocomplete from "../../shared/SmartCodeAutocomplete";
import { api, type ApiError } from "../../shared/api";
import { useTenantStore } from "../../shared/tenantStore";
import PageGuideCard from "./PageGuideCard";

type DepartmentOption = {
  id: string;
  code: string;
  name: string;
};

type DepartmentDetail = {
  id: string;
  universityId: string;
  code: string;
  name: string;
  shortName?: string | null;
  departmentType?: string | null;
  parentDepartmentId?: string | null;
  description?: string | null;
  status?: string;
  version: number;
};

const STEPS = ["Identity & Classification", "Review & Save"];

export default function DepartmentFormPage() {
  const { id } = useParams<{ id: string }>();
  const isEdit = Boolean(id);
  const navigate = useNavigate();
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);

  const [activeStep, setActiveStep] = useState(0);
  const [parentOptions, setParentOptions] = useState<DepartmentOption[]>([]);
  const [universityId, setUniversityId] = useState(activeUniversityId ?? "");
  const [code, setCode] = useState("");
  const [name, setName] = useState("");
  const [shortName, setShortName] = useState("");
  const [description, setDescription] = useState("");
  const [departmentType, setDepartmentType] = useState("ACADEMIC");
  const [parentDepartmentId, setParentDepartmentId] = useState("");
  const [status, setStatus] = useState("ACTIVE");
  const [initialStatus, setInitialStatus] = useState("ACTIVE");
  const [version, setVersion] = useState<number>(0);

  const [loading, setLoading] = useState(isEdit);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [copiedCode, setCopiedCode] = useState(false);

  useEffect(() => {
    const params = { universityId: activeUniversityId || undefined, page: 0, size: 100 };
    api
      .get<{ content?: DepartmentOption[] } | DepartmentOption[]>("/v1/role-management/departments", { params })
      .catch(() =>
        api.get<{ content?: DepartmentOption[] } | DepartmentOption[]>("/v1/academic/departments", { params })
      )
      .then(({ data }) => {
        const raw = Array.isArray(data) ? data : data?.content ?? [];
        const list = raw.filter((d) => !id || d.id !== id);
        setParentOptions(list);
      })
      .catch(() => setParentOptions([]));

    if (isEdit && id) {
      setLoading(true);
      api
        .get<DepartmentDetail>(`/v1/role-management/departments/${id}`)
        .then(({ data }) => {
          setUniversityId(data.universityId);
          setCode(data.code);
          setName(data.name);
          setShortName(data.shortName ?? "");
          setDescription(data.description ?? "");
          setDepartmentType(data.departmentType ?? "ACADEMIC");
          setParentDepartmentId(data.parentDepartmentId ?? "");
          setStatus(data.status ?? "ACTIVE");
          setInitialStatus(data.status ?? "ACTIVE");
          setVersion(data.version);
        })
        .catch((err: ApiError) => setError(err.message || "Failed to load department"))
        .finally(() => setLoading(false));
    }
  }, [id, isEdit, activeUniversityId]);

  function validateStep(step: number): boolean {
    const next: Record<string, string> = {};
    if (step === 0) {
      const trimmedCode = code.trim().toUpperCase();
      const trimmedName = name.trim();
      const trimmedShort = shortName.trim();
      const existingMatch = parentOptions.find((d) => d.code.trim().toUpperCase() === trimmedCode);
      if (!trimmedCode) next.code = "Department Code is required";
      else if (trimmedCode.length > 20) next.code = "Department Code must be at most 20 characters";
      else if (existingMatch) next.code = `Code "${trimmedCode}" already exists (${existingMatch.name}). Choose a new code or edit it.`;
      if (!trimmedName) next.name = "Department Name is required";
      else if (trimmedName.length > 150) next.name = "Department Name must be at most 150 characters";
      if (trimmedShort.length > 50) next.shortName = "Short Name must be at most 50 characters";
      if (!departmentType) next.departmentType = "Department Type is required";
      if (!status) next.status = "Status is required";
    }
    setFieldErrors(next);
    return Object.keys(next).length === 0;
  }

  function handleNext() {
    setError(null);
    if (!validateStep(activeStep)) return;
    setActiveStep((prev) => Math.min(prev + 1, STEPS.length - 1));
  }

  function handleBack() {
    setError(null);
    setActiveStep((prev) => Math.max(prev - 1, 0));
  }

  async function handleSave() {
    setError(null);
    setSuccess(null);
    if (!validateStep(0)) return;

    setSubmitting(true);
    try {
      const payload = {
        code: code.trim().toUpperCase(),
        name: name.trim(),
        shortName: shortName.trim() || null,
        description: description.trim() || null,
        departmentType,
        parentDepartmentId: parentDepartmentId || null,
      };
      if (isEdit && id) {
        const { data: updated } = await api.put<DepartmentDetail>(
          `/v1/role-management/departments/${id}`,
          { ...payload, version }
        );
        if (status !== initialStatus) {
          await api.post(`/v1/role-management/departments/${id}/status`, {
            version: updated.version,
            status,
          });
        }
        setSuccess("Department updated successfully.");
      } else {
        const { data: created } = await api.post<DepartmentDetail>(
          "/v1/role-management/departments",
          { ...payload, universityId }
        );
        if (status !== "ACTIVE") {
          await api.post(`/v1/role-management/departments/${created.id}/status`, {
            version: created.version,
            status,
          });
        }
        setSuccess("Department created successfully.");
      }
      setTimeout(() => navigate("/admin/departments"), 600);
    } catch (err) {
      const apiErr = err as ApiError;
      if (apiErr.fieldErrors) setFieldErrors(apiErr.fieldErrors);
      setError(apiErr.message || "Failed to save department");
    } finally {
      setSubmitting(false);
    }
  }

  if (loading) {
    return (
      <Box sx={{ display: "flex", justifyContent: "center", py: 6 }}>
        <CircularProgress />
      </Box>
    );
  }

  const selectedParent = parentOptions.find((d) => d.id === parentDepartmentId);
  const normalizedCode = code.trim().toUpperCase();
  const duplicateDept = parentOptions.find((d) => d.code.trim().toUpperCase() === normalizedCode);
  const displayMonogram = (shortName.trim() || normalizedCode || "DP").slice(0, 4).toUpperCase();
  const checklist = [
    { label: "Department code valid", detail: duplicateDept ? `Duplicate of ${duplicateDept.code}` : `${normalizedCode.length}/20 chars · unique`, ok: normalizedCode.length > 0 && normalizedCode.length <= 20 && !duplicateDept, required: true },
    { label: "Department name valid", detail: `${name.trim().length}/150 chars`, ok: name.trim().length > 0 && name.trim().length <= 150, required: true },
    { label: "Type & status assigned", detail: `${departmentType} · ${status}`, ok: Boolean(departmentType && status), required: true },
    { label: "Hierarchy check passed", detail: selectedParent ? `Child of ${selectedParent.code}` : "Top-level unit", ok: !id || parentDepartmentId !== id, required: true },
    { label: "Short name added", detail: shortName.trim() ? shortName.trim() : "Optional", ok: Boolean(shortName.trim()), required: false },
    { label: "Description added", detail: description.trim() ? `${description.trim().length} chars` : "Optional", ok: Boolean(description.trim()), required: false },
  ];
  const completedFields = checklist.filter((c) => c.ok).length;
  const completenessPct = Math.round((completedFields / checklist.length) * 100);
  const allRequiredReady = checklist.filter((c) => c.required).every((c) => c.ok);
  const statusTone = status === "ACTIVE" ? "success" : status === "SUSPENDED" ? "error" : "default";

  const copyDepartmentCode = async () => {
    try {
      await navigator.clipboard.writeText(normalizedCode);
      setCopiedCode(true);
      window.setTimeout(() => setCopiedCode(false), 1800);
    } catch {
      setCopiedCode(false);
    }
  };

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Button onClick={() => navigate("/admin/departments")} sx={{ mb: 2 }}>
        ← Back to Departments
      </Button>
      <Box
        sx={{
          py: { xs: 2.5, sm: 3.5 },
          px: { xs: 2.5, sm: 4 },
          mb: 2.5,
          borderRadius: 4,
          border: "none",
          background: "linear-gradient(135deg, #18181B 0%, #450A0A 55%, #991B1B 100%)", color: "#FFFFFF", boxShadow: "0 10px 28px rgba(24,24,27,.16)",
        }}
      >
        <Typography variant="overline" sx={{ color: "#FDE68A", fontWeight: 700, letterSpacing: ".08em" }}>
          University Configuration · Organisation Workspace
        </Typography>
        <Typography variant="h4" component="h1" sx={{ fontWeight: 800, color: "#FFFFFF" }}>
          {isEdit ? "Edit Department" : "Create Department"}
        </Typography>
        <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
          Configure department master data, type, status, and optional parent hierarchy.
        </Typography>
      </Box>

      <Box sx={{ mb: 2.5 }}>
        <PageGuideCard
          title="How Department Management Works"
          purpose="Step 1: Enter Basic Identity, Classification & Hierarchy → Step 2: Review & Save."
          rules="Department codes must be unique within the active university. A department cannot be its own parent. Active departments immediately appear in academic and user assignment dropdowns."
          approvers="University Admin / Exam Controller."
        />
      </Box>

      <Paper sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3 }}>
        <Stepper activeStep={activeStep} alternativeLabel sx={{ mb: 4 }}>
          {STEPS.map((label, idx) => (
            <Step key={label} completed={idx < activeStep}>
              <StepLabel
                onClick={() => {
                  if (idx <= activeStep) setActiveStep(idx);
                }}
                sx={{ cursor: idx <= activeStep ? "pointer" : "default" }}
              >
                {label}
              </StepLabel>
            </Step>
          ))}
        </Stepper>

        {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
        {success && <Alert severity="success" sx={{ mb: 2 }}>{success}</Alert>}

        <Stack spacing={2.5}>
          {activeStep === 0 && (
            <Stack spacing={2.5}>
              <Stack spacing={2}>
                <Box>
                  <Typography variant="h6" sx={{ fontWeight: 700 }}>
                    Step 1: Basic Identity &amp; Classification
                  </Typography>
                  <Typography variant="body2" color="text.secondary">
                    Define the department&apos;s unique identity, type, status, and optional parent hierarchy.
                  </Typography>
                </Box>
                {isEdit && id && (
                  <TextField
                    label="Department ID"
                    value={id}
                    slotProps={{ input: { readOnly: true } }}
                    helperText="System-generated unique ID"
                  />
                )}
                <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                  <SmartCodeAutocomplete
                    label="Department Code"
                    placeholder="Search existing or type new code (e.g. CSE, MBA)"
                    value={code}
                    maxLength={20}
                    required
                    options={parentOptions}
                    errorText={fieldErrors.code}
                    onChange={(nextCode) => {
                      setCode(nextCode);
                      if (fieldErrors.code) setFieldErrors((prev) => ({ ...prev, code: "" }));
                    }}
                    existingActionLabel="Edit existing →"
                    onSelectExisting={(opt) => {
                      if (opt.id) navigate(`/admin/departments/${opt.id}/edit`);
                    }}
                  />
                  <TextField
                    fullWidth
                    label="Short Name"
                    placeholder="E.g. CSE"
                    value={shortName}
                    onChange={(e) => setShortName(e.target.value)}
                    slotProps={{ htmlInput: { maxLength: 50 } }}
                    error={Boolean(fieldErrors.shortName)}
                    helperText={fieldErrors.shortName || "Optional, max 50 characters"}
                  />
                </Stack>
                <TextField
                  label="Department Name"
                  placeholder="E.g. Computer Science & Engineering"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  slotProps={{ htmlInput: { maxLength: 150 } }}
                  error={Boolean(fieldErrors.name)}
                  helperText={fieldErrors.name || "Max 150 characters"}
                  required
                />
                <TextField
                  label="Description"
                  placeholder="Department overview"
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                  multiline
                  minRows={3}
                />
              </Stack>

              <Divider />

              <Stack spacing={2}>
                <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                  Classification &amp; Hierarchy
                </Typography>
                <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                  <TextField
                    select
                    fullWidth
                    label="Department Type"
                    value={departmentType}
                    onChange={(e) => setDepartmentType(e.target.value)}
                    error={Boolean(fieldErrors.departmentType)}
                    helperText={fieldErrors.departmentType}
                    required
                  >
                    <MenuItem value="ACADEMIC">Academic</MenuItem>
                    <MenuItem value="ADMINISTRATIVE">Administrative</MenuItem>
                    <MenuItem value="RESEARCH">Research</MenuItem>
                  </TextField>

                  <TextField
                    select
                    fullWidth
                    label="Status"
                    value={status}
                    onChange={(e) => setStatus(e.target.value)}
                    error={Boolean(fieldErrors.status)}
                    helperText={fieldErrors.status}
                    required
                  >
                    <MenuItem value="ACTIVE">Active</MenuItem>
                    <MenuItem value="INACTIVE">Inactive</MenuItem>
                    <MenuItem value="SUSPENDED">Suspended</MenuItem>
                  </TextField>
                </Stack>

                <TextField
                  select
                  label="Parent Department"
                  value={parentDepartmentId}
                  onChange={(e) => setParentDepartmentId(e.target.value)}
                  slotProps={{
                    inputLabel: { shrink: true },
                    select: {
                      displayEmpty: true,
                      renderValue: (selected) => {
                        if (!selected) return "None (Top-Level Department)";
                        const match = parentOptions.find((d) => d.id === selected);
                        return match ? `${match.code} — ${match.name}` : String(selected);
                      },
                    },
                  }}
                  helperText={
                    parentOptions.length === 0
                      ? "Optional — create a top-level department first to enable hierarchy"
                      : "Optional — for hierarchical departments"
                  }
                >
                  <MenuItem value="">None (Top-Level Department)</MenuItem>
                  {parentOptions.map((d) => (
                    <MenuItem key={d.id} value={d.id}>
                      {d.code} — {d.name}
                    </MenuItem>
                  ))}
                </TextField>
              </Stack>
            </Stack>
          )}

          {activeStep === 1 && (
            <Stack spacing={2.5} className="emums-fade-in">
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
                <Box>
                  <Typography variant="h6" sx={{ fontWeight: 800 }}>
                    Step 2: Review &amp; Save
                  </Typography>
                  <Typography variant="body2" color="text.secondary">
                    Verify the department preview below, tweak status or jump back to edit any section before saving.
                  </Typography>
                </Box>
                <Chip
                  label={allRequiredReady ? (isEdit ? "READY TO UPDATE" : "READY TO CREATE") : "CHECK REQUIRED FIELDS"}
                  color={allRequiredReady ? "success" : "warning"}
                  sx={{ fontWeight: 800, letterSpacing: "0.05em", fontSize: "0.68rem", alignSelf: { xs: "flex-start", sm: "center" } }}
                />
              </Stack>

              {/* Live Department Identity Preview Banner */}
              <Box
                sx={{
                  position: "relative",
                  overflow: "hidden",
                  p: { xs: 2.25, sm: 3 },
                  borderRadius: 3,
                  background: "linear-gradient(135deg, #09090B 0%, #2B0D14 55%, #7F1D1D 100%)",
                  color: "#FFFFFF",
                  boxShadow: "0 14px 32px rgba(24, 24, 27, 0.16)",
                }}
              >
                <Stack direction={{ xs: "column", sm: "row" }} spacing={2} sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
                  <Stack direction="row" spacing={2} sx={{ alignItems: "center", minWidth: 0 }}>
                    <Box
                      sx={{
                        width: 58,
                        height: 58,
                        borderRadius: 3,
                        display: "grid",
                        placeItems: "center",
                        fontWeight: 900,
                        fontSize: "1.05rem",
                        letterSpacing: "0.04em",
                        bgcolor: "rgba(255,255,255,0.14)",
                        border: "1px solid rgba(255,255,255,0.28)",
                        backdropFilter: "blur(8px)",
                        color: "#FDE68A",
                        flexShrink: 0,
                      }}
                    >
                      {displayMonogram}
                    </Box>
                    <Box sx={{ minWidth: 0 }}>
                      <Stack direction="row" spacing={0.85} sx={{ alignItems: "center", flexWrap: "wrap", mb: 0.5 }}>
                        <Tooltip title={copiedCode ? "Copied!" : "Click to copy code"}>
                          <Chip
                            size="small"
                            label={copiedCode ? `${normalizedCode} · Copied` : normalizedCode || "CODE"}
                            clickable
                            onClick={() => void copyDepartmentCode()}
                            sx={{
                              bgcolor: "rgba(255,255,255,0.16)",
                              color: "#FFFFFF",
                              fontWeight: 800,
                              letterSpacing: "0.06em",
                              border: "1px solid rgba(255,255,255,0.28)",
                              "&:hover": { bgcolor: "rgba(255,255,255,0.26)" },
                            }}
                          />
                        </Tooltip>
                        <Chip
                          size="small"
                          label={departmentType}
                          sx={{ bgcolor: "rgba(244,162,46,0.22)", color: "#FDE68A", fontWeight: 700 }}
                        />
                        <Chip
                          size="small"
                          color={statusTone}
                          label={status}
                          sx={{ fontWeight: 700 }}
                        />
                      </Stack>
                      <Typography variant="h5" sx={{ fontWeight: 800, color: "#FFFFFF", lineHeight: 1.2, overflowWrap: "anywhere" }}>
                        {name.trim() || "Untitled Department"}
                      </Typography>
                      <Typography variant="caption" sx={{ color: "rgba(255,255,255,0.78)", display: "block", mt: 0.35 }}>
                        {selectedParent
                          ? `Reports under ${selectedParent.code} — ${selectedParent.name}`
                          : "Top-level university department"}
                      </Typography>
                    </Box>
                  </Stack>

                  {/* Live Profile Completeness Meter */}
                  <Box
                    sx={{
                      minWidth: { sm: 168 },
                      p: 1.5,
                      borderRadius: 2.5,
                      bgcolor: "rgba(0,0,0,0.32)",
                      border: "1px solid rgba(255,255,255,0.14)",
                    }}
                  >
                    <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "baseline", mb: 0.75 }}>
                      <Typography variant="caption" sx={{ color: "rgba(255,255,255,0.75)", fontWeight: 600 }}>
                        Completeness
                      </Typography>
                      <Typography variant="subtitle2" sx={{ color: "#FDE68A", fontWeight: 800 }}>
                        {completenessPct}%
                      </Typography>
                    </Stack>
                    <LinearProgress
                      variant="determinate"
                      value={completenessPct}
                      sx={{
                        height: 7,
                        borderRadius: 999,
                        bgcolor: "rgba(255,255,255,0.16)",
                        "& .MuiLinearProgress-bar": {
                          borderRadius: 999,
                          background: "linear-gradient(90deg, #EF2E24 0%, #F4A22E 100%)",
                        },
                      }}
                    />
                    <Typography variant="caption" sx={{ color: "rgba(255,255,255,0.68)", display: "block", mt: 0.6 }}>
                      {completedFields} of {checklist.length} details filled
                    </Typography>
                  </Box>
                </Stack>
              </Box>

              {/* Two Interactive Editable Section Cards */}
              <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: { xs: "1fr", md: "1fr 1fr" } }}>
                {/* Card A: Basic Identity */}
                <Paper
                  variant="outlined"
                  sx={{
                    p: 2.5,
                    borderRadius: 3,
                    transition: "border-color 180ms ease, box-shadow 180ms ease, transform 180ms ease",
                    "&:hover": {
                      borderColor: "#FCA5A5",
                      boxShadow: "0 10px 26px rgba(24,24,27,0.06)",
                      transform: "translateY(-1px)",
                    },
                  }}
                >
                  <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", mb: 1.75 }}>
                    <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                      <Chip size="small" label="IDENTITY" sx={{ bgcolor: "#FEF2F2", color: "#991B1B", fontWeight: 800, fontSize: "0.64rem" }} />
                      <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>Basic Identity</Typography>
                    </Stack>
                    <Button size="small" variant="text" onClick={() => setActiveStep(0)} sx={{ color: "#C8102E", fontWeight: 700 }}>
                      Edit Details
                    </Button>
                  </Stack>

                  <Box sx={{ display: "grid", gap: 1.5, gridTemplateColumns: "1fr 1fr" }}>
                    <Box sx={{ p: 1.25, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                      <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>Department Code</Typography>
                      <Typography variant="body2" sx={{ fontWeight: 800, mt: 0.25, fontFamily: "ui-monospace, monospace" }}>{normalizedCode}</Typography>
                    </Box>
                    <Box sx={{ p: 1.25, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                      <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>Short Name</Typography>
                      <Typography variant="body2" sx={{ fontWeight: 700, mt: 0.25, color: shortName.trim() ? "text.primary" : "text.disabled" }}>
                        {shortName.trim() || "Not provided"}
                      </Typography>
                    </Box>
                    <Box sx={{ p: 1.25, bgcolor: "#FAF8F7", borderRadius: 2, gridColumn: "1 / -1" }}>
                      <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>Department Name</Typography>
                      <Typography variant="body2" sx={{ fontWeight: 700, mt: 0.25 }}>{name.trim()}</Typography>
                    </Box>
                    <Box sx={{ p: 1.25, bgcolor: "#FAF8F7", borderRadius: 2, gridColumn: "1 / -1" }}>
                      <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>Description</Typography>
                      <Typography variant="body2" sx={{ mt: 0.25, color: description.trim() ? "text.primary" : "text.disabled", whiteSpace: "pre-line" }}>
                        {description.trim() || "Optional — click Edit Details to add an overview."}
                      </Typography>
                    </Box>
                  </Box>
                </Paper>

                {/* Card B: Classification & Hierarchy */}
                <Paper
                  variant="outlined"
                  sx={{
                    p: 2.5,
                    borderRadius: 3,
                    transition: "border-color 180ms ease, box-shadow 180ms ease, transform 180ms ease",
                    "&:hover": {
                      borderColor: "#FCA5A5",
                      boxShadow: "0 10px 26px rgba(24,24,27,0.06)",
                      transform: "translateY(-1px)",
                    },
                  }}
                >
                  <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", mb: 1.75 }}>
                    <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                      <Chip size="small" label="HIERARCHY" sx={{ bgcolor: "#FEF2F2", color: "#991B1B", fontWeight: 800, fontSize: "0.64rem" }} />
                      <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>Classification &amp; Hierarchy</Typography>
                    </Stack>
                    <Button size="small" variant="text" onClick={() => setActiveStep(0)} sx={{ color: "#C8102E", fontWeight: 700 }}>
                      Edit Details
                    </Button>
                  </Stack>

                  <Stack spacing={1.5}>
                    <Box sx={{ p: 1.25, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                      <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600, display: "block", mb: 0.75 }}>
                        Department Status (Quick Switch)
                      </Typography>
                      <Stack direction="row" spacing={0.75} sx={{ flexWrap: "wrap" }}>
                        {(["ACTIVE", "INACTIVE", "SUSPENDED"] as const).map((opt) => {
                          const selected = status === opt;
                          const color = opt === "ACTIVE" ? "success" : opt === "SUSPENDED" ? "error" : "default";
                          return (
                            <Chip
                              key={opt}
                              label={opt}
                              size="small"
                              clickable
                              variant={selected ? "filled" : "outlined"}
                              color={selected ? color : "default"}
                              onClick={() => setStatus(opt)}
                              aria-pressed={selected}
                              sx={{ fontWeight: 700 }}
                            />
                          );
                        })}
                      </Stack>
                    </Box>

                    <Box sx={{ p: 1.25, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                      <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600, display: "block", mb: 0.75 }}>
                        Department Type (Quick Switch)
                      </Typography>
                      <Stack direction="row" spacing={0.75} sx={{ flexWrap: "wrap" }}>
                        {(["ACADEMIC", "ADMINISTRATIVE", "RESEARCH"] as const).map((t) => {
                          const selected = departmentType === t;
                          return (
                            <Chip
                              key={t}
                              label={t}
                              size="small"
                              clickable
                              variant={selected ? "filled" : "outlined"}
                              color={selected ? "primary" : "default"}
                              onClick={() => setDepartmentType(t)}
                              aria-pressed={selected}
                              sx={{ fontWeight: 700 }}
                            />
                          );
                        })}
                      </Stack>
                    </Box>

                    {/* Visual Hierarchy Tree Preview */}
                    <Box sx={{ p: 1.5, border: "1px dashed #D4D4D8", borderRadius: 2, bgcolor: "#FFFFFF" }}>
                      <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600, display: "block", mb: 0.75 }}>
                        Organisation Tree Position
                      </Typography>
                      <Stack direction="row" spacing={0.75} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                        <Chip size="small" label="IIMT University" variant="outlined" />
                        <Typography variant="caption" color="text.secondary">→</Typography>
                        {selectedParent && (
                          <>
                            <Chip size="small" label={`${selectedParent.code} — ${selectedParent.name}`} variant="outlined" />
                            <Typography variant="caption" color="text.secondary">→</Typography>
                          </>
                        )}
                        <Chip size="small" label={`${normalizedCode} · ${name.trim() || "New"}`} color="primary" sx={{ fontWeight: 700 }} />
                      </Stack>
                    </Box>
                  </Stack>
                </Paper>
              </Box>

              {/* Pre-Save Verification Checklist */}
              <Paper variant="outlined" sx={{ p: 2, borderRadius: 3, bgcolor: "#FCFCFD" }}>
                <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1.25 }}>
                  Pre-Save Verification Checklist
                </Typography>
                <Divider sx={{ mb: 1.5 }} />
                <Box sx={{ display: "grid", gap: 1, gridTemplateColumns: { xs: "1fr", sm: "repeat(2, 1fr)", md: "repeat(3, 1fr)" } }}>
                  {checklist.map((item) => (
                    <Stack
                      key={item.label}
                      direction="row"
                      spacing={1}
                      sx={{
                        alignItems: "center",
                        p: 1,
                        borderRadius: 2,
                        bgcolor: item.ok ? "#F0FDF4" : item.required ? "#FEF2F2" : "#FFFBEB",
                        border: 1,
                        borderColor: item.ok ? "#BBF7D0" : item.required ? "#FECACA" : "#FDE68A",
                      }}
                    >
                      <Box
                        aria-hidden="true"
                        sx={{
                          width: 20,
                          height: 20,
                          borderRadius: "50%",
                          display: "grid",
                          placeItems: "center",
                          flexShrink: 0,
                          fontSize: "0.7rem",
                          fontWeight: 900,
                          color: "#FFFFFF",
                          bgcolor: item.ok ? "#15803D" : item.required ? "#DC2626" : "#D97706",
                        }}
                      >
                        {item.ok ? "✓" : item.required ? "!" : "i"}
                      </Box>
                      <Box sx={{ minWidth: 0 }}>
                        <Typography variant="caption" sx={{ fontWeight: 700, display: "block", color: "#18181B", lineHeight: 1.2 }}>
                          {item.label}
                        </Typography>
                        <Typography variant="caption" color="text.secondary" sx={{ fontSize: "0.68rem" }}>
                          {item.detail}
                        </Typography>
                      </Box>
                    </Stack>
                  ))}
                </Box>
              </Paper>
            </Stack>
          )}

          <Box sx={{ display: "flex", justifyContent: "space-between", alignItems: "center", pt: 1 }}>
            <Stack direction="row" spacing={1}>
              <Button onClick={() => navigate("/admin/departments")} disabled={submitting}>
                Cancel
              </Button>
              {activeStep > 0 && (
                <Button variant="outlined" onClick={handleBack} disabled={submitting}>
                  ← Previous
                </Button>
              )}
            </Stack>
            {activeStep < STEPS.length - 1 ? (
              <Button variant="contained" onClick={handleNext} disabled={submitting}>
                Next →
              </Button>
            ) : (
              <Button
                variant="contained"
                className="iimtu-shimmer-btn"
                onClick={() => void handleSave()}
                disabled={submitting || !allRequiredReady}
                startIcon={submitting ? <CircularProgress size={16} color="inherit" /> : undefined}
                sx={{ px: 3, minHeight: 42, fontWeight: 700 }}
              >
                {submitting ? "Saving..." : isEdit ? "Update Department" : "Create Department"}
              </Button>
            )}
          </Box>
        </Stack>
      </Paper>
    </Container>
  );
}