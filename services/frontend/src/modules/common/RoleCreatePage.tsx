import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Alert,
  Box,
  Button,
  Checkbox,
  Chip,
  CircularProgress,
  Container,
  Divider,
  FormControlLabel,
  FormGroup,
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
import { api, type ApiError } from "../../shared/api";
import { useTenantStore } from "../../shared/tenantStore";
import PageGuideCard from "./PageGuideCard";
import SmartCodeAutocomplete from "../../shared/SmartCodeAutocomplete";

type ExistingRole = {
  id: string;
  code: string;
  name: string;
};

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
  const [existingRoles, setExistingRoles] = useState<ExistingRole[]>([]);
  const [code, setCode] = useState("");
  const [name, setName] = useState("");
  const [description, setDescription] = useState("");
  const [scopeLevel, setScopeLevel] = useState("DEPARTMENT");
  const [selectedPerms, setSelectedPerms] = useState<string[]>([]);

  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [copiedRoleCode, setCopiedRoleCode] = useState(false);

  useEffect(() => {
    api
      .get<PermissionItem[]>("/v1/role-management/tenant/permissions")
      .then((res) => setPermissions(res.data ?? []))
      .catch((err: ApiError) => setError(err.message || "Failed to load permissions"));
    api
      .get<ExistingRole[]>("/v1/role-management/tenant/roles", {
        params: activeUniversityId ? { universityId: activeUniversityId } : undefined,
      })
      .then((res) => setExistingRoles(Array.isArray(res.data) ? res.data : []))
      .catch(() => setExistingRoles([]));
  }, [activeUniversityId]);

  function togglePermission(permCode: string) {
    setSelectedPerms((prev) =>
      prev.includes(permCode) ? prev.filter((p) => p !== permCode) : [...prev, permCode]
    );
  }

  function validateStep(step: number): boolean {
    const next: Record<string, string> = {};
    if (step === 0) {
      const normalized = code.trim().toUpperCase();
      const dup = existingRoles.find((r) => r.code.trim().toUpperCase() === normalized);
      if (!normalized) next.code = "Role code is required";
      else if (dup) next.code = `Role code "${normalized}" already exists (${dup.name}).`;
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
                <SmartCodeAutocomplete
                  label="Role Code"
                  placeholder="Search existing or type new role code"
                  value={code}
                  maxLength={60}
                  required
                  options={existingRoles}
                  errorText={fieldErrors.code}
                  onChange={(nextCode) => {
                    setCode(nextCode);
                    if (fieldErrors.code) setFieldErrors((prev) => ({ ...prev, code: "" }));
                  }}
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

          {activeStep === 2 && (() => {
            const normCode = code.trim().toUpperCase();
            const dup = existingRoles.find((r) => r.code.trim().toUpperCase() === normCode);
            const monogram = (normCode || name.trim() || "RL").slice(0, 3).toUpperCase();
            const checks = [
              { label: "Role code unique", detail: dup ? `Duplicate of ${dup.code}` : normCode || "Missing", ok: Boolean(normCode) && !dup, required: true },
              { label: "Role name provided", detail: name.trim() || "Missing", ok: Boolean(name.trim()), required: true },
              { label: "Scope selected", detail: scopeLevel, ok: Boolean(scopeLevel), required: true },
              { label: "Permissions mapped", detail: `${selectedPerms.length} selected`, ok: selectedPerms.length > 0, required: true },
              { label: "Description added", detail: description.trim() ? `${description.trim().length} chars` : "Optional", ok: Boolean(description.trim()), required: false },
            ];
            const doneCount = checks.filter((c) => c.ok).length;
            const pct = Math.round((doneCount / checks.length) * 100);
            const ready = checks.filter((c) => c.required).every((c) => c.ok);
            const copyRole = async () => {
              try {
                await navigator.clipboard.writeText(normCode);
                setCopiedRoleCode(true);
                window.setTimeout(() => setCopiedRoleCode(false), 1800);
              } catch { setCopiedRoleCode(false); }
            };
            return (
              <Stack spacing={2.5} className="emums-fade-in">
                <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
                  <Box>
                    <Typography variant="h6" sx={{ fontWeight: 800 }}>Step 3: Review &amp; Create</Typography>
                    <Typography variant="body2" color="text.secondary">
                      Confirm the custom role definition, scope level, and assigned permissions before creating.
                    </Typography>
                  </Box>
                  <Chip label={ready ? "READY TO CREATE" : "CHECK REQUIRED FIELDS"} color={ready ? "success" : "warning"} sx={{ fontWeight: 800, fontSize: "0.68rem", alignSelf: { xs: "flex-start", sm: "center" } }} />
                </Stack>

                {/* Live Role Identity Banner */}
                <Box sx={{ p: { xs: 2.25, sm: 3 }, borderRadius: 3, background: "linear-gradient(135deg, #09090B 0%, #2B0D14 55%, #7F1D1D 100%)", color: "#FFFFFF", boxShadow: "0 14px 32px rgba(24,24,27,0.16)" }}>
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2} sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
                    <Stack direction="row" spacing={2} sx={{ alignItems: "center", minWidth: 0 }}>
                      <Box sx={{ width: 56, height: 56, borderRadius: 3, display: "grid", placeItems: "center", fontWeight: 900, bgcolor: "rgba(255,255,255,0.14)", border: "1px solid rgba(255,255,255,0.28)", color: "#FDE68A", flexShrink: 0 }}>
                        {monogram}
                      </Box>
                      <Box sx={{ minWidth: 0 }}>
                        <Stack direction="row" spacing={0.75} sx={{ alignItems: "center", flexWrap: "wrap", mb: 0.5 }}>
                          <Tooltip title={copiedRoleCode ? "Copied!" : "Click to copy Role Code"}>
                            <Chip size="small" clickable onClick={() => void copyRole()} label={copiedRoleCode ? `${normCode} · Copied` : normCode || "CODE"} sx={{ bgcolor: "rgba(255,255,255,0.16)", color: "#FFFFFF", fontWeight: 800, fontFamily: "ui-monospace, monospace", border: "1px solid rgba(255,255,255,0.28)" }} />
                          </Tooltip>
                          <Chip size="small" label={scopeLevel} sx={{ bgcolor: "rgba(244,162,46,0.22)", color: "#FDE68A", fontWeight: 700 }} />
                          <Chip size="small" color="info" label={`${selectedPerms.length} Permissions`} sx={{ fontWeight: 700 }} />
                        </Stack>
                        <Typography variant="h5" sx={{ fontWeight: 800, color: "#FFFFFF" }}>{name.trim() || "Untitled Role"}</Typography>
                      </Box>
                    </Stack>
                    <Box sx={{ minWidth: { sm: 168 }, p: 1.5, borderRadius: 2.5, bgcolor: "rgba(0,0,0,0.32)", border: "1px solid rgba(255,255,255,0.14)" }}>
                      <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "baseline", mb: 0.75 }}>
                        <Typography variant="caption" sx={{ color: "rgba(255,255,255,0.75)", fontWeight: 600 }}>Completeness</Typography>
                        <Typography variant="subtitle2" sx={{ color: "#FDE68A", fontWeight: 800 }}>{pct}%</Typography>
                      </Stack>
                      <LinearProgress variant="determinate" value={pct} sx={{ height: 7, borderRadius: 999, bgcolor: "rgba(255,255,255,0.16)", "& .MuiLinearProgress-bar": { borderRadius: 999, background: "linear-gradient(90deg, #EF2E24 0%, #F4A22E 100%)" } }} />
                    </Box>
                  </Stack>
                </Box>

                {/* Two Interactive Section Cards */}
                <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: { xs: "1fr", md: "1fr 1.2fr" } }}>
                  <Paper variant="outlined" sx={{ p: 2.5, borderRadius: 3 }}>
                    <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", mb: 1.5 }}>
                      <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                        <Chip size="small" label="STEP 1" sx={{ bgcolor: "#FEF2F2", color: "#991B1B", fontWeight: 800, fontSize: "0.64rem" }} />
                        <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>Role Details</Typography>
                      </Stack>
                      <Button size="small" onClick={() => setActiveStep(0)} sx={{ color: "#C8102E", fontWeight: 700 }}>Edit Step 1</Button>
                    </Stack>
                    <Stack spacing={1.25}>
                      <Box sx={{ p: 1.25, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                        <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600, display: "block", mb: 0.75 }}>Scope Level (Quick Switch)</Typography>
                        <Stack direction="row" spacing={0.75} sx={{ flexWrap: "wrap" }}>
                          {(["UNIVERSITY", "DEPARTMENT", "EXAMINATION"] as const).map((sc) => (
                            <Chip key={sc} size="small" label={sc} clickable variant={scopeLevel === sc ? "filled" : "outlined"} color={scopeLevel === sc ? "primary" : "default"} onClick={() => setScopeLevel(sc)} sx={{ fontWeight: 700 }} />
                          ))}
                        </Stack>
                      </Box>
                      <Box sx={{ p: 1.25, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                        <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>Description</Typography>
                        <Typography variant="body2" sx={{ mt: 0.25, color: description.trim() ? "text.primary" : "text.disabled" }}>
                          {description.trim() || "Optional — click Edit Step 1 to add."}
                        </Typography>
                      </Box>
                    </Stack>
                  </Paper>

                  <Paper variant="outlined" sx={{ p: 2.5, borderRadius: 3 }}>
                    <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", mb: 1.5 }}>
                      <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                        <Chip size="small" label="STEP 2" sx={{ bgcolor: "#FEF2F2", color: "#991B1B", fontWeight: 800, fontSize: "0.64rem" }} />
                        <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>Assigned Permissions ({selectedPerms.length})</Typography>
                      </Stack>
                      <Button size="small" onClick={() => setActiveStep(1)} sx={{ color: "#C8102E", fontWeight: 700 }}>Edit Step 2</Button>
                    </Stack>
                    <Stack direction="row" sx={{ flexWrap: "wrap", gap: 0.75 }}>
                      {selectedPerms.length === 0 ? (
                        <Typography variant="caption" color="text.disabled">No permissions selected.</Typography>
                      ) : selectedPerms.map((p) => (
                        <Chip key={p} label={p} size="small" variant="outlined" onDelete={() => togglePermission(p)} sx={{ fontWeight: 600, fontFamily: "ui-monospace, monospace" }} />
                      ))}
                    </Stack>
                  </Paper>
                </Box>

                {/* Pre-Create Checklist */}
                <Paper variant="outlined" sx={{ p: 2, borderRadius: 3, bgcolor: "#FCFCFD" }}>
                  <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1.25 }}>Pre-Create Verification Checklist</Typography>
                  <Divider sx={{ mb: 1.5 }} />
                  <Box sx={{ display: "grid", gap: 1, gridTemplateColumns: { xs: "1fr", sm: "repeat(2, 1fr)", md: "repeat(3, 1fr)" } }}>
                    {checks.map((item) => (
                      <Stack key={item.label} direction="row" spacing={1} sx={{ alignItems: "center", p: 1, borderRadius: 2, bgcolor: item.ok ? "#F0FDF4" : item.required ? "#FEF2F2" : "#FFFBEB", border: 1, borderColor: item.ok ? "#BBF7D0" : item.required ? "#FECACA" : "#FDE68A" }}>
                        <Box aria-hidden="true" sx={{ width: 20, height: 20, borderRadius: "50%", display: "grid", placeItems: "center", flexShrink: 0, fontSize: "0.7rem", fontWeight: 900, color: "#FFFFFF", bgcolor: item.ok ? "#15803D" : item.required ? "#DC2626" : "#D97706" }}>
                          {item.ok ? "✓" : item.required ? "!" : "i"}
                        </Box>
                        <Box sx={{ minWidth: 0 }}>
                          <Typography variant="caption" sx={{ fontWeight: 700, display: "block", color: "#18181B", lineHeight: 1.2 }}>{item.label}</Typography>
                          <Typography variant="caption" color="text.secondary" sx={{ fontSize: "0.68rem" }} noWrap>{item.detail}</Typography>
                        </Box>
                      </Stack>
                    ))}
                  </Box>
                </Paper>
              </Stack>
            );
          })()}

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
              <Button
                variant="contained"
                className="iimtu-shimmer-btn"
                onClick={() => void handleCreate()}
                disabled={submitting}
                startIcon={submitting ? <CircularProgress size={16} color="inherit" /> : undefined}
                sx={{ px: 3, minHeight: 42, fontWeight: 700 }}
              >
                {submitting ? "Creating..." : "Create Role"}
              </Button>
            )}
          </Box>
        </Stack>
      </Paper>
    </Container>
  );
}