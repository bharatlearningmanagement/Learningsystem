import { useEffect, useState, type FormEvent } from "react";
import { useNavigate, useParams } from "react-router-dom";
import {
  Alert,
  Box,
  Button,
  CircularProgress,
  MenuItem,
  Paper,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useTenantStore } from "../../shared/tenantStore";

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

export default function DepartmentFormPage() {
  const { id } = useParams<{ id: string }>();
  const isEdit = Boolean(id);
  const navigate = useNavigate();
  const activeUniversityId = useTenantStore((s) => s.activeUniversityId);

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
    api
      .get<{ content: DepartmentOption[] }>("/v1/role-management/departments", {
        params: { universityId: activeUniversityId || undefined, page: 0, size: 100 },
      })
      .then(({ data }) => {
        const list = (data?.content ?? []).filter((d) => !id || d.id !== id);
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

  function validate() {
    const next: Record<string, string> = {};
    const trimmedCode = code.trim();
    const trimmedName = name.trim();
    const trimmedShort = shortName.trim();

    if (!trimmedCode) next.code = "Department Code is required";
    else if (trimmedCode.length > 20) next.code = "Department Code must be at most 20 characters";

    if (!trimmedName) next.name = "Department Name is required";
    else if (trimmedName.length > 150) next.name = "Department Name must be at most 150 characters";

    if (trimmedShort.length > 50) next.shortName = "Short Name must be at most 50 characters";
    if (!departmentType) next.departmentType = "Department Type is required";
    if (!status) next.status = "Status is required";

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

  return (
    <Box sx={{ maxWidth: 760, mx: "auto", p: 2 }}>
      <Button onClick={() => navigate("/admin/departments")} sx={{ mb: 2 }}>
        ← Back to Departments
      </Button>
      <Paper sx={{ p: 3 }}>
        <Typography variant="h5" sx={{ fontWeight: 700, mb: 3 }}>
          {isEdit ? "Edit Department" : "Create Department"}
        </Typography>

        {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
        {success && <Alert severity="success" sx={{ mb: 2 }}>{success}</Alert>}

        <Stack component="form" onSubmit={handleSubmit} spacing={2.5} noValidate>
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
            helperText="Optional — for hierarchical departments"
          >
            <MenuItem value="">None (Top-Level Department)</MenuItem>
            {parentOptions.map((d) => (
              <MenuItem key={d.id} value={d.id}>
                {d.code} — {d.name}
              </MenuItem>
            ))}
          </TextField>

          <Stack direction="row" spacing={2} sx={{ justifyContent: "flex-end" }}>
            <Button onClick={() => navigate("/admin/departments")} disabled={submitting}>
              Cancel
            </Button>
            <Button type="submit" variant="contained" disabled={submitting}>
              {submitting ? "Saving..." : isEdit ? "Update Department" : "Create Department"}
            </Button>
          </Stack>
        </Stack>
      </Paper>
    </Box>
  );
}
