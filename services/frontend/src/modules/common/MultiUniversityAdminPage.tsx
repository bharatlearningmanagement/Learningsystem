import { useEffect, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Container,
  Grid,
  Stack,
  Typography,
} from "@mui/material";
import { useNavigate } from "react-router-dom";
import { api } from "../../shared/api";
import { useTenantStore, type AssignedUniversity } from "../../shared/tenantStore";
import PaginationBar, { paginate } from "./PaginationBar";
import PageGuideCard from "./PageGuideCard";

export default function MultiUniversityAdminPage() {
  const navigate = useNavigate();
  const { activeUniversityId, setAssignedUniversities, setActiveContext, effectivePermissions } = useTenantStore();
  const [universities, setUniversities] = useState<AssignedUniversity[]>([]);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(6);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    api
      .get<AssignedUniversity[]>("/v1/tenant/my-universities")
      .then((res) => {
        setUniversities(res.data);
        setAssignedUniversities(res.data);
      })
      .catch((e: unknown) => {
        setError((e as { message?: string })?.message ?? "Failed to load assigned universities");
      });
  }, [setAssignedUniversities]);

  const handleSelect = async (universityId: string) => {
    try {
      const res = await api.post("/v1/tenant/switch", { universityId });
      setActiveContext({
        universityId: res.data.universityId,
        universityName: res.data.universityName,
        tenantKey: res.data.tenantKey,
        roles: res.data.roles ?? [],
        permissions: res.data.permissions ?? [],
      });
      navigate("/admin");
    } catch (e: unknown) {
      setError((e as { message?: string })?.message ?? "Failed to switch university");
    }
  };

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Box sx={{ mb: 3 }}>
        <Typography variant="h4" sx={{ fontWeight: 700 }}>Assigned Universities</Typography>
        <Typography variant="body2" color="text.secondary">
          Select an authorised university to switch context and refresh your effective permissions.
        </Typography>
      </Box>

      {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}

      <Box sx={{ mb: 2 }}>
        <PageGuideCard
          title="How Assigned Universities Work"
          purpose="View the universities assigned to your account and switch active university context cleanly."
          rules="Switching university reloads permissions, navigation, and scoped data immediately. Unassigned universities are inaccessible."
        />
      </Box>

      <Grid container spacing={2}>
        {paginate(universities, page, pageSize).map((u) => {
          const isActive = u.universityId === activeUniversityId;
          return (
            <Grid size={{ xs: 12, sm: 6, md: 4 }} key={u.id}>
              <Card variant="outlined" sx={{ borderColor: isActive ? "primary.main" : undefined, borderWidth: isActive ? 2 : 1, borderRadius: 3 }}>
                <CardContent sx={{ py: { xs: 2.5, sm: 3 }, px: { xs: 2.5, sm: 3.5 } }}>
                  <Stack direction="row" sx={{ justifyContent: "space-between", alignItems: "flex-start", mb: 1 }}>
                    <Typography variant="h6" sx={{ fontWeight: 700 }}>{u.universityName}</Typography>
                    {isActive && <Chip size="small" color="primary" label="Active" />}
                  </Stack>
                  <Typography variant="caption" color="text.secondary" sx={{ display: "block", mb: 1.5 }}>
                    {u.universityCode} · {u.tenantKey}
                  </Typography>
                  <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: "wrap", mb: 2 }}>
                    {u.roles.map((r) => (
                      <Chip key={r.roleId} size="small" label={r.roleCode} variant="outlined" />
                    ))}
                  </Stack>
                  <Button
                    fullWidth
                    variant={isActive ? "outlined" : "contained"}
                    onClick={() => void handleSelect(u.universityId)}
                  >
                    {isActive ? "Open Dashboard" : "Switch to University"}
                  </Button>
                </CardContent>
              </Card>
            </Grid>
          );
        })}
        {universities.length === 0 && (
          <Grid size={{ xs: 12 }}>
            <Alert severity="info">No active university assignments found for your account.</Alert>
          </Grid>
        )}
      </Grid>

      {universities.length > 0 && (
        <PaginationBar
          totalItems={universities.length}
          page={page}
          pageSize={pageSize}
          onPageChange={setPage}
          onPageSizeChange={setPageSize}
          pageSizeOptions={[6, 12, 24]}
        />
      )}

      {effectivePermissions.length > 0 && (
        <Box sx={{ mt: 4 }}>
          <Typography variant="subtitle1" sx={{ fontWeight: 600, mb: 1 }}>
            Active University Effective Permissions ({effectivePermissions.length})
          </Typography>
          <Stack direction="row" spacing={0.75} useFlexGap sx={{ flexWrap: "wrap" }}>
            {effectivePermissions.map((p) => (
              <Chip key={p} size="small" label={p} />
            ))}
          </Stack>
        </Box>
      )}
    </Container>
  );
}
