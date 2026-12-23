import { Suspense } from "react";
import { Navigate, Route, Routes } from "react-router-dom";
import {
  Box,
  CircularProgress,
  Container,
  Stack,
  Typography,
} from "@mui/material";
import { STUDENT_TABS } from "./registry";
import PortalNavigation from "../common/PortalNavigation";
import UniversitySwitcher from "../common/UniversitySwitcher";
import HeaderUserMenu from "../common/HeaderUserMenu";
import PortalFooter from "../common/PortalFooter";
import { useActiveUniversityBranding } from "../../shared/useActiveUniversityBranding";

const allTabs = STUDENT_TABS.filter((t) => t.enabled).sort((a, b) => a.order - b.order);
const tabs = allTabs.filter((t) => t.path !== "profile");

export default function StudentShell() {
  const activeUniversity = useActiveUniversityBranding();
  const headerBg = activeUniversity?.branding.primaryColor ?? "primary.dark";
  const brandTitle = activeUniversity?.branding.displayTitle || activeUniversity?.name || "Student Portal";
  const logoUrl = activeUniversity?.branding.logoUrl;
  const bannerUrl = activeUniversity?.branding.bannerUrl;

  return (
    <Box sx={{ minHeight: "100vh", display: "flex", flexDirection: "column", bgcolor: "background.default" }}>
      <Box
        component="header"
        sx={{
          position: "sticky",
          top: 0,
          zIndex: 1100,
          borderBottom: 1,
          borderColor: "rgba(255,255,255,.12)",
          bgcolor: headerBg,
          color: "common.white",
          boxShadow: "0 4px 18px rgba(23,54,83,.18)",
        }}
      >
        <Container
          maxWidth="lg"
          sx={{
            py: 1.25,
            display: "flex",
            alignItems: "center",
            justifyContent: "space-between",
            gap: { xs: 1, sm: 2 },
            flexWrap: "wrap",
          }}
        >
          <Stack direction="row" spacing={1.25} sx={{ alignItems: "center", minWidth: 0, flexGrow: 1 }}>
            {logoUrl ? (
              <Box
                component="img"
                src={logoUrl}
                alt={`${brandTitle} logo`}
                sx={{ height: 36, maxWidth: 110, objectFit: "contain", bgcolor: "#FFF", borderRadius: 1, p: 0.35 }}
              />
            ) : (
              <Box
                sx={{
                  width: 36,
                  height: 36,
                  borderRadius: 2,
                  display: "grid",
                  placeItems: "center",
                  bgcolor: activeUniversity?.branding.secondaryColor ?? "secondary.main",
                  color: "white",
                  fontWeight: 800,
                  fontSize: 16,
                  flexShrink: 0,
                }}
              >
                {brandTitle.charAt(0).toUpperCase()}
              </Box>
            )}
            <Box sx={{ minWidth: 0 }}>
              <Typography variant="h6" sx={{ fontSize: { xs: "1rem", sm: "1.15rem" }, lineHeight: 1.2 }} noWrap>
                {brandTitle}
              </Typography>
              {activeUniversity?.branding.tagline && (
                <Typography
                  variant="caption"
                  sx={{ color: "rgba(255,255,255,.8)", display: { xs: "none", sm: "block" } }}
                  noWrap
                >
                  {activeUniversity.branding.tagline}
                </Typography>
              )}
            </Box>
          </Stack>
          <Stack direction="row" spacing={1.25} sx={{ alignItems: "center", flexShrink: 0 }}>
            <UniversitySwitcher />
            <HeaderUserMenu />
          </Stack>
        </Container>
        <PortalNavigation
          items={tabs.map((tab) => ({ label: tab.label, path: `/student/${tab.path}` }))}
          label="Student portal navigation"
        />
      </Box>
      {bannerUrl && (
        <Box component="img" src={bannerUrl} alt={`${brandTitle} banner`}
          sx={{ width: "100%", maxHeight: 140, objectFit: "cover", display: "block", borderBottom: 1, borderColor: "divider" }} />
      )}
      <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 }, flexGrow: 1, width: "100%", minWidth: 0 }}>
        <Suspense fallback={<CircularProgress />}>
          <Routes>
            <Route index element={<Navigate to={tabs[0].path} replace />} />
            {allTabs.map((t) => (
              <Route key={t.id} path={`${t.path}/*`} element={<t.component />} />
            ))}
            <Route path="*" element={<Navigate to={tabs[0].path} replace />} />
          </Routes>
        </Suspense>
      </Container>
      <PortalFooter portalLabel="Student Portal" />
    </Box>
  );
}