import { useEffect, useMemo, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Alert,
  Box,
  Button,
  Checkbox,
  Chip,
  Divider,
  FormControlLabel,
  MenuItem,
  Paper,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useTenantStore } from "../../shared/tenantStore";

type RoleOption = { id: string; code: string; name: string; scopeLevel: string };
type DeptOption = { id: string; code: string; name: string };
type PermissionPreview = { roleCodes: string[]; effectivePermissions: string[] };

export default function UserCreatePage() {
  const navigate = useNavigate();
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);
  const activeUniversityName = useTenantStore((s) => s.activeUniversityName);

  const [roles, setRoles] = useState<RoleOption[]>([]);
  const [departments, setDepartments] = useState<DeptOption[]>([]);
  const [preview, setPreview] = useState<PermissionPreview | null>(null);

  // Section A: University Information (University locked to active tenant; no dropdown)
  const [employeeId, setEmployeeId] = useState("");
  const [designation, setDesignation] = useState("");

  // Section B: Personal Information
  const [firstName, setFirstName] = useState("");
  const [middleName, setMiddleName] = useState("");
  const [lastName, setLastName] = useState("");
  const [displayNameEdited, setDisplayNameEdited] = useState(false);
  const [displayName, setDisplayName] = useState("");
  const [officialEmail, setOfficialEmail] = useState("");
  const [mobileNumber, setMobileNumber] = useState("");
  const [preferredLanguage, setPreferredLanguage] = useState("en");

  // Section C: Authentication Information (NO password fields — Auth Service provisions after approval)
  const [username, setUsername] = useState("");
  const [loginMethod, setLoginMethod] = useState("LOCAL");
  const [accountExpiryDate, setAccountExpiryDate] = useState("");

  // Section D: Role & Department Assignment
  const [userType, setUserType] = useState("ACADEMIC");
  const [roleScope, setRoleScope] = useState("UNIVERSITY");
  const [selectedRoleIds, setSelectedRoleIds] = useState<string[]>([]);
  const [primaryRoleId, setPrimaryRoleId] = useState("");
  const [selectedDeptIds, setSelectedDeptIds] = useState<string[]>([]);
  const [primaryDepartmentId, setPrimaryDepartmentId] = useState("");
  const [roleEffectiveDate, setRoleEffectiveDate] = useState("");
  const [roleExpiryDate, setRoleExpiryDate] = useState("");

  // Section E: University Membership
  const [membershipType, setMembershipType] = useState("PERMANENT");
  const [membershipStartDate, setMembershipStartDate] = useState("");
  const [membershipEndDate, setMembershipEndDate] = useState("");
  const [primaryUniversity, setPrimaryUniversity] = useState(true);

  // Section F: Approval & Submission
  const [requestComments, setRequestComments] = useState("");
  const [confirmCancel, setConfirmCancel] = useState(false);

  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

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
        params: { universityId: activeUniversityId || undefined, status: "ACTIVE", page: 0, size: 100 },
      })
      .then((res) => setDepartments(res.data?.content ?? []))
      .catch(() => setDepartments([]));
  }, [activeUniversityId]);

  useEffect(() => {
    if (!displayNameEdited) {
      const built = [firstName.trim(), middleName.trim(), lastName.trim()].filter(Boolean).join(" ");
      setDisplayName(built);
    }
  }, [firstName, middleName, lastName, displayNameEdited]);

  useEffect(() => {
    if (!activeUniversityId || selectedRoleIds.length === 0) {
      setPreview(null);
      return;
    }
    api
      .post<PermissionPreview>("/v1/users/permissions/preview", {
        universityId: activeUniversityId,
        roleIds: selectedRoleIds,
      })
      .then(({ data }) => setPreview(data))
      .catch(() => setPreview(null));
  }, [activeUniversityId, selectedRoleIds]);

  const assignedRoleOptions = useMemo(
    () => roles.filter((r) => selectedRoleIds.includes(r.id)),
    [roles, selectedRoleIds]
  );
  const assignedDeptOptions = useMemo(
    () => departments.filter((d) => selectedDeptIds.includes(d.id)),
    [departments, selectedDeptIds]
  );

  function toggleRole(id: string) {
    setSelectedRoleIds((prev) => {
      const next = prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id];
      if (!next.includes(primaryRoleId)) setPrimaryRoleId(next[0] ?? "");
      return next;
    });
  }

  function toggleDept(id: string) {
    setSelectedDeptIds((prev) => {
      const next = prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id];
      if (!next.includes(primaryDepartmentId)) setPrimaryDepartmentId(next[0] ?? "");
      return next;
    });
  }

  function validate(strict: boolean) {
    const next: Record<string, string> = {};
    if (!activeUniversityId) next.universityId = "An active university context is required";
    if (firstName.trim().length < 2) next.firstName = "First name must be 2–100 characters";
    if (!lastName.trim()) next.lastName = "Last name is required";
    if (!officialEmail.trim() || !officialEmail.includes("@")) next.officialEmail = "Valid official email is required";
    if (username.trim().length < 3) next.username = "Username must be at least 3 characters";
    if (strict) {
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

  async function submit(asDraft: boolean) {
    setError(null);
    setSuccess(null);
    if (!validate(!asDraft)) return;

    setSubmitting(true);
    try {
      const payload = {
        universityId: activeUniversityId,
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
      setTimeout(() => navigate("/admin/departments"), 800);
    } catch (err) {
      const apiErr = err as ApiError;
      if (apiErr.fieldErrors) setFieldErrors(apiErr.fieldErrors);
      setError(apiErr.message || "Failed to save user request");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Box sx={{ maxWidth: 920, mx: "auto", p: 2 }}>
      <Button onClick={() => navigate("/admin/departments")} sx={{ mb: 2 }}>
        ← Back
      </Button>
      <Paper sx={{ p: 3 }}>
        <Typography variant="h5" sx={{ fontWeight: 700, mb: 1 }}>
          Create University User
        </Typography>
        {activeUniversityName && (
          <Chip label={`Active University: ${activeUniversityName}`} color="primary" variant="outlined" sx={{ mb: 2 }} />
        )}

        {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
        {fieldErrors.universityId && <Alert severity="warning" sx={{ mb: 2 }}>{fieldErrors.universityId}</Alert>}
        {success && <Alert severity="success" sx={{ mb: 2 }}>{success}</Alert>}

        <Stack spacing={3}>
          {/* Section A: University Information */}
          <Box>
            <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 1.5 }}>
              A. University Information
            </Typography>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
              <TextField
                fullWidth
                label="Employee ID"
                value={employeeId}
                onChange={(e) => setEmployeeId(e.target.value)}
              />
              <TextField
                fullWidth
                label="Designation"
                value={designation}
                onChange={(e) => setDesignation(e.target.value)}
              />
            </Stack>
          </Box>
          <Divider />

          {/* Section B: Personal Information */}
          <Box>
            <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 1.5 }}>
              B. Personal Information
            </Typography>
            <Stack spacing={2}>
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
          </Box>
          <Divider />

          {/* Section C: Authentication Information */}
          <Box>
            <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 1.5 }}>
              C. Authentication Information
            </Typography>
            <Alert severity="info" sx={{ mb: 2 }}>
              Passwords are system-managed by API Auth Service after approval. No password is entered or stored here.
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
          </Box>
          <Divider />

          {/* Section D: Role & Department Assignment */}
          <Box>
            <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 1.5 }}>
              D. Role and Department Assignment
            </Typography>
            <Stack spacing={2}>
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

              <Box>
                <Typography variant="body2" sx={{ fontWeight: 600, mb: 0.5 }}>
                  Role Assignment *
                </Typography>
                {fieldErrors.roles && <Alert severity="warning" sx={{ mb: 1 }}>{fieldErrors.roles}</Alert>}
                <Stack direction="row" sx={{ flexWrap: "wrap", gap: 1 }}>
                  {roles.map((r) => (
                    <FormControlLabel
                      key={r.id}
                      control={<Checkbox checked={selectedRoleIds.includes(r.id)} onChange={() => toggleRole(r.id)} />}
                      label={`${r.name} (${r.code})`}
                    />
                  ))}
                </Stack>
              </Box>

              {assignedRoleOptions.length > 0 && (
                <TextField select label="Primary Role" value={primaryRoleId} onChange={(e) => setPrimaryRoleId(e.target.value)}>
                  {assignedRoleOptions.map((r) => (
                    <MenuItem key={r.id} value={r.id}>{r.name} ({r.code})</MenuItem>
                  ))}
                </TextField>
              )}

              <Box>
                <Typography variant="body2" sx={{ fontWeight: 600, mb: 0.5 }}>
                  Department Assignment {roleScope === "DEPARTMENT" ? "*" : "(Optional)"}
                </Typography>
                {fieldErrors.departments && <Alert severity="warning" sx={{ mb: 1 }}>{fieldErrors.departments}</Alert>}
                <Stack direction="row" sx={{ flexWrap: "wrap", gap: 1 }}>
                  {departments.map((d) => (
                    <FormControlLabel
                      key={d.id}
                      control={<Checkbox checked={selectedDeptIds.includes(d.id)} onChange={() => toggleDept(d.id)} />}
                      label={`${d.code} — ${d.name}`}
                    />
                  ))}
                </Stack>
              </Box>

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
          </Box>
          <Divider />

          {/* Section E: University Membership */}
          <Box>
            <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 1.5 }}>
              E. University Membership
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
              sx={{ mt: 1 }}
              control={<Checkbox checked={primaryUniversity} onChange={(e) => setPrimaryUniversity(e.target.checked)} />}
              label="Primary University Membership"
            />
          </Box>
          <Divider />

          {/* Section F: Approval & Submission */}
          <Box>
            <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 1.5 }}>
              F. Approval and Submission
            </Typography>
            <TextField
              fullWidth
              multiline
              minRows={2}
              label="Request Comments"
              value={requestComments}
              onChange={(e) => setRequestComments(e.target.value)}
            />
          </Box>

          {confirmCancel && (
            <Alert
              severity="warning"
              action={
                <Stack direction="row" spacing={1}>
                  <Button size="small" onClick={() => setConfirmCancel(false)}>Keep Editing</Button>
                  <Button size="small" color="warning" variant="contained" onClick={() => navigate("/admin/departments")}>
                    Discard &amp; Leave
                  </Button>
                </Stack>
              }
            >
              Discard unsaved changes and return?
            </Alert>
          )}

          <Stack direction="row" spacing={2} sx={{ justifyContent: "flex-end" }}>
            <Button onClick={() => setConfirmCancel(true)} disabled={submitting}>Cancel</Button>
            <Button variant="outlined" onClick={() => void submit(true)} disabled={submitting}>
              Save Draft
            </Button>
            <Button variant="contained" onClick={() => void submit(false)} disabled={submitting}>
              {submitting ? "Submitting..." : "Submit for Approval"}
            </Button>
          </Stack>
        </Stack>
      </Paper>
    </Box>
  );
}
