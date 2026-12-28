import { useEffect, useState, type FormEvent } from "react";
import { useNavigate } from "react-router-dom";
import {
  Alert,
  Box,
  Button,
  Checkbox,
  FormControlLabel,
  FormGroup,
  MenuItem,
  Paper,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useTenantStore } from "../../shared/tenantStore";

type PermissionItem = {
  id: string;
  code: string;
  name: string;
  category: string;
  scopeLevel: string;
};

export default function RoleCreatePage() {
  const navigate = useNavigate();
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);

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

  function validate() {
    const next: Record<string, string> = {};
    if (!code.trim()) next.code = "Role code is required";
    if (!name.trim()) next.name = "Role name is required";
    if (selectedPerms.length === 0) next.permissions = "Select at least one permission";
    setFieldErrors(next);
    return Object.keys(next).length === 0;
  }

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    setSuccess(null);
    if (!validate()) return;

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
    <Box sx={{ maxWidth: 820, mx: "auto", p: 2 }}>
      <Button onClick={() => navigate("/admin/rbac")} sx={{ mb: 2 }}>
        ← Back to Roles & Permissions
      </Button>
      <Paper sx={{ p: 3 }}>
        <Typography variant="h5" sx={{ fontWeight: 700 }} gutterBottom>
          Create Custom Role
        </Typography>
        <Typography variant="body2" color="text.secondary" sx={{ mb: 3 }}>
          Dedicated page form — no pop-up modals. Role creation is enforced by Role Management Service.
        </Typography>

        {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
        {success && <Alert severity="success" sx={{ mb: 2 }}>{success}</Alert>}

        <Stack component="form" onSubmit={handleSubmit} spacing={2.5} noValidate>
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
          <Box>
            <Typography variant="subtitle1" sx={{ fontWeight: 600 }} gutterBottom>
              Permissions
            </Typography>
            {fieldErrors.permissions && (
              <Alert severity="warning" sx={{ mb: 1 }}>{fieldErrors.permissions}</Alert>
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
          </Box>
          <Stack direction="row" spacing={2} sx={{ justifyContent: "flex-end" }}>
            <Button onClick={() => navigate("/admin/rbac")} disabled={submitting}>
              Cancel
            </Button>
            <Button type="submit" variant="contained" disabled={submitting}>
              {submitting ? "Creating..." : "Create Role"}
            </Button>
          </Stack>
        </Stack>
      </Paper>
    </Box>
  );
}
