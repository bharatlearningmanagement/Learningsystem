import { Suspense } from "react";
import { Navigate, Route, Routes, useLocation } from "react-router-dom";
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
import IimtuTopBar from "../common/IimtuTopBar";
import { useActiveUniversityBranding } from "../../shared/useActiveUniversityBranding";
import { IIMTU_NAME, IIMTU_TAGLINE } from "../../shared/brandConfig";

const allTabs = STUDENT_TABS.filter((t) => t.enabled).sort((a, b) => a.order - b.order);
const tabs = allTabs.filter((t) => t.path !== "profile");

export default function StudentShell() {
  const { pathname } = useLocation();
  useActiveUniversityBranding();
  const brandTitle = IIMTU_NAME;
  const navItems = tabs.map((tab) => ({ label: tab.label, path: `/student/${tab.path}` }));

  return (
    <Box sx={{ minHeight: "100vh", display: "flex", flexDirection: "column", bgcolor: "#F7F6F5" }}>
      <Box
        component="header"
        className="emums-nav-enter"
        sx={{
          position: "sticky",
          top: 0,
          zIndex: 1100,
          bgcolor: "rgba(255, 255, 255, 0.96)",
          backdropFilter: "blur(14px)",
          WebkitBackdropFilter: "blur(14px)",
          borderBottom: "2px solid #C8102E",
          boxShadow: "0 6px 24px rgba(24, 24, 27, 0.08)",
        }}
      >
        <IimtuTopBar navItems={navItems} />
        <Container maxWidth="lg">
          <Box
            sx={{
              py: 1.15,
              display: "flex",
              alignItems: "center",
              justifyContent: "space-between",
              gap: { xs: 1, sm: 2 },
              flexWrap: "wrap",
            }}
          >
            <Stack direction="row" spacing={1.5} sx={{ alignItems: "center", minWidth: 0, flexGrow: 1 }}>
              <Box
                component="img"
                src="/iimtu/logo-light-bg.webp"
                alt="IIMT University Meerut"
                sx={{ height: 42, maxWidth: 160, objectFit: "contain", flexShrink: 0 }}
              />
              <Box sx={{ minWidth: 0, borderLeft: "1px solid #E5E5E5", pl: 1.5 }}>
                <Typography
                  variant="h6"
                  sx={{
                    fontSize: { xs: "0.92rem", sm: "1.02rem" },
                    fontWeight: 700,
                    lineHeight: 1.2,
                    color: "#18181B",
                    letterSpacing: "-0.02em",
                  }}
                  noWrap
                >
                  {brandTitle}
                </Typography>
                <Typography
                  variant="caption"
                  sx={{ color: "#C8102E", display: { xs: "none", sm: "block" }, fontWeight: 600 }}
                  noWrap
                >
                  {IIMTU_TAGLINE}
                </Typography>
              </Box>
            </Stack>
            <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexShrink: 0 }}>
              <UniversitySwitcher />
              <HeaderUserMenu />
            </Stack>
          </Box>
          <PortalNavigation items={navItems} label="Student portal navigation" />
        </Container>
      </Box>

      <Container key={pathname} className="emums-page-enter" component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 }, flexGrow: 1, width: "100%", minWidth: 0 }}>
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
