import { useEffect, useState } from "react";
import {
  Avatar,
  Box,
  Button,
  Chip,
  Divider,
  ListItemIcon,
  ListItemText,
  Menu,
  MenuItem,
  Stack,
  Typography,
} from "@mui/material";
import { useNavigate } from "react-router-dom";
import { api } from "../../shared/api";
import { useAuthStore } from "../../shared/authStore";
import { useTenantStore } from "../../shared/tenantStore";
import { logoutOnServer } from "../auth/authApi";
import { profilePathForRole } from "./navigationItems";

type MeResponse = {
  id: string;
  fullName?: string;
  email?: string;
  role?: string;
};

function initialsOf(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return "U";
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
}

export default function HeaderUserMenu() {
  const role = useAuthStore((s) => s.role);
  const logout = useAuthStore((s) => s.logout);
  const clearTenant = useTenantStore((s) => s.clearTenant);
  const navigate = useNavigate();

  const [me, setMe] = useState<MeResponse | null>(null);
  const [anchorEl, setAnchorEl] = useState<HTMLElement | null>(null);

  useEffect(() => {
    let mounted = true;
    api
      .get<MeResponse>("/auth/me")
      .then((res) => {
        if (mounted && res.data) setMe(res.data);
      })
      .catch(() => {
        // Fallback gracefully to role chip if /auth/me fails
      });
    return () => {
      mounted = false;
    };
  }, []);

  const displayName = me?.fullName?.trim() || me?.email?.split("@")[0] || role || "User";
  const email = me?.email || "";
  const open = Boolean(anchorEl);

  const handleProfile = () => {
    setAnchorEl(null);
    navigate(profilePathForRole(role));
  };

  const handleLogout = async () => {
    setAnchorEl(null);
    await logoutOnServer();
    clearTenant();
    logout();
    navigate("/login", { replace: true });
  };

  return (
    <Box>
      <Button
        color="inherit"
        aria-haspopup="menu"
        aria-expanded={open ? "true" : undefined}
        onClick={(e) => setAnchorEl(e.currentTarget)}
        endIcon={<Box component="span" sx={{ fontSize: "0.7rem", lineHeight: 1, opacity: 0.85 }}>▾</Box>}
        sx={{
          textTransform: "none",
          borderRadius: 999,
          pl: 0.75,
          pr: 1.25,
          py: 0.45,
          bgcolor: "rgba(255,255,255,.1)",
          border: "1px solid rgba(255,255,255,.22)",
          "&:hover": { bgcolor: "rgba(255,255,255,.18)" },
        }}
      >
        <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
          <Avatar
            sx={{
              width: 28,
              height: 28,
              fontSize: "0.72rem",
              fontWeight: 800,
              bgcolor: "secondary.main",
              color: "#FFFFFF",
            }}
          >
            {initialsOf(displayName)}
          </Avatar>
          <Box sx={{ textAlign: "left", display: { xs: "none", sm: "block" }, maxWidth: 160 }}>
            <Typography
              variant="body2"
              noWrap
              sx={{ fontWeight: 700, fontSize: "0.82rem", lineHeight: 1.15, color: "#FFFFFF" }}
            >
              {displayName}
            </Typography>
            <Typography
              variant="caption"
              noWrap
              sx={{ fontSize: "0.66rem", lineHeight: 1.1, color: "rgba(255,255,255,.78)", display: "block" }}
            >
              {role ?? "USER"}
            </Typography>
          </Box>
        </Stack>
      </Button>

      <Menu
        anchorEl={anchorEl}
        open={open}
        onClose={() => setAnchorEl(null)}
        anchorOrigin={{ vertical: "bottom", horizontal: "right" }}
        transformOrigin={{ vertical: "top", horizontal: "right" }}
        slotProps={{
          paper: {
            sx: {
              mt: 1,
              minWidth: 250,
              borderRadius: 2.5,
              border: 1,
              borderColor: "divider",
              boxShadow: "0 14px 36px rgba(15,23,42,.18)",
            },
          },
        }}
      >
        <Box sx={{ px: 2, py: 1.5 }}>
          <Typography variant="subtitle2" sx={{ fontWeight: 700 }} noWrap>
            {displayName}
          </Typography>
          {email && (
            <Typography variant="caption" color="text.secondary" sx={{ display: "block" }} noWrap>
              {email}
            </Typography>
          )}
          <Chip
            size="small"
            label={role ?? "USER"}
            color="primary"
            variant="outlined"
            sx={{ mt: 0.75, height: 20, fontSize: "0.68rem", fontWeight: 700 }}
          />
        </Box>
        <Divider />
        <MenuItem onClick={handleProfile} sx={{ py: 1.1 }}>
          <ListItemIcon sx={{ minWidth: 30, fontSize: "1rem" }}>
            <Box component="span" aria-hidden>👤</Box>
          </ListItemIcon>
          <ListItemText primary="My Profile" />
        </MenuItem>
        <MenuItem onClick={() => void handleLogout()} sx={{ py: 1.1, color: "error.main" }}>
          <ListItemIcon sx={{ minWidth: 30, fontSize: "1rem", color: "error.main" }}>
            <Box component="span" aria-hidden>↪</Box>
          </ListItemIcon>
          <ListItemText primary="Log out" />
        </MenuItem>
      </Menu>
    </Box>
  );
}
