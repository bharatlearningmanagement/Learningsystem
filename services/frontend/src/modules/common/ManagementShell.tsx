import { Box, Button, Chip, Container, Stack, Typography } from "@mui/material";
import { Outlet, useNavigate } from "react-router-dom";
import { useAuthStore } from "../../shared/authStore";
import { logoutOnServer } from "../auth/authApi";
import PortalNavigation from "./PortalNavigation";
import { managementNavigation } from "./navigationItems";

export default function ManagementShell() {
  const role = useAuthStore((state) => state.role);
  const logout = useAuthStore((state) => state.logout);
  const navigate = useNavigate();
  const items = role ? managementNavigation(role) : [];

  const signOut = async () => {
    await logoutOnServer();
    logout();
    navigate("/login", { replace: true });
  };

  return <Box sx={{ minHeight: "100vh", display: "flex", flexDirection: "column", bgcolor: "background.default" }}>
    <Box component="header" sx={{
      position: "sticky", top: 0, zIndex: 1100, borderBottom: 1,
      borderColor: "rgba(255,255,255,.12)", bgcolor: "primary.dark", color: "common.white",
      boxShadow: "0 4px 18px rgba(23,54,83,.18)",
    }}>
      <Container maxWidth="lg" sx={{ py: 1.5, display: "flex", alignItems: "center",
        gap: { xs: 1, sm: 2 }, flexWrap: "wrap" }}>
        <Stack direction="row" spacing={1.25} sx={{ alignItems: "center", flexGrow: 1, minWidth: 0 }}>
          <Box sx={{ width: 34, height: 34, borderRadius: 2, display: "grid", placeItems: "center",
            bgcolor: "secondary.main", color: "white", fontWeight: 800, fontSize: 16 }}>E</Box>
          <Typography variant="h6" sx={{ fontSize: { xs: "1rem", sm: "1.25rem" } }}>
            Examination Management
          </Typography>
        </Stack>
        <Chip size="small" variant="outlined" label={role ?? "User"} sx={{
          display: { xs: "none", sm: "inline-flex" }, color: "white",
          borderColor: "rgba(255,255,255,.28)", bgcolor: "rgba(255,255,255,.08)",
        }} />
        <Button onClick={() => void signOut()} color="inherit"
          sx={{ "&:hover": { bgcolor: "rgba(255,255,255,.1)" } }}>Log out</Button>
      </Container>
      <PortalNavigation items={items} label="Management navigation" />
    </Box>
    <Box sx={{ flexGrow: 1, display: "flex", flexDirection: "column", minWidth: 0 }}>
      <Outlet />
    </Box>
  </Box>;
}
