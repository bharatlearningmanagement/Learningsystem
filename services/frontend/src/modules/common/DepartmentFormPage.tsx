import { useEffect, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import {
  Alert,
  Box,
  Button,
  CircularProgress,
  Container,
  MenuItem,
  Paper,
  Stack,
  Step,
  StepLabel,
  Stepper,
  TextField,
  Typography,
} from "@mui/material";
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

const STEPS = ["Basic Identity", "Classification & Hierarchy", "Review & Save"];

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
      const trimmedCode = code.trim();
      const trimmedName = name.trim();
      const trimmedShort = shortName.trim();
      if (!trimmedCode) next.code = "Department Code is required";
      else if (trimmedCode.length > 20) next.code = "Department Code must be at most 20 characters";
      if (!trimmedName) next.name = "Department Name is required";
      else if (trimmedName.length > 150) next.name = "Department Name must be at most 150 characters";
      if (trimmedShort.length > 50) next.shortName = "Short Name must be at most 50 characters";
    }
    if (step === 1) {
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
    if (!validateStep(0) || !validateStep(1)) return;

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
          purpose="Step 1: Enter Basic Identity → Step 2: Set Type, Status, and Parent Department → Step 3: Review & Save."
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
            <Stack spacing={2}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                Step 1: Basic Identity
              </Typography>
              {isEdit && id && (
                <TextField
                  label="Department ID"
                  value={id}
                  slotProps={{ input: { readOnly: true } }}
                  helperText="System-generated unique ID"
                />
              )}
              <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                <TextField
                  fullWidth
                  label="Department Code"
                  placeholder="E.g. CSE, MBA, ME"
                  value={code}
                  onChange={(e) => setCode(e.target.value)}
                  slotProps={{ htmlInput: { maxLength: 20 } }}
                  error={Boolean(fieldErrors.code)}
                  helperText={fieldErrors.code || "Max 20 characters"}
                  required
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
          )}

          {activeStep === 1 && (
            <Stack spacing={2}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                Step 2: Classification &amp; Hierarchy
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
          )}

          {activeStep === 2 && (
            <Stack spacing={2}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                Step 3: Review &amp; Save
              </Typography>
              <Paper variant="outlined" sx={{ p: 2, bgcolor: "action.hover" }}>
                <Stack spacing={0.75}>
                  <Typography variant="body2"><strong>Code:</strong> {code.trim().toUpperCase()}</Typography>
                  <Typography variant="body2"><strong>Name:</strong> {name}</Typography>
                  <Typography variant="body2"><strong>Short Name:</strong> {shortName || "—"}</Typography>
                  <Typography variant="body2"><strong>Type:</strong> {departmentType}</Typography>
                  <Typography variant="body2"><strong>Status:</strong> {status}</Typography>
                  <Typography variant="body2">
                    <strong>Parent Department:</strong>{" "}
                    {selectedParent ? `${selectedParent.code} — ${selectedParent.name}` : "None (Top-Level)"}
                  </Typography>
                  <Typography variant="body2"><strong>Description:</strong> {description || "—"}</Typography>
                </Stack>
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
              <Button variant="contained" onClick={() => void handleSave()} disabled={submitting}>
                {submitting ? "Saving..." : isEdit ? "Update Department" : "Create Department"}
              </Button>
            )}
          </Box>
        </Stack>
      </Paper>
    </Container>
  );
}