import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Alert,
  Box,
  Button,
  Checkbox,
  Chip,
  Container,
  FormControlLabel,
  FormGroup,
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

type PermissionItem = {
  id: string;
  code: string;
  name: string;
  category: string;
  scopeLevel: string;
};

const STEPS = ["Role Details", "Assign Permissions", "Review & Create"];

export default function RoleCreatePage() {
  const navigate = useNavigate();
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);

  const [activeStep, setActiveStep] = useState(0);
  const [permissions, setPermissions] = useState<PermissionItem[]>([]);
  const [code, setCode] = useState("");
  const [name, setName] = useState("");
  const [description, setDescription] = useState("");
  const [scopeLevel, setScopeLevel] = useState("DEPARTMENT");
  const [selectedPerms, setSelectedPerms] = useState<string[]>([]);

  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  useEffect(() => {
    api
      .get<PermissionItem[]>("/v1/role-management/tenant/permissions")
      .then((res) => setPermissions(res.data ?? []))
      .catch((err: ApiError) => setError(err.message || "Failed to load permissions"));
  }, []);

  function togglePermission(permCode: string) {
    setSelectedPerms((prev) =>
      prev.includes(permCode) ? prev.filter((p) => p !== permCode) : [...prev, permCode]
    );
  }

  function validateStep(step: number): boolean {
    const next: Record<string, string> = {};
    if (step === 0) {
      if (!code.trim()) next.code = "Role code is required";
      if (!name.trim()) next.name = "Role name is required";
    }
    if (step === 1) {
      if (selectedPerms.length === 0) next.permissions = "Select at least one permission";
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

  async function handleCreate() {
    setError(null);
    setSuccess(null);
    if (!validateStep(0) || !validateStep(1)) return;

    setSubmitting(true);
    try {
      await api.post("/v1/role-management/tenant/roles", {
        code: code.trim().toUpperCase(),
        name: name.trim(),
        description: description.trim() || null,
        scopeLevel,
        universityId: activeUniversityId || null,
        permissionCodes: selectedPerms,
      });
      setSuccess("Custom role created successfully.");
      setTimeout(() => navigate("/admin/rbac"), 600);
    } catch (err) {
      const apiErr = err as ApiError;
      if (apiErr.fieldErrors) setFieldErrors(apiErr.fieldErrors);
      setError(apiErr.message || "Failed to create role");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Button onClick={() => navigate("/admin/rbac")} sx={{ mb: 2 }}>
        ← Back to Roles &amp; Permissions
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
          Create Custom Role
        </Typography>
        <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
          Define a reusable university-scoped role and map granular permissions.
        </Typography>
      </Box>

      <Box sx={{ mb: 2.5 }}>
        <PageGuideCard
          title="How Custom Role Creation Works"
          purpose="Step 1: Enter Role Code, Name, and Scope → Step 2: Select Permissions → Step 3: Review & Create."
          rules="University administrators cannot create PLATFORM or MULTI_UNIVERSITY roles, and can only grant permissions they hold."
          approvers="University Admin / Platform Super Admin."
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
                Step 1: Role Details
              </Typography>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                <TextField
                  fullWidth
                  label="Role Code"
                  value={code}
                  onChange={(e) => setCode(e.target.value)}
                  error={Boolean(fieldErrors.code)}
                  helperText={fieldErrors.code}
                  required
                />
                <TextField
                  fullWidth
                  label="Role Name"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  error={Boolean(fieldErrors.name)}
                  helperText={fieldErrors.name}
                  required
                />
              </Stack>
              <TextField
                select
                label="Scope Level"
                value={scopeLevel}
                onChange={(e) => setScopeLevel(e.target.value)}
              >
                <MenuItem value="UNIVERSITY">University</MenuItem>
                <MenuItem value="DEPARTMENT">Department</MenuItem>
                <MenuItem value="EXAMINATION">Examination</MenuItem>
              </TextField>
              <TextField
                label="Description"
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                multiline
                minRows={2}
              />
            </Stack>
          )}

          {activeStep === 1 && (
            <Stack spacing={2}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                Step 2: Assign Permissions
              </Typography>
              {fieldErrors.permissions && (
                <Alert severity="warning">{fieldErrors.permissions}</Alert>
              )}
              <FormGroup row>
                {permissions.map((perm) => (
                  <FormControlLabel
                    key={perm.code}
                    sx={{ width: { xs: "100%", sm: "50%" }, m: 0 }}
                    control={
                      <Checkbox
                        checked={selectedPerms.includes(perm.code)}
                        onChange={() => togglePermission(perm.code)}
                      />
                    }
                    label={`${perm.name} (${perm.code})`}
                  />
                ))}
              </FormGroup>
            </Stack>
          )}

          {activeStep === 2 && (
            <Stack spacing={2}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                Step 3: Review &amp; Create
              </Typography>
              <Paper variant="outlined" sx={{ p: 2, bgcolor: "action.hover" }}>
                <Stack spacing={1}>
                  <Typography variant="body2"><strong>Code:</strong> {code.trim().toUpperCase()}</Typography>
                  <Typography variant="body2"><strong>Name:</strong> {name}</Typography>
                  <Typography variant="body2"><strong>Scope Level:</strong> {scopeLevel}</Typography>
                  <Typography variant="body2"><strong>Description:</strong> {description || "—"}</Typography>
                  <Stack direction="row" sx={{ flexWrap: "wrap", gap: 0.75, pt: 0.5 }}>
                    {selectedPerms.map((p) => (
                      <Chip key={p} label={p} size="small" variant="outlined" />
                    ))}
                  </Stack>
                </Stack>
              </Paper>
            </Stack>
          )}

          <Box sx={{ display: "flex", justifyContent: "space-between", alignItems: "center", pt: 1 }}>
            <Stack direction="row" spacing={1}>
              <Button onClick={() => navigate("/admin/rbac")} disabled={submitting}>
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
              <Button variant="contained" onClick={() => void handleCreate()} disabled={submitting}>
                {submitting ? "Creating..." : "Create Role"}
              </Button>
            )}
          </Box>
        </Stack>
      </Paper>
    </Container>
  );
}