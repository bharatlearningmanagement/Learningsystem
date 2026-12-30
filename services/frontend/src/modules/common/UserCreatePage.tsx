import { useEffect, useMemo, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Alert,
  Autocomplete,
  Box,
  Button,
  Checkbox,
  Chip,
  CircularProgress,
  Container,
  Divider,
  FormControlLabel,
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
import SmartCodeAutocomplete, { type SmartCodeOption } from "../../shared/SmartCodeAutocomplete";
import { useTenantStore } from "../../shared/tenantStore";
import PageGuideCard from "./PageGuideCard";

type RoleOption = { id: string; code: string; name: string; scopeLevel: string };
type DeptOption = { id: string; code: string; name: string };
type PermissionPreview = { roleCodes: string[]; effectivePermissions: string[] };
type ExistingUserOption = {
  id: string;
  employeeId?: string | null;
  displayName?: string | null;
  firstName?: string | null;
  lastName?: string | null;
  officialEmail?: string | null;
  username?: string | null;
  designation?: string | null;
};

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
  const [existingUsers, setExistingUsers] = useState<ExistingUserOption[]>([]);
  const [copiedEmpId, setCopiedEmpId] = useState(false);
  const [permSearch, setPermSearch] = useState("");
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

    api
      .get<ExistingUserOption[]>("/v1/users", {
        params: effectiveUniversityId ? { universityId: effectiveUniversityId } : undefined,
      })
      .then((res) => setExistingUsers(Array.isArray(res.data) ? res.data : []))
      .catch(() => setExistingUsers([]));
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

  const employeeCodeOptions = useMemo<SmartCodeOption[]>(
    () =>
      existingUsers
        .filter((u) => Boolean(u.employeeId?.trim()))
        .map((u) => {
          const code = (u.employeeId ?? "").trim();
          const fullName =
            u.displayName?.trim() ||
            [u.firstName, u.lastName].filter(Boolean).join(" ").trim() ||
            u.officialEmail?.trim() ||
            "";
          return {
            id: u.id,
            code,
            name: fullName,
            meta: u.designation || u.officialEmail || "",
          };
        }),
    [existingUsers]
  );

  const duplicateEmployee = useMemo(() => {
    const norm = employeeId.trim().toUpperCase();
    if (!norm) return undefined;
    return employeeCodeOptions.find((o) => o.code.trim().toUpperCase() === norm);
  }, [employeeId, employeeCodeOptions]);

  const duplicateEmail = useMemo(() => {
    const norm = officialEmail.trim().toLowerCase();
    if (!norm || !norm.includes("@")) return undefined;
    return existingUsers.find((u) => (u.officialEmail ?? "").trim().toLowerCase() === norm);
  }, [officialEmail, existingUsers]);

  const duplicateUsername = useMemo(() => {
    const norm = username.trim().toLowerCase();
    if (!norm || norm.length < 3) return undefined;
    return existingUsers.find((u) => (u.username ?? "").trim().toLowerCase() === norm);
  }, [username, existingUsers]);

  const filteredPreviewPermissions = useMemo(() => {
    const list = preview?.effectivePermissions ?? [];
    const q = permSearch.trim().toLowerCase();
    return q ? list.filter((p) => p.toLowerCase().includes(q)) : list;
  }, [preview, permSearch]);

  function validateStep(step: number): boolean {
    const next: Record<string, string> = {};
    if (step === 0) {
      if (!effectiveUniversityId) next.universityId = "An active university context is required";
      if (!employeeId.trim()) {
        next.employeeId = "Employee ID is required";
      } else if (employeeId.trim().length > 60) {
        next.employeeId = "Employee ID must be 60 characters or fewer";
      } else if (duplicateEmployee) {
        next.employeeId = `Employee ID "${duplicateEmployee.code}" already exists${duplicateEmployee.name ? ` (${duplicateEmployee.name})` : ""}`;
      }
    }
    if (step === 1) {
      if (firstName.trim().length < 2) next.firstName = "First name must be 2–100 characters";
      if (!lastName.trim()) next.lastName = "Last name is required";
      if (!officialEmail.trim() || !officialEmail.includes("@")) {
        next.officialEmail = "Valid official email is required";
      } else if (duplicateEmail) {
        const owner = duplicateEmail.displayName || [duplicateEmail.firstName, duplicateEmail.lastName].filter(Boolean).join(" ") || duplicateEmail.officialEmail;
        next.officialEmail = `Email "${officialEmail.trim().toLowerCase()}" is already registered${owner ? ` (${owner})` : ""}`;
      }
    }
    if (step === 2) {
      if (username.trim().length < 3) {
        next.username = "Username must be at least 3 characters";
      } else if (duplicateUsername) {
        next.username = `Username "${username.trim().toLowerCase()}" is already taken`;
      }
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
    if (!employeeId.trim()) {
      next.employeeId = "Employee ID is required";
    } else if (employeeId.trim().length > 60) {
      next.employeeId = "Employee ID must be 60 characters or fewer";
    } else if (duplicateEmployee) {
      next.employeeId = `Employee ID "${duplicateEmployee.code}" already exists${duplicateEmployee.name ? ` (${duplicateEmployee.name})` : ""}`;
    }
    if (firstName.trim().length < 2) next.firstName = "First name must be 2–100 characters";
    if (!lastName.trim()) next.lastName = "Last name is required";
    if (!officialEmail.trim() || !officialEmail.includes("@")) {
      next.officialEmail = "Valid official email is required";
    } else if (duplicateEmail) {
      const owner = duplicateEmail.displayName || [duplicateEmail.firstName, duplicateEmail.lastName].filter(Boolean).join(" ") || duplicateEmail.officialEmail;
      next.officialEmail = `Email "${officialEmail.trim().toLowerCase()}" is already registered${owner ? ` (${owner})` : ""}`;
    }
    if (username.trim().length < 3) {
      next.username = "Username must be at least 3 characters";
    } else if (duplicateUsername) {
      next.username = `Username "${username.trim().toLowerCase()}" is already taken`;
    }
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
                <SmartCodeAutocomplete
                  fullWidth
                  required
                  label="Employee ID"
                  placeholder="e.g. EMP-2026-001"
                  value={employeeId}
                  onChange={(nextCode) => {
                    setEmployeeId(nextCode);
                    if (fieldErrors.employeeId) {
                      setFieldErrors((prev) => {
                        const copy = { ...prev };
                        delete copy.employeeId;
                        return copy;
                      });
                    }
                  }}
                  options={employeeCodeOptions}
                  maxLength={60}
                  errorText={fieldErrors.employeeId || null}
                  helperText="Required — search existing IDs or create a unique Employee ID (max 60 chars)"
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
                  onChange={(e) => {
                    setOfficialEmail(e.target.value);
                    if (fieldErrors.officialEmail) setFieldErrors((prev) => ({ ...prev, officialEmail: "" }));
                  }}
                  error={Boolean(fieldErrors.officialEmail || duplicateEmail)}
                  helperText={
                    fieldErrors.officialEmail ||
                    (duplicateEmail
                      ? `Already registered to ${duplicateEmail.displayName || [duplicateEmail.firstName, duplicateEmail.lastName].filter(Boolean).join(" ") || duplicateEmail.officialEmail}`
                      : officialEmail.trim().includes("@")
                        ? "Email is available"
                        : "Checked automatically for duplicates in this university")
                  }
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
                  onChange={(e) => {
                    setUsername(e.target.value);
                    if (fieldErrors.username) setFieldErrors((prev) => ({ ...prev, username: "" }));
                  }}
                  error={Boolean(fieldErrors.username || duplicateUsername)}
                  helperText={
                    fieldErrors.username ||
                    (duplicateUsername
                      ? `Username "${username.trim().toLowerCase()}" is already in use`
                      : username.trim().length >= 3
                        ? "Username format looks good (verified again on submit)"
                        : "Minimum 3 characters — checked for duplicates when available")
                  }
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
                <Paper variant="outlined" sx={{ p: 2.25, borderRadius: 3, bgcolor: "#FCFCFD" }}>
                  <Stack
                    direction={{ xs: "column", sm: "row" }}
                    spacing={1.25}
                    sx={{ justifyContent: "space-between", alignItems: { sm: "center" }, mb: 1.5 }}
                  >
                    <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                      <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>
                        Effective Permission Preview
                      </Typography>
                      <Chip
                        size="small"
                        color="primary"
                        label={`${preview.effectivePermissions.length} permissions`}
                        sx={{ fontWeight: 700, fontSize: "0.7rem" }}
                      />
                      <Chip
                        size="small"
                        variant="outlined"
                        label={`${preview.roleCodes.length} role${preview.roleCodes.length === 1 ? "" : "s"}`}
                        sx={{ fontWeight: 600, fontSize: "0.7rem" }}
                      />
                    </Stack>
                    <TextField
                      size="small"
                      placeholder="Filter permissions..."
                      value={permSearch}
                      onChange={(e) => setPermSearch(e.target.value)}
                      sx={{ minWidth: { sm: 210 } }}
                    />
                  </Stack>
                  <Divider sx={{ mb: 1.5 }} />
                  {filteredPreviewPermissions.length === 0 ? (
                    <Typography variant="caption" color="text.secondary">
                      No permissions match &ldquo;{permSearch}&rdquo;.
                    </Typography>
                  ) : (
                    <Stack direction="row" sx={{ flexWrap: "wrap", gap: 0.75, maxHeight: 200, overflowY: "auto", pr: 0.5 }}>
                      {filteredPreviewPermissions.map((p) => (
                        <Chip
                          key={p}
                          label={p}
                          size="small"
                          variant="outlined"
                          sx={{ fontFamily: "ui-monospace, monospace", fontWeight: 600, fontSize: "0.72rem", bgcolor: "#FFFFFF" }}
                        />
                      ))}
                    </Stack>
                  )}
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

          {activeStep === 5 && (() => {
            const normEmpId = employeeId.trim().toUpperCase();
            const fullName = displayName.trim() || [firstName.trim(), middleName.trim(), lastName.trim()].filter(Boolean).join(" ") || "Untitled User";
            const initials = [firstName.trim()[0], lastName.trim()[0]].filter(Boolean).join("").toUpperCase() || fullName.slice(0, 2).toUpperCase();
            const checks = [
              { label: "Active university set", detail: effectiveUniversityName || effectiveUniversityId || "Missing", ok: Boolean(effectiveUniversityId), required: true },
              { label: "Employee ID unique", detail: duplicateEmployee ? `Duplicate of ${duplicateEmployee.code}` : normEmpId || "Missing", ok: Boolean(normEmpId) && !duplicateEmployee && normEmpId.length <= 60, required: true },
              { label: "Name & email valid", detail: officialEmail.trim() || "Missing email", ok: firstName.trim().length >= 2 && Boolean(lastName.trim()) && officialEmail.includes("@"), required: true },
              { label: "Authentication ready", detail: `${username.trim() || "No username"} · ${loginMethod}`, ok: username.trim().length >= 3 && (loginMethod !== "LOCAL" || temporaryPassword.length >= 8), required: true },
              { label: "Roles assigned", detail: `${selectedRoleIds.length} selected (${roleScope})`, ok: selectedRoleIds.length > 0, required: true },
              { label: "Departments scoped", detail: roleScope === "DEPARTMENT" ? (selectedDeptIds.length > 0 ? `${selectedDeptIds.length} assigned` : "Required for DEPT scope") : (selectedDeptIds.length > 0 ? `${selectedDeptIds.length} assigned` : "Optional"), ok: roleScope !== "DEPARTMENT" || selectedDeptIds.length > 0, required: roleScope === "DEPARTMENT" },
              { label: "Designation & mobile", detail: [designation.trim(), mobileNumber.trim()].filter(Boolean).join(" · ") || "Optional", ok: Boolean(designation.trim() || mobileNumber.trim()), required: false },
              { label: "Request comments", detail: requestComments.trim() ? `${requestComments.trim().length} chars` : "Optional note", ok: Boolean(requestComments.trim()), required: false },
            ];
            const doneCount = checks.filter((c) => c.ok).length;
            const pct = Math.round((doneCount / checks.length) * 100);
            const ready = checks.filter((c) => c.required).every((c) => c.ok);
            const copyEmp = async () => {
              try {
                await navigator.clipboard.writeText(normEmpId);
                setCopiedEmpId(true);
                window.setTimeout(() => setCopiedEmpId(false), 1800);
              } catch { setCopiedEmpId(false); }
            };
            return (
              <Stack spacing={2.5} className="emums-fade-in">
                <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
                  <Box>
                    <Typography variant="h6" sx={{ fontWeight: 800 }}>
                      Step 6: Review &amp; Submit
                    </Typography>
                    <Typography variant="body2" color="text.secondary">
                      Verify identity, authentication, roles, departments, and membership before submitting for approval.
                    </Typography>
                  </Box>
                  <Chip
                    label={ready ? "READY TO SUBMIT" : "CHECK REQUIRED FIELDS"}
                    color={ready ? "success" : "warning"}
                    sx={{ fontWeight: 800, fontSize: "0.68rem", alignSelf: { xs: "flex-start", sm: "center" } }}
                  />
                </Stack>

                {/* Live User Identity Banner */}
                <Box
                  sx={{
                    p: { xs: 2.25, sm: 3 },
                    borderRadius: 3,
                    background: "linear-gradient(135deg, #09090B 0%, #2B0D14 55%, #7F1D1D 100%)",
                    color: "#FFFFFF",
                    boxShadow: "0 14px 32px rgba(24,24,27,0.16)",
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
                          fontSize: "1.2rem",
                          bgcolor: "rgba(255,255,255,0.14)",
                          border: "1px solid rgba(255,255,255,0.28)",
                          color: "#FDE68A",
                          flexShrink: 0,
                        }}
                      >
                        {initials}
                      </Box>
                      <Box sx={{ minWidth: 0 }}>
                        <Stack direction="row" spacing={0.75} sx={{ alignItems: "center", flexWrap: "wrap", mb: 0.5 }}>
                          <Tooltip title={copiedEmpId ? "Copied!" : "Click to copy Employee ID"}>
                            <Chip
                              size="small"
                              clickable
                              onClick={() => void copyEmp()}
                              label={copiedEmpId ? `${normEmpId || "NO ID"} · Copied` : normEmpId || "EMPLOYEE ID MISSING"}
                              sx={{
                                bgcolor: "rgba(255,255,255,0.16)",
                                color: "#FFFFFF",
                                fontWeight: 800,
                                fontFamily: "ui-monospace, monospace",
                                border: "1px solid rgba(255,255,255,0.28)",
                              }}
                            />
                          </Tooltip>
                          <Chip
                            size="small"
                            label={`${userType} · ${roleScope}`}
                            sx={{ bgcolor: "rgba(244,162,46,0.22)", color: "#FDE68A", fontWeight: 700 }}
                          />
                          <Chip size="small" color="info" label="PENDING APPROVAL" sx={{ fontWeight: 700 }} />
                        </Stack>
                        <Typography variant="h5" sx={{ fontWeight: 800, color: "#FFFFFF" }} noWrap>
                          {fullName}
                        </Typography>
                        <Typography variant="body2" sx={{ color: "rgba(255,255,255,0.82)" }} noWrap>
                          {officialEmail || "No email provided"}
                          {designation.trim() ? ` · ${designation.trim()}` : ""}
                        </Typography>
                      </Box>
                    </Stack>
                    <Box
                      sx={{
                        minWidth: { sm: 176 },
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
                          {pct}%
                        </Typography>
                      </Stack>
                      <LinearProgress
                        variant="determinate"
                        value={pct}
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
                    </Box>
                  </Stack>
                </Box>

                {/* 2x2 Editable Summary Cards */}
                <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: { xs: "1fr", md: "repeat(2, 1fr)" } }}>
                  {/* Step 1: University Info */}
                  <Paper variant="outlined" sx={{ p: 2.5, borderRadius: 3 }}>
                    <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", mb: 1.5 }}>
                      <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                        <Chip size="small" label="STEP 1" sx={{ bgcolor: "#FEF2F2", color: "#991B1B", fontWeight: 800, fontSize: "0.64rem" }} />
                        <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>University Info</Typography>
                      </Stack>
                      <Button size="small" onClick={() => setActiveStep(0)} sx={{ color: "#C8102E", fontWeight: 700 }}>
                        Edit Step 1
                      </Button>
                    </Stack>
                    <Stack spacing={1.25}>
                      <Box sx={{ p: 1.25, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                        <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>Active University</Typography>
                        <Typography variant="body2" sx={{ fontWeight: 700 }}>{effectiveUniversityName || effectiveUniversityId || "—"}</Typography>
                      </Box>
                      <Box sx={{ display: "grid", gap: 1.25, gridTemplateColumns: "1fr 1fr" }}>
                        <Box sx={{ p: 1.25, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                          <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>Employee ID</Typography>
                          <Typography variant="body2" sx={{ fontWeight: 800, fontFamily: "ui-monospace, monospace" }}>
                            {normEmpId || "Missing"}
                          </Typography>
                        </Box>
                        <Box sx={{ p: 1.25, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                          <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>Designation</Typography>
                          <Typography variant="body2" sx={{ fontWeight: 600 }}>{designation.trim() || "Not specified"}</Typography>
                        </Box>
                      </Box>
                    </Stack>
                  </Paper>

                  {/* Step 2: Personal Info */}
                  <Paper variant="outlined" sx={{ p: 2.5, borderRadius: 3 }}>
                    <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", mb: 1.5 }}>
                      <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                        <Chip size="small" label="STEP 2" sx={{ bgcolor: "#FEF2F2", color: "#991B1B", fontWeight: 800, fontSize: "0.64rem" }} />
                        <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>Personal Info</Typography>
                      </Stack>
                      <Button size="small" onClick={() => setActiveStep(1)} sx={{ color: "#C8102E", fontWeight: 700 }}>
                        Edit Step 2
                      </Button>
                    </Stack>
                    <Stack spacing={1.25}>
                      <Box sx={{ p: 1.25, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                        <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>Full / Display Name</Typography>
                        <Typography variant="body2" sx={{ fontWeight: 700 }}>{fullName}</Typography>
                      </Box>
                      <Box sx={{ p: 1.25, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                        <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>Official Email</Typography>
                        <Typography variant="body2" sx={{ fontWeight: 600 }}>{officialEmail || "—"}</Typography>
                      </Box>
                      <Box sx={{ display: "grid", gap: 1.25, gridTemplateColumns: "1fr 1fr" }}>
                        <Box sx={{ p: 1.25, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                          <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>Mobile</Typography>
                          <Typography variant="body2">{mobileNumber.trim() || "—"}</Typography>
                        </Box>
                        <Box sx={{ p: 1.25, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                          <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>Language</Typography>
                          <Typography variant="body2">{preferredLanguage === "hi" ? "Hindi" : "English"}</Typography>
                        </Box>
                      </Box>
                    </Stack>
                  </Paper>

                  {/* Step 3: Authentication */}
                  <Paper variant="outlined" sx={{ p: 2.5, borderRadius: 3 }}>
                    <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", mb: 1.5 }}>
                      <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                        <Chip size="small" label="STEP 3" sx={{ bgcolor: "#FEF2F2", color: "#991B1B", fontWeight: 800, fontSize: "0.64rem" }} />
                        <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>Authentication</Typography>
                      </Stack>
                      <Button size="small" onClick={() => setActiveStep(2)} sx={{ color: "#C8102E", fontWeight: 700 }}>
                        Edit Step 3
                      </Button>
                    </Stack>
                    <Stack spacing={1.25}>
                      <Box sx={{ display: "grid", gap: 1.25, gridTemplateColumns: "1.2fr 0.8fr" }}>
                        <Box sx={{ p: 1.25, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                          <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>Username</Typography>
                          <Typography variant="body2" sx={{ fontWeight: 800, fontFamily: "ui-monospace, monospace" }}>{username.trim().toLowerCase() || "—"}</Typography>
                        </Box>
                        <Box sx={{ p: 1.25, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                          <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>Login Method</Typography>
                          <Typography variant="body2" sx={{ fontWeight: 700 }}>{loginMethod}</Typography>
                        </Box>
                      </Box>
                      <Stack direction="row" spacing={0.75} sx={{ flexWrap: "wrap" }}>
                        <Chip
                          size="small"
                          color={loginMethod === "LOCAL" ? (temporaryPassword.length >= 8 ? "success" : "warning") : "info"}
                          variant="outlined"
                          label={loginMethod === "LOCAL" ? (temporaryPassword.length >= 8 ? "Temp password set" : "Password incomplete") : "SSO managed"}
                          sx={{ fontWeight: 700 }}
                        />
                        {loginMethod === "LOCAL" && (
                          <Chip
                            size="small"
                            variant="outlined"
                            label={mustChangePassword ? "Change on first login" : "Keep initial password"}
                          />
                        )}
                        <Chip
                          size="small"
                          variant="outlined"
                          label={accountExpiryDate ? `Expires ${accountExpiryDate}` : "No account expiry"}
                        />
                      </Stack>
                    </Stack>
                  </Paper>

                  {/* Step 5: Membership */}
                  <Paper variant="outlined" sx={{ p: 2.5, borderRadius: 3 }}>
                    <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", mb: 1.5 }}>
                      <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                        <Chip size="small" label="STEP 5" sx={{ bgcolor: "#FEF2F2", color: "#991B1B", fontWeight: 800, fontSize: "0.64rem" }} />
                        <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>Membership</Typography>
                      </Stack>
                      <Button size="small" onClick={() => setActiveStep(4)} sx={{ color: "#C8102E", fontWeight: 700 }}>
                        Edit Step 5
                      </Button>
                    </Stack>
                    <Stack spacing={1.25}>
                      <Box sx={{ p: 1.25, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                        <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600, display: "block", mb: 0.75 }}>
                          Membership Type (Quick Switch)
                        </Typography>
                        <Stack direction="row" spacing={0.75}>
                          {(["PERMANENT", "TEMPORARY"] as const).map((mt) => (
                            <Chip
                              key={mt}
                              size="small"
                              label={mt}
                              clickable
                              variant={membershipType === mt ? "filled" : "outlined"}
                              color={membershipType === mt ? "primary" : "default"}
                              onClick={() => setMembershipType(mt)}
                              sx={{ fontWeight: 700 }}
                            />
                          ))}
                        </Stack>
                      </Box>
                      <Stack direction="row" spacing={0.75} sx={{ flexWrap: "wrap" }}>
                        <Chip size="small" variant="outlined" label={`Status: PENDING`} />
                        <Chip
                          size="small"
                          color={primaryUniversity ? "success" : "default"}
                          variant="outlined"
                          label={primaryUniversity ? "Primary University" : "Secondary University"}
                        />
                        <Chip
                          size="small"
                          variant="outlined"
                          label={membershipStartDate || membershipEndDate ? `${membershipStartDate || "Now"} → ${membershipEndDate || "Open"}` : "Immediate · No end date"}
                        />
                      </Stack>
                    </Stack>
                  </Paper>
                </Box>

                {/* Full-width Step 4: Roles & Departments */}
                <Paper variant="outlined" sx={{ p: 2.5, borderRadius: 3 }}>
                  <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "center", mb: 1.5 }}>
                    <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                      <Chip size="small" label="STEP 4" sx={{ bgcolor: "#FEF2F2", color: "#991B1B", fontWeight: 800, fontSize: "0.64rem" }} />
                      <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                        Roles &amp; Departments ({assignedRoleOptions.length} roles · {assignedDeptOptions.length} departments)
                      </Typography>
                    </Stack>
                    <Button size="small" onClick={() => setActiveStep(3)} sx={{ color: "#C8102E", fontWeight: 700 }}>
                      Edit Step 4
                    </Button>
                  </Stack>
                  <Box sx={{ display: "grid", gap: 2, gridTemplateColumns: { xs: "1fr", md: "1fr 1fr" } }}>
                    <Box sx={{ p: 1.5, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                      <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 700, display: "block", mb: 0.75 }}>
                        Assigned Roles ({userType} / {roleScope})
                      </Typography>
                      <Stack direction="row" sx={{ flexWrap: "wrap", gap: 0.75 }}>
                        {assignedRoleOptions.length === 0 ? (
                          <Typography variant="caption" color="text.disabled">No roles selected.</Typography>
                        ) : assignedRoleOptions.map((r) => (
                          <Chip
                            key={r.id}
                            size="small"
                            label={r.id === primaryRoleId ? `★ ${r.name} (${r.code})` : `${r.name} (${r.code})`}
                            color={r.id === primaryRoleId ? "primary" : "default"}
                            variant={r.id === primaryRoleId ? "filled" : "outlined"}
                            sx={{ fontWeight: 700 }}
                          />
                        ))}
                      </Stack>
                    </Box>
                    <Box sx={{ p: 1.5, bgcolor: "#FAF8F7", borderRadius: 2 }}>
                      <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 700, display: "block", mb: 0.75 }}>
                        Assigned Departments
                      </Typography>
                      <Stack direction="row" sx={{ flexWrap: "wrap", gap: 0.75 }}>
                        {assignedDeptOptions.length === 0 ? (
                          <Typography variant="caption" color="text.disabled">
                            {roleScope === "DEPARTMENT" ? "Required for DEPARTMENT scope." : "None assigned (optional)."}
                          </Typography>
                        ) : assignedDeptOptions.map((d) => (
                          <Chip
                            key={d.id}
                            size="small"
                            label={d.id === primaryDepartmentId ? `★ ${d.code} — ${d.name}` : `${d.code} — ${d.name}`}
                            color={d.id === primaryDepartmentId ? "primary" : "default"}
                            variant={d.id === primaryDepartmentId ? "filled" : "outlined"}
                            sx={{ fontWeight: 700 }}
                          />
                        ))}
                      </Stack>
                    </Box>
                  </Box>
                  {(roleEffectiveDate || roleExpiryDate || preview) && (
                    <Stack direction="row" spacing={1} sx={{ flexWrap: "wrap", gap: 0.75, mt: 1.5 }}>
                      {(roleEffectiveDate || roleExpiryDate) && (
                        <Chip size="small" variant="outlined" label={`Role window: ${roleEffectiveDate || "Now"} → ${roleExpiryDate || "Open"}`} />
                      )}
                      {preview && (
                        <Chip size="small" color="info" variant="outlined" label={`${preview.effectivePermissions.length} effective permissions calculated`} sx={{ fontWeight: 700 }} />
                      )}
                    </Stack>
                  )}
                </Paper>

                {/* Pre-Submit Verification Checklist */}
                <Paper variant="outlined" sx={{ p: 2, borderRadius: 3, bgcolor: "#FCFCFD" }}>
                  <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1.25 }}>
                    Pre-Submit Verification Checklist
                  </Typography>
                  <Divider sx={{ mb: 1.5 }} />
                  <Box sx={{ display: "grid", gap: 1, gridTemplateColumns: { xs: "1fr", sm: "repeat(2, 1fr)", md: "repeat(4, 1fr)" } }}>
                    {checks.map((item) => (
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
                          <Typography variant="caption" color="text.secondary" sx={{ fontSize: "0.68rem", display: "block" }} noWrap>
                            {item.detail}
                          </Typography>
                        </Box>
                      </Stack>
                    ))}
                  </Box>
                </Paper>

                {/* Request Comments */}
                <Paper variant="outlined" sx={{ p: 2, borderRadius: 3 }}>
                  <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1 }}>
                    Request Comments <Typography component="span" variant="caption" color="text.secondary">(Optional note for approver)</Typography>
                  </Typography>
                  <TextField
                    fullWidth
                    multiline
                    minRows={3}
                    placeholder="Add context for the University Admin / Platform Super Admin reviewing this onboarding request..."
                    value={requestComments}
                    onChange={(e) => setRequestComments(e.target.value)}
                  />
                </Paper>
              </Stack>
            );
          })()}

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
                <Button
                  variant="contained"
                  className="iimtu-shimmer-btn"
                  onClick={() => void submit(false)}
                  disabled={submitting}
                  startIcon={submitting ? <CircularProgress size={16} color="inherit" /> : undefined}
                  sx={{ px: 3, minHeight: 42, fontWeight: 700 }}
                >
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