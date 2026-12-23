import { Suspense } from "react";
import { Navigate, Route, Routes, useNavigate } from "react-router-dom";
import {
  AppBar,
  Box,
  Button,
  Chip,
  CircularProgress,
  Container,
  Stack,
  Toolbar,
  Typography,
} from "@mui/material";
import { STUDENT_TABS } from "./registry";
import { useAuthStore } from "../../shared/authStore";
import { logoutOnServer } from "../auth/authApi";
import PortalNavigation from "../common/PortalNavigation";
import { useActiveUniversityBranding } from "../../shared/useActiveUniversityBranding";

const tabs = STUDENT_TABS.filter((t) => t.enabled).sort((a, b) => a.order - b.order);

export default function StudentShell() {
  const navigate = useNavigate();
  const logout = useAuthStore((s) => s.logout);
  const activeUniversity = useActiveUniversityBranding();
  const headerBg = activeUniversity?.branding.primaryColor ?? "primary.dark";
  const brandTitle = activeUniversity?.branding.displayTitle || activeUniversity?.name || "Student Portal";
  const logoUrl = activeUniversity?.branding.logoUrl;
  const bannerUrl = activeUniversity?.branding.bannerUrl;

  const onLogout = async () => {
    await logoutOnServer();
    logout();
    navigate("/login", { replace: true });
  };

  return (
    <Box sx={{ minHeight: "100vh", display: "flex", flexDirection: "column", bgcolor: "background.default" }}>
      <AppBar position="sticky" elevation={0} sx={{
        bgcolor: headerBg, color: "common.white",
        borderBottom: 1, borderColor: "rgba(255,255,255,.12)",
        boxShadow: "0 4px 18px rgba(23,54,83,.18)",
      }}>
        <Toolbar sx={{ maxWidth: 1280, width: "100%", mx: "auto", px: { xs: 2, sm: 3 }, gap: 1, flexWrap: "wrap", py: 1 }}>
          <Stack direction="row" spacing={1.25} sx={{ alignItems: "center", flexGrow: 1, minWidth: 0 }}>
            {logoUrl ? (
              <Box component="img" src={logoUrl} alt={`${brandTitle} logo`}
                sx={{ height: 36, maxWidth: 110, objectFit: "contain", bgcolor: "#FFF", borderRadius: 1, p: 0.35 }} />
            ) : (
              <Box sx={{
                width: 34, height: 34, borderRadius: 2, display: "grid", placeItems: "center",
                bgcolor: activeUniversity?.branding.secondaryColor ?? "secondary.main", color: "white", fontWeight: 800, fontSize: 16,
              }}>{brandTitle.charAt(0).toUpperCase()}</Box>
            )}
            <Typography variant="h6" noWrap>{brandTitle}</Typography>
          </Stack>
          <Chip size="small" label="STUDENT" variant="outlined" sx={{
            display: { xs: "none", sm: "inline-flex" },
            mr: 1.5, color: "white", borderColor: "rgba(255,255,255,.28)",
            bgcolor: "rgba(255,255,255,.08)",
          }} />
          <Button color="inherit" onClick={() => void onLogout()}
            sx={{ "&:hover": { bgcolor: "rgba(255,255,255,.1)" } }}>Log out</Button>
        </Toolbar>
        <PortalNavigation items={tabs.map((tab) => ({ label: tab.label, path: `/student/${tab.path}` }))}
          label="Student portal navigation" />
      </AppBar>
      {bannerUrl && (
        <Box component="img" src={bannerUrl} alt={`${brandTitle} banner`}
          sx={{ width: "100%", maxHeight: 140, objectFit: "cover", display: "block", borderBottom: 1, borderColor: "divider" }} />
      )}
      <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 }, flexGrow: 1, width: "100%", minWidth: 0 }}>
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