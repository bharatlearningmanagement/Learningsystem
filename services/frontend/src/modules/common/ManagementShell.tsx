import { Box, Container, Stack, Typography } from "@mui/material";
import { Outlet } from "react-router-dom";
import { useAuthStore } from "../../shared/authStore";
import PortalNavigation from "./PortalNavigation";
import UniversitySwitcher from "./UniversitySwitcher";
import HeaderUserMenu from "./HeaderUserMenu";
import PortalFooter from "./PortalFooter";
import { managementNavigation } from "./navigationItems";
import { useActiveUniversityBranding } from "../../shared/useActiveUniversityBranding";

export default function ManagementShell() {
  const role = useAuthStore((state) => state.role);
  const items = role ? managementNavigation(role) : [];
  const activeUniversity = useActiveUniversityBranding();
  const headerBg = activeUniversity?.branding.primaryColor ?? "primary.dark";
  const brandTitle = activeUniversity?.branding.displayTitle || activeUniversity?.name || "Examination Management";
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
        <PortalNavigation items={items} label="Management navigation" />
      </Box>

      {bannerUrl && (
        <Box
          component="img"
          src={bannerUrl}
          alt={`${brandTitle} banner`}
          sx={{ width: "100%", maxHeight: 140, objectFit: "cover", display: "block", borderBottom: 1, borderColor: "divider" }}
        />
      )}

      <Box sx={{ flexGrow: 1, display: "flex", flexDirection: "column", minWidth: 0 }}>
        <Outlet />
      </Box>

      <PortalFooter portalLabel={role === "PROCTOR" || role === "INVIGILATOR" ? "Proctoring Portal" : "Management Portal"} />
    </Box>
  );
}
