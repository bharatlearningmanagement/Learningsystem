import { useCallback, useEffect, useState } from "react";
import { Alert, Box, Button, CircularProgress, Container, Stack, TextField, Typography } from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useAuthStore } from "../../shared/authStore";

type Department = { id: string; name: string };
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const sectionSx = {
  p: { xs: 2, sm: 3 }, bgcolor: "background.paper", border: 1,
  borderColor: "divider", borderRadius: 3, boxShadow: "0 4px 18px rgba(30,41,59,.045)",
};

export default function DepartmentsPage() {
  const role = useAuthStore((state) => state.role);
  const admin = role === "ADMIN" || role === "SUPER_ADMIN";
  const [departments, setDepartments] = useState<Department[]>([]);
  const [selected, setSelected] = useState<Department | null>(null);
  const [members, setMembers] = useState<string[]>([]);
  const [name, setName] = useState("");
  const [memberId, setMemberId] = useState("");
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const load = useCallback(async () => {
    setLoading(true); setError("");
    try {
      const { data } = await api.get<Department[]>(admin ? "/auth/departments" : "/auth/departments/mine");
      setDepartments(data);
    } catch (reason) { setError((reason as ApiError).message || "Departments could not be loaded."); }
    finally { setLoading(false); }
  }, [admin]);
  useEffect(() => { void load(); }, [load]);

  const create = async () => {
    if (!name.trim()) { setError("Enter a department name."); return; }
    setBusy(true); setError(""); setSuccess("");
    try {
      await api.post("/auth/departments", { name: name.trim() });
      setName(""); await load(); setSuccess("Department created.");
    } catch (reason) { setError((reason as ApiError).message || "Department could not be created."); }
    finally { setBusy(false); }
  };
  const select = async (department: Department) => {
    setBusy(true); setError(""); setSelected(null); setMembers([]);
    try {
      const { data } = await api.get<string[]>(`/auth/departments/${department.id}/members`);
      setMembers(data); setSelected(department);
    } catch (reason) { setError((reason as ApiError).message || "Members could not be loaded."); }
    finally { setBusy(false); }
  };
  const changeMember = async (id: string, remove: boolean) => {
    if (!selected) return;
    if (!uuid.test(id.trim())) { setError("Enter a valid user UUID."); return; }
    if (remove && !window.confirm(`Remove ${id} from ${selected.name}?`)) return;
    setBusy(true); setError(""); setSuccess("");
    try {
      const path = `/auth/departments/${selected.id}/members/${id.trim()}`;
      if (remove) await api.delete(path);
      else await api.put(path);
      const { data } = await api.get<string[]>(`/auth/departments/${selected.id}/members`);
      setMembers(data); setMemberId(""); setSuccess(remove ? "Member removed." : "Member added.");
    } catch (reason) { setError((reason as ApiError).message || "Department membership could not be updated."); }
    finally { setBusy(false); }
  };
  return <Container component="main" maxWidth="md" sx={{ py: { xs: 2.5, sm: 4 } }}>
    <Stack spacing={3}>
      <Box sx={{ p: { xs: 2.5, sm: 3.5 }, borderRadius: 4, border: "1px solid #D9E6F1",
        background: "linear-gradient(112deg, #E6F0F9, #F2F7FC 58%, #E6F4F1)" }}>
        <Typography variant="overline" sx={{ color: "secondary.dark", fontWeight: 700, letterSpacing: ".08em" }}>Organisation workspace</Typography>
        <Typography variant="h4" component="h1">{admin ? "Departments" : "My departments"}</Typography>
        <Typography color="text.secondary" sx={{ mt: 0.75 }}>
          {admin ? "Create departments and manage their members." : "View the departments you belong to."}
        </Typography>
      </Box>
      <Alert severity="info">Department membership is not yet connected to paper ownership or approval.</Alert>
      {error && <Alert severity="error">{error}</Alert>}
      {success && <Alert severity="success">{success}</Alert>}
      {admin && <Box component="section" aria-labelledby="create-department-heading" sx={sectionSx}>
        <Typography id="create-department-heading" variant="h6" sx={{ mb: 2 }}>Create department</Typography>
        <Stack direction={{ xs: "column", sm: "row" }} spacing={1}>
          <TextField fullWidth label="Department name" value={name} onChange={(e) => setName(e.target.value)}
            slotProps={{ htmlInput: { maxLength: 150 } }} />
          <Button variant="contained" disabled={busy} onClick={() => void create()}>Create</Button>
        </Stack>
      </Box>}
      {loading ? <CircularProgress aria-label="Loading departments" /> : departments.length === 0
        ? <Typography>No departments found.</Typography>
        : <Stack spacing={1}>{departments.map((department) => <Box key={department.id} sx={{ ...sectionSx, overflowWrap: "anywhere" }}>
          <Stack direction={{ xs: "column", sm: "row" }} spacing={1} sx={{ alignItems: { sm: "center" } }}>
            <Box sx={{ flexGrow: 1 }}><Typography>{department.name}</Typography>
              <Typography variant="body2" color="text.secondary">{department.id}</Typography></Box>
            {admin && <Button disabled={busy} onClick={() => void select(department)}>Manage members</Button>}
          </Stack>
        </Box>)}</Stack>}
      {admin && selected && <Box component="section" aria-label={`Members of ${selected.name}`} sx={{ ...sectionSx, overflowWrap: "anywhere" }}>
        <Stack spacing={2}>
          <Typography variant="h6">Members of {selected.name}</Typography>
          <Typography variant="body2">Only active DEPARTMENT users can be added. Enter their user UUID.</Typography>
          <Stack direction={{ xs: "column", sm: "row" }} spacing={1}>
            <TextField fullWidth label="User UUID" value={memberId} onChange={(e) => setMemberId(e.target.value)} />
            <Button disabled={busy} variant="contained" onClick={() => void changeMember(memberId, false)}>Add member</Button>
          </Stack>
          {members.length === 0 ? <Typography>No members.</Typography> : members.map((id) =>
            <Stack key={id} direction="row" spacing={1} sx={{ alignItems: "center" }}>
              <Typography sx={{ flexGrow: 1, overflowWrap: "anywhere" }}>{id}</Typography>
              <Button disabled={busy} onClick={() => void changeMember(id, true)}>Remove</Button>
            </Stack>)}
        </Stack>
      </Box>}
    </Stack>
  </Container>;
}
