import { Suspense } from "react";
import { Link as RouterLink, Navigate, Route, Routes, useLocation, useNavigate } from "react-router-dom";
import {
  AppBar,
  Box,
  Button,
  Chip,
  CircularProgress,
  Container,
  Stack,
  Tab,
  Tabs,
  Toolbar,
  Typography,
} from "@mui/material";
import { STUDENT_TABS } from "./registry";
import { useAuthStore } from "../../shared/authStore";
import { logoutOnServer } from "../auth/authApi";

const tabs = STUDENT_TABS.filter((t) => t.enabled).sort((a, b) => a.order - b.order);

export default function StudentShell() {
  const { pathname } = useLocation();
  const navigate = useNavigate();
  const logout = useAuthStore((s) => s.logout);
  const current = tabs.find((t) => pathname.startsWith(`/student/${t.path}`))?.path ?? false;

  const onLogout = async () => {
    await logoutOnServer();
    logout();
    navigate("/login", { replace: true });
  };

  return (
    <Box sx={{ minHeight: "100vh", display: "flex", flexDirection: "column", bgcolor: "background.default" }}>
      <AppBar position="sticky" elevation={0} sx={{
        bgcolor: "primary.dark", color: "common.white",
        borderBottom: 1, borderColor: "rgba(255,255,255,.12)",
        boxShadow: "0 4px 18px rgba(23,54,83,.18)",
      }}>
        <Toolbar sx={{ maxWidth: 1280, width: "100%", mx: "auto", px: { xs: 2, sm: 3 } }}>
          <Stack direction="row" spacing={1.25} sx={{ alignItems: "center", flexGrow: 1 }}>
            <Box sx={{
              width: 34, height: 34, borderRadius: 2, display: "grid", placeItems: "center",
              bgcolor: "secondary.main", color: "white", fontWeight: 800, fontSize: 16,
            }}>E</Box>
            <Typography variant="h6">Student Portal</Typography>
          </Stack>
          <Chip size="small" label="STUDENT" variant="outlined" sx={{
            mr: 1.5, color: "white", borderColor: "rgba(255,255,255,.28)",
            bgcolor: "rgba(255,255,255,.08)",
          }} />
          <Button color="inherit" onClick={() => void onLogout()}
            sx={{ "&:hover": { bgcolor: "rgba(255,255,255,.1)" } }}>Log out</Button>
        </Toolbar>
        <Box sx={{ borderTop: 1, borderColor: "rgba(255,255,255,.1)" }}>
          <Container maxWidth="lg" sx={{ px: { xs: 0, sm: 2 } }}>
            <Tabs value={current} variant="scrollable" scrollButtons="auto"
              sx={{
                minHeight: 46,
                "& .MuiTab-root": { minHeight: 46, color: "rgba(255,255,255,.72)" },
                "& .MuiTab-root.Mui-selected": { color: "white" },
                "& .MuiTabs-indicator": { bgcolor: "secondary.light", height: 3, borderRadius: 3 },
              }}>
              {tabs.map((t) => (
                <Tab key={t.id} value={t.path} label={t.label}
                  component={RouterLink} to={`/student/${t.path}`} />
              ))}
            </Tabs>
          </Container>
        </Box>
      </AppBar>
      <Container maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 }, flexGrow: 1 }}>
        <Suspense fallback={<CircularProgress />}>
          <Routes>
            <Route index element={<Navigate to={tabs[0].path} replace />} />
            {tabs.map((t) => (
              <Route key={t.id} path={`${t.path}/*`} element={<t.component />} />
            ))}
            <Route path="*" element={<Navigate to={tabs[0].path} replace />} />
          </Routes>
        </Suspense>
      </Container>
      <Box component="footer" sx={{
        mt: "auto", borderTop: 1, borderColor: "rgba(255,255,255,.14)",
        bgcolor: "primary.dark", color: "white",
      }}>
        <Container maxWidth="lg" sx={{
          py: 2, display: "flex", justifyContent: "space-between", alignItems: "center",
          gap: 1, flexWrap: "wrap",
        }}>
          <Typography variant="body2" sx={{ color: "rgba(255,255,255,.72)" }}>
            Examination Management · Student Portal
          </Typography>
          <Button size="small" color="inherit"
            onClick={() => window.scrollTo({ top: 0, behavior: "smooth" })}>Back to top</Button>
        </Container>
      </Box>
    </Box>
  );
}