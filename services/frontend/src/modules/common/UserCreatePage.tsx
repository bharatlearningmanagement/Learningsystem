import { useEffect, useMemo, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Alert,
  Autocomplete,
  Box,
  Button,
  Checkbox,
  Chip,
  Container,
  FormControlLabel,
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

type RoleOption = { id: string; code: string; name: string; scopeLevel: string };
type DeptOption = { id: string; code: string; name: string };
type PermissionPreview = { roleCodes: string[]; effectivePermissions: string[] };

const STEPS = [
  "University Info",
  "Personal Info",
  "Authentication",
  "Roles & Departments",
  "Membership",
  "Review & Submit",
];

export default function UserCreatePage() {
  const navigate = useNavigate();
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const activeUniversityName = useTenantStore((s) => s.activeUniversityName);
  const [resolvedUniId, setResolvedUniId] = useState(activeUniversityId ?? "");
  const [resolvedUniName, setResolvedUniName] = useState(activeUniversityName ?? "");
  const effectiveUniversityId = activeUniversityId || resolvedUniId;
  const effectiveUniversityName = activeUniversityName || resolvedUniName;

  const [activeStep, setActiveStep] = useState(0);
  const [roles, setRoles] = useState<RoleOption[]>([]);
  const [departments, setDepartments] = useState<DeptOption[]>([]);
  const [preview, setPreview] = useState<PermissionPreview | null>(null);

  // Step 1: University Information (University locked to active tenant; no dropdown)
  const [employeeId, setEmployeeId] = useState("");
  const [designation, setDesignation] = useState("");

  // Step 2: Personal Information
  const [firstName, setFirstName] = useState("");
  const [middleName, setMiddleName] = useState("");
  const [lastName, setLastName] = useState("");
  const [displayNameEdited, setDisplayNameEdited] = useState(false);
  const [displayName, setDisplayName] = useState("");
  const [officialEmail, setOfficialEmail] = useState("");
  const [mobileNumber, setMobileNumber] = useState("");
  const [preferredLanguage, setPreferredLanguage] = useState("en");

  // Step 3: Authentication Information (temporary password forwarded to Auth Service, never stored in role_db)
  const [username, setUsername] = useState("");
  const [loginMethod, setLoginMethod] = useState("LOCAL");
  const [temporaryPassword, setTemporaryPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [mustChangePassword, setMustChangePassword] = useState(true);
  const [accountExpiryDate, setAccountExpiryDate] = useState("");

  // Step 4: Role & Department Assignment
  const [userType, setUserType] = useState("ACADEMIC");
  const [roleScope, setRoleScope] = useState("UNIVERSITY");
  const [selectedRoleIds, setSelectedRoleIds] = useState<string[]>([]);
  const [primaryRoleId, setPrimaryRoleId] = useState("");
  const [selectedDeptIds, setSelectedDeptIds] = useState<string[]>([]);
  const [primaryDepartmentId, setPrimaryDepartmentId] = useState("");
  const [roleEffectiveDate, setRoleEffectiveDate] = useState("");
  const [roleExpiryDate, setRoleExpiryDate] = useState("");

  // Step 5: University Membership
  const [membershipType, setMembershipType] = useState("PERMANENT");
  const [membershipStartDate, setMembershipStartDate] = useState("");
  const [membershipEndDate, setMembershipEndDate] = useState("");
  const [primaryUniversity, setPrimaryUniversity] = useState(true);

  // Step 6: Approval & Submission
  const [requestComments, setRequestComments] = useState("");
  const [confirmCancel, setConfirmCancel] = useState(false);

  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  useEffect(() => {
    if (activeUniversityId) {
      setResolvedUniId(activeUniversityId);
      setResolvedUniName(activeUniversityName ?? "");
      return;
    }
    api
      .get<{ universityId?: string; id?: string; universityName?: string; name?: string; isDefault?: boolean }[]>(
        "/v1/tenant/my-universities"
      )
      .then(({ data }) => {
        const list = data ?? [];
        const picked = list.find((u) => u.isDefault) ?? list[0];
        if (picked) {
          setResolvedUniId(picked.universityId ?? picked.id ?? "");
          setResolvedUniName(picked.universityName ?? picked.name ?? "");
          return;
        }
        return api
          .get<{ content?: { id: string; name: string }[] }>("/v1/academic/universities", { params: { page: 0, size: 10 } })
          .then((res) => {
            const first = res.data?.content?.[0];
            if (first) {
              setResolvedUniId(first.id);
              setResolvedUniName(first.name);
            }
          });
      })
      .catch(() =>
        api
          .get<{ content?: { id: string; name: string }[] }>("/v1/academic/universities", { params: { page: 0, size: 10 } })
          .then((res) => {
            const first = res.data?.content?.[0];
            if (first) {
              setResolvedUniId(first.id);
              setResolvedUniName(first.name);
            }
          })
          .catch(() => {})
      );
  }, [activeUniversityId, activeUniversityName]);

  useEffect(() => {
    api
      .get<RoleOption[]>("/v1/role-management/tenant/roles")
      .then((res) =>
        setRoles(
          (res.data ?? []).filter(
            (r) => r.scopeLevel !== "PLATFORM" && r.scopeLevel !== "MULTI_UNIVERSITY"
          )
        )
      )
      .catch(() => setRoles([]));

    api
      .get<{ content: DeptOption[] }>("/v1/role-management/departments", {
        params: { universityId: effectiveUniversityId || undefined, status: "ACTIVE", page: 0, size: 100 },
      })
      .then((res) => setDepartments(res.data?.content ?? []))
      .catch(() => setDepartments([]));
  }, [effectiveUniversityId]);

  useEffect(() => {
    if (!displayNameEdited) {
      const built = [firstName.trim(), middleName.trim(), lastName.trim()].filter(Boolean).join(" ");
      setDisplayName(built);
    }
  }, [firstName, middleName, lastName, displayNameEdited]);

  useEffect(() => {
    if (!effectiveUniversityId || selectedRoleIds.length === 0) {
      setPreview(null);
      return;
    }
    api
      .post<PermissionPreview>("/v1/users/permissions/preview", {
        universityId: effectiveUniversityId,
        roleIds: selectedRoleIds,
      })
      .then(({ data }) => setPreview(data))
      .catch(() => setPreview(null));
  }, [effectiveUniversityId, selectedRoleIds]);

  const assignedRoleOptions = useMemo(
    () => roles.filter((r) => selectedRoleIds.includes(r.id)),
    [roles, selectedRoleIds]
  );
  const assignedDeptOptions = useMemo(
    () => departments.filter((d) => selectedDeptIds.includes(d.id)),
    [departments, selectedDeptIds]
  );

  function validateStep(step: number): boolean {
    const next: Record<string, string> = {};
    if (step === 0 && !effectiveUniversityId) {
      next.universityId = "An active university context is required";
    }
    if (step === 1) {
      if (firstName.trim().length < 2) next.firstName = "First name must be 2–100 characters";
      if (!lastName.trim()) next.lastName = "Last name is required";
      if (!officialEmail.trim() || !officialEmail.includes("@")) {
        next.officialEmail = "Valid official email is required";
      }
    }
    if (step === 2) {
      if (username.trim().length < 3) next.username = "Username must be at least 3 characters";
      if (loginMethod === "LOCAL" && temporaryPassword.length < 8) {
        next.temporaryPassword = "Temporary password must be at least 8 characters";
      }
    }
    if (step === 3) {
      if (selectedRoleIds.length === 0) next.roles = "Select at least one role";
      if (roleScope === "DEPARTMENT" && selectedDeptIds.length === 0) {
        next.departments = "Select at least one department for DEPARTMENT scope";
      }
      if (roleEffectiveDate && roleExpiryDate && roleExpiryDate <= roleEffectiveDate) {
        next.roleExpiryDate = "Role expiry date must be after effective date";
      }
    }
    if (step === 4) {
      if (membershipStartDate && membershipEndDate && membershipEndDate <= membershipStartDate) {
        next.membershipEndDate = "Membership end date must be after start date";
      }
    }
    setFieldErrors(next);
    return Object.keys(next).length === 0;
  }

  function validateAll(strict: boolean): boolean {
    const next: Record<string, string> = {};
    if (!effectiveUniversityId) next.universityId = "An active university context is required";
    if (firstName.trim().length < 2) next.firstName = "First name must be 2–100 characters";
    if (!lastName.trim()) next.lastName = "Last name is required";
    if (!officialEmail.trim() || !officialEmail.includes("@")) {
      next.officialEmail = "Valid official email is required";
    }
    if (username.trim().length < 3) next.username = "Username must be at least 3 characters";
    if (strict) {
      if (loginMethod === "LOCAL" && temporaryPassword.length < 8) {
        next.temporaryPassword = "Temporary password must be at least 8 characters";
      }
      if (selectedRoleIds.length === 0) next.roles = "Select at least one role";
      if (roleScope === "DEPARTMENT" && selectedDeptIds.length === 0) {
        next.departments = "Select at least one department for DEPARTMENT scope";
      }
      if (membershipStartDate && membershipEndDate && membershipEndDate <= membershipStartDate) {
        next.membershipEndDate = "Membership end date must be after start date";
      }
      if (roleEffectiveDate && roleExpiryDate && roleExpiryDate <= roleEffectiveDate) {
        next.roleExpiryDate = "Role expiry date must be after effective date";
      }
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

  async function submit(asDraft: boolean) {
    setError(null);
    setSuccess(null);
    if (!validateAll(!asDraft)) return;

    setSubmitting(true);
    try {
      const payload = {
        universityId: effectiveUniversityId,
        firstName: firstName.trim(),
        middleName: middleName.trim() || null,
        lastName: lastName.trim(),
        displayName: displayName.trim() || null,
        officialEmail: officialEmail.trim().toLowerCase(),
        mobileNumber: mobileNumber.trim() || null,
        preferredLanguage,
        employeeId: employeeId.trim() || null,
        designation: designation.trim() || null,
        username: username.trim().toLowerCase(),
        loginMethod,
        temporaryPassword: loginMethod === "LOCAL" && temporaryPassword ? temporaryPassword : null,
        mustChangePassword: loginMethod === "LOCAL" ? mustChangePassword : false,
        accountExpiryDate: accountExpiryDate || null,
        userType,
        roleScope,
        assignedRoleIds: selectedRoleIds,
        primaryRoleId: primaryRoleId || null,
        assignedDepartmentIds: selectedDeptIds,
        primaryDepartmentId: primaryDepartmentId || null,
        roleEffectiveDate: roleEffectiveDate || null,
        roleExpiryDate: roleExpiryDate || null,
        membershipType,
        membershipStartDate: membershipStartDate || null,
        membershipEndDate: membershipEndDate || null,
        primaryUniversity,
        requestComments: requestComments.trim() || null,
      };
      const endpoint = asDraft ? "/v1/users/drafts" : "/v1/users";
      await api.post(endpoint, payload);
      setSuccess(
        asDraft
          ? "User request saved as DRAFT. No credentials were provisioned."
          : "User request submitted for approval. Credentials will be provisioned by Auth Service after approval."
      );
      setTimeout(() => navigate("/admin/users"), 800);
    } catch (err) {
      const apiErr = err as ApiError;
      if (apiErr.fieldErrors) setFieldErrors(apiErr.fieldErrors);
      setError(apiErr.message || "Failed to save user request");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Button onClick={() => navigate("/admin/users")} sx={{ mb: 2 }}>
        ← Back to User Management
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
          Create University User
        </Typography>
        <Typography sx={{ color: "rgba(255,255,255,.88)", mt: 0.75 }}>
          Onboard a university user profile, assign roles and departments, and submit for approval.
        </Typography>
        {effectiveUniversityName && (
          <Chip label={`Active University: ${effectiveUniversityName}`} color="primary" variant="outlined" sx={{ mt: 1.5 }} />
        )}
      </Box>

      <Box sx={{ mb: 2.5 }}>
        <PageGuideCard
          title="How User Creation Works"
          purpose="Complete each step: University Info → Personal Info → Authentication → Roles & Departments → Membership → Review & Submit."
          rules="Passwords are never entered or stored in Role Management. After approval, Auth Service provisions credentials securely and sends password setup instructions. Department assignment is mandatory for DEPARTMENT-scoped roles."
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
        {fieldErrors.universityId && <Alert severity="warning" sx={{ mb: 2 }}>{fieldErrors.universityId}</Alert>}
        {success && <Alert severity="success" sx={{ mb: 2 }}>{success}</Alert>}

        <Stack spacing={2.5}>
          {activeStep === 0 && (
            <Stack spacing={2}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                Step 1: University Information
              </Typography>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                <TextField
                  fullWidth
                  label="Employee ID"
                  value={employeeId}
                  onChange={(e) => setEmployeeId(e.target.value)}
                  helperText="Optional — unique within the university when provided"
                />
                <TextField
                  fullWidth
                  label="Designation"
                  value={designation}
                  onChange={(e) => setDesignation(e.target.value)}
                  helperText="Optional — e.g. Professor, Controller, Coordinator"
                />
              </Stack>
            </Stack>
          )}

          {activeStep === 1 && (
            <Stack spacing={2}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                Step 2: Personal Information
              </Typography>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                <TextField
                  fullWidth
                  required
                  label="First Name"
                  value={firstName}
                  onChange={(e) => setFirstName(e.target.value)}
                  error={Boolean(fieldErrors.firstName)}
                  helperText={fieldErrors.firstName}
                />
                <TextField
                  fullWidth
                  label="Middle Name"
                  value={middleName}
                  onChange={(e) => setMiddleName(e.target.value)}
                />
                <TextField
                  fullWidth
                  required
                  label="Last Name"
                  value={lastName}
                  onChange={(e) => setLastName(e.target.value)}
                  error={Boolean(fieldErrors.lastName)}
                  helperText={fieldErrors.lastName}
                />
              </Stack>
              <TextField
                label="Display Name"
                value={displayName}
                onChange={(e) => {
                  setDisplayNameEdited(true);
                  setDisplayName(e.target.value);
                }}
                helperText="Auto-generated from name"
              />
              <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                <TextField
                  fullWidth
                  required
                  type="email"
                  label="Official Email"
                  value={officialEmail}
                  onChange={(e) => setOfficialEmail(e.target.value)}
                  error={Boolean(fieldErrors.officialEmail)}
                  helperText={fieldErrors.officialEmail}
                />
                <TextField
                  fullWidth
                  label="Mobile Number"
                  value={mobileNumber}
                  onChange={(e) => setMobileNumber(e.target.value)}
                />
                <TextField
                  select
                  fullWidth
                  label="Preferred Language"
                  value={preferredLanguage}
                  onChange={(e) => setPreferredLanguage(e.target.value)}
                >
                  <MenuItem value="en">English</MenuItem>
                  <MenuItem value="hi">Hindi</MenuItem>
                </TextField>
              </Stack>
            </Stack>
          )}

          {activeStep === 2 && (
            <Stack spacing={2}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                Step 3: Authentication Information
              </Typography>
              <Alert severity="info">
                For LOCAL accounts, provide a temporary password. It is never stored in Role Management and must be changed by the user on first login.
              </Alert>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                <TextField
                  fullWidth
                  required
                  label="Username"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  error={Boolean(fieldErrors.username)}
                  helperText={fieldErrors.username}
                />
                <TextField
                  select
                  fullWidth
                  required
                  label="Login Method"
                  value={loginMethod}
                  onChange={(e) => setLoginMethod(e.target.value)}
                >
                  <MenuItem value="LOCAL">LOCAL</MenuItem>
                  <MenuItem value="SSO">SSO</MenuItem>
                </TextField>
              </Stack>
              {loginMethod === "LOCAL" && (
                <Stack spacing={1.5}>
                  <TextField
                    fullWidth
                    required
                    type={showPassword ? "text" : "password"}
                    label="Temporary / Default Password"
                    value={temporaryPassword}
                    onChange={(e) => setTemporaryPassword(e.target.value)}
                    error={Boolean(fieldErrors.temporaryPassword)}
                    helperText={fieldErrors.temporaryPassword || "Minimum 8 characters"}
                  />
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                    <FormControlLabel
                      control={<Checkbox checked={showPassword} onChange={(e) => setShowPassword(e.target.checked)} />}
                      label="Show password"
                    />
                    <FormControlLabel
                      control={
                        <Checkbox
                          checked={mustChangePassword}
                          onChange={(e) => setMustChangePassword(e.target.checked)}
                        />
                      }
                      label="Require password change on first login"
                    />
                  </Stack>
                </Stack>
              )}
              <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                <TextField
                  fullWidth
                  label="Account Activation Status"
                  value="PENDING"
                  slotProps={{ input: { readOnly: true } }}
                />
                <TextField
                  fullWidth
                  type="date"
                  label="Account Expiry Date"
                  value={accountExpiryDate}
                  onChange={(e) => setAccountExpiryDate(e.target.value)}
                  slotProps={{ inputLabel: { shrink: true } }}
                />
              </Stack>
            </Stack>
          )}

          {activeStep === 3 && (
            <Stack spacing={2}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                Step 4: Role and Department Assignment
              </Typography>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                <TextField select fullWidth required label="User Type" value={userType} onChange={(e) => setUserType(e.target.value)}>
                  <MenuItem value="ADMINISTRATIVE">Administrative</MenuItem>
                  <MenuItem value="ACADEMIC">Academic</MenuItem>
                  <MenuItem value="EXAMINATION">Examination</MenuItem>
                  <MenuItem value="OTHER">Other</MenuItem>
                </TextField>
                <TextField select fullWidth required label="Role Scope" value={roleScope} onChange={(e) => setRoleScope(e.target.value)}>
                  <MenuItem value="UNIVERSITY">University</MenuItem>
                  <MenuItem value="DEPARTMENT">Department</MenuItem>
                  <MenuItem value="EXAMINATION">Examination</MenuItem>
                </TextField>
              </Stack>

              <Autocomplete
                multiple
                disableCloseOnSelect
                options={roles}
                value={assignedRoleOptions}
                getOptionLabel={(option) => `${option.name} (${option.code})`}
                isOptionEqualToValue={(option, value) => option.id === value.id}
                onChange={(_event, nextValues) => {
                  const nextIds = nextValues.map((r) => r.id);
                  setSelectedRoleIds(nextIds);
                  if (!nextIds.includes(primaryRoleId)) {
                    setPrimaryRoleId(nextIds[0] ?? "");
                  }
                }}
                renderOption={(props, option, { selected }) => {
                  const { key, ...rest } = props;
                  return (
                    <li key={key} {...rest}>
                      <Checkbox checked={selected} sx={{ mr: 1 }} />
                      {option.name} ({option.code})
                    </li>
                  );
                }}
                renderInput={(params) => (
                  <TextField
                    {...params}
                    required
                    label="Role Assignment"
                    placeholder={selectedRoleIds.length === 0 ? "Search and select roles..." : ""}
                    error={Boolean(fieldErrors.roles)}
                    helperText={fieldErrors.roles}
                  />
                )}
              />

              {assignedRoleOptions.length > 0 && (
                <TextField select label="Primary Role" value={primaryRoleId} onChange={(e) => setPrimaryRoleId(e.target.value)}>
                  {assignedRoleOptions.map((r) => (
                    <MenuItem key={r.id} value={r.id}>{r.name} ({r.code})</MenuItem>
                  ))}
                </TextField>
              )}

              <Autocomplete
                multiple
                disableCloseOnSelect
                options={departments}
                value={assignedDeptOptions}
                getOptionLabel={(option) => `${option.code} — ${option.name}`}
                isOptionEqualToValue={(option, value) => option.id === value.id}
                onChange={(_event, nextValues) => {
                  const nextIds = nextValues.map((d) => d.id);
                  setSelectedDeptIds(nextIds);
                  if (!nextIds.includes(primaryDepartmentId)) {
                    setPrimaryDepartmentId(nextIds[0] ?? "");
                  }
                }}
                renderOption={(props, option, { selected }) => {
                  const { key, ...rest } = props;
                  return (
                    <li key={key} {...rest}>
                      <Checkbox checked={selected} sx={{ mr: 1 }} />
                      {option.code} — {option.name}
                    </li>
                  );
                }}
                renderInput={(params) => (
                  <TextField
                    {...params}
                    required={roleScope === "DEPARTMENT"}
                    label={`Department Assignment${roleScope === "DEPARTMENT" ? "" : " (Optional)"}`}
                    placeholder={selectedDeptIds.length === 0 ? "Search and select departments..." : ""}
                    error={Boolean(fieldErrors.departments)}
                    helperText={fieldErrors.departments}
                  />
                )}
              />

              {assignedDeptOptions.length > 0 && (
                <TextField select label="Primary Department" value={primaryDepartmentId} onChange={(e) => setPrimaryDepartmentId(e.target.value)}>
                  {assignedDeptOptions.map((d) => (
                    <MenuItem key={d.id} value={d.id}>{d.code} — {d.name}</MenuItem>
                  ))}
                </TextField>
              )}

              <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                <TextField
                  fullWidth
                  type="date"
                  label="Role Effective Date"
                  value={roleEffectiveDate}
                  onChange={(e) => setRoleEffectiveDate(e.target.value)}
                  slotProps={{ inputLabel: { shrink: true } }}
                />
                <TextField
                  fullWidth
                  type="date"
                  label="Role Expiry Date"
                  value={roleExpiryDate}
                  onChange={(e) => setRoleExpiryDate(e.target.value)}
                  error={Boolean(fieldErrors.roleExpiryDate)}
                  helperText={fieldErrors.roleExpiryDate}
                  slotProps={{ inputLabel: { shrink: true } }}
                />
              </Stack>

              {preview && (
                <Paper variant="outlined" sx={{ p: 2, bgcolor: "action.hover" }}>
                  <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1 }}>
                    Effective Permission Preview (Backend Calculated)
                  </Typography>
                  <Stack direction="row" sx={{ flexWrap: "wrap", gap: 0.75 }}>
                    {preview.effectivePermissions.map((p) => (
                      <Chip key={p} label={p} size="small" variant="outlined" />
                    ))}
                  </Stack>
                </Paper>
              )}
            </Stack>
          )}

          {activeStep === 4 && (
            <Stack spacing={2}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                Step 5: University Membership
              </Typography>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
                <TextField select fullWidth required label="Membership Type" value={membershipType} onChange={(e) => setMembershipType(e.target.value)}>
                  <MenuItem value="PERMANENT">Permanent</MenuItem>
                  <MenuItem value="TEMPORARY">Temporary</MenuItem>
                </TextField>
                <TextField
                  fullWidth
                  type="date"
                  label="Membership Start Date"
                  value={membershipStartDate}
                  onChange={(e) => setMembershipStartDate(e.target.value)}
                  slotProps={{ inputLabel: { shrink: true } }}
                />
                <TextField
                  fullWidth
                  type="date"
                  label="Membership End Date"
                  value={membershipEndDate}
                  onChange={(e) => setMembershipEndDate(e.target.value)}
                  error={Boolean(fieldErrors.membershipEndDate)}
                  helperText={fieldErrors.membershipEndDate}
                  slotProps={{ inputLabel: { shrink: true } }}
                />
              </Stack>
              <FormControlLabel
                control={<Checkbox checked={primaryUniversity} onChange={(e) => setPrimaryUniversity(e.target.checked)} />}
                label="Primary University Membership"
              />
            </Stack>
          )}

          {activeStep === 5 && (
            <Stack spacing={2}>
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                Step 6: Review &amp; Submit
              </Typography>
              <Paper variant="outlined" sx={{ p: 2, bgcolor: "action.hover" }}>
                <Stack spacing={0.75}>
                  <Typography variant="body2"><strong>Name:</strong> {displayName || `${firstName} ${lastName}`}</Typography>
                  <Typography variant="body2"><strong>Email:</strong> {officialEmail}</Typography>
                  <Typography variant="body2"><strong>Username:</strong> {username} ({loginMethod})</Typography>
                  <Typography variant="body2"><strong>User Type / Scope:</strong> {userType} / {roleScope}</Typography>
                  <Typography variant="body2">
                    <strong>Roles:</strong> {assignedRoleOptions.map((r) => r.code).join(", ") || "None"}
                  </Typography>
                  <Typography variant="body2">
                    <strong>Departments:</strong> {assignedDeptOptions.map((d) => d.code).join(", ") || "None"}
                  </Typography>
                  <Typography variant="body2"><strong>Membership:</strong> {membershipType} (Status: PENDING)</Typography>
                </Stack>
              </Paper>
              <TextField
                fullWidth
                multiline
                minRows={3}
                label="Request Comments"
                value={requestComments}
                onChange={(e) => setRequestComments(e.target.value)}
              />
            </Stack>
          )}

          {confirmCancel && (
            <Alert
              severity="warning"
              action={
                <Stack direction="row" spacing={1}>
                  <Button size="small" onClick={() => setConfirmCancel(false)}>Keep Editing</Button>
                  <Button size="small" color="warning" variant="contained" onClick={() => navigate("/admin/users")}>
                    Discard &amp; Leave
                  </Button>
                </Stack>
              }
            >
              Discard unsaved changes and return?
            </Alert>
          )}

          <Box sx={{ display: "flex", justifyContent: "space-between", alignItems: "center", pt: 1, flexWrap: "wrap", gap: 1.5 }}>
            <Stack direction="row" spacing={1}>
              <Button onClick={() => setConfirmCancel(true)} disabled={submitting}>Cancel</Button>
              {activeStep > 0 && (
                <Button variant="outlined" onClick={handleBack} disabled={submitting}>
                  ← Previous
                </Button>
              )}
            </Stack>
            <Stack direction="row" spacing={1.5}>
              <Button variant="outlined" onClick={() => void submit(true)} disabled={submitting}>
                Save Draft
              </Button>
              {activeStep < STEPS.length - 1 ? (
                <Button variant="contained" onClick={handleNext} disabled={submitting}>
                  Next →
                </Button>
              ) : (
                <Button variant="contained" onClick={() => void submit(false)} disabled={submitting}>
                  {submitting ? "Submitting..." : "Submit for Approval"}
                </Button>
              )}
            </Stack>
          </Box>
        </Stack>
      </Paper>
    </Container>
  );
}