import { Box, Container, Stack, Typography } from "@mui/material";
import { Outlet, useLocation } from "react-router-dom";
import { useAuthStore } from "../../shared/authStore";
import PortalNavigation from "./PortalNavigation";
import UniversitySwitcher from "./UniversitySwitcher";
import HeaderUserMenu from "./HeaderUserMenu";
import PortalFooter from "./PortalFooter";
import IimtuTopBar from "./IimtuTopBar";
import { managementNavigation } from "./navigationItems";
import { useActiveUniversityBranding } from "../../shared/useActiveUniversityBranding";
import { IIMTU_NAME, IIMTU_TAGLINE } from "../../shared/brandConfig";

export default function ManagementShell() {
  const { pathname } = useLocation();
  const role = useAuthStore((state) => state.role);
  const items = role ? managementNavigation(role) : [];
  useActiveUniversityBranding();
  const brandTitle = IIMTU_NAME;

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
        <IimtuTopBar navItems={items} />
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
          <PortalNavigation items={items} label="Management navigation" />
        </Container>
      </Box>

      <Box key={pathname} className="emums-page-enter" sx={{ flexGrow: 1, display: "flex", flexDirection: "column", minWidth: 0 }}>
        <Outlet />
      </Box>

      <PortalFooter portalLabel={role === "PROCTOR" || role === "INVIGILATOR" ? "Proctoring Portal" : "Management Portal"} />
    </Box>
  );
}
