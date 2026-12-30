import { Box, Button, Container, Divider, Link, Stack, Typography } from "@mui/material";
import { useNavigate } from "react-router-dom";
import { useAuthStore } from "../../shared/authStore";
import { IIMTU_NAME, IIMTU_TAGLINE } from "../../shared/brandConfig";
import { profilePathForRole } from "./navigationItems";
import { ROLE_HOME } from "../../shared/roles";

export default function PortalFooter({ portalLabel }: { portalLabel: string }) {
  const navigate = useNavigate();
  const role = useAuthStore((s) => s.role);
  const homePath = role ? ROLE_HOME[role] : "/";
  const profilePath = profilePathForRole(role);

  return (
    <Box
      component="footer"
      sx={{
        mt: "auto",
        bgcolor: "#111111",
        color: "#FFFFFF",
        borderTop: "3px solid #C8102E",
      }}
    >
      <Container maxWidth="lg" sx={{ py: { xs: 3, sm: 4 } }}>
        <Box
          sx={{
            display: "grid",
            gap: 3,
            gridTemplateColumns: { xs: "1fr", sm: "1.4fr 1fr 1fr" },
            alignItems: "start",
          }}
        >
          {/* Left: Official IIMT University Emblem & Identity */}
          <Stack spacing={1.25}>
            <Box
              component="img"
              src="/iimtu/footer-logo.png"
              alt={IIMTU_NAME}
              sx={{
                height: 44,
                width: "fit-content",
                objectFit: "contain",
                bgcolor: "#FFFFFF",
                px: 1.25,
                py: 0.5,
                borderRadius: 1.5,
              }}
            />
            <Typography variant="subtitle2" sx={{ color: "#FFFFFF", fontWeight: 700 }}>
              {IIMTU_NAME} · {portalLabel}
            </Typography>
            <Typography variant="caption" sx={{ color: "rgba(255,255,255,0.72)", lineHeight: 1.6 }}>
              {IIMTU_TAGLINE}. WURI 2026 #1 Ranked University in India for Innovation.
            </Typography>
          </Stack>

          {/* Center: Interactive Portal Links (matching iimtu.edu.in footer columns) */}
          <Box>
            <Typography
              variant="overline"
              sx={{ color: "#C8102E", fontWeight: 800, letterSpacing: "0.08em", display: "block", mb: 1 }}
            >
              Portal Links
            </Typography>
            <Stack spacing={0.75} sx={{ alignItems: "flex-start" }}>
              <Button
                size="small"
                onClick={() => navigate(homePath)}
                sx={{ p: 0, minHeight: 26, color: "rgba(255,255,255,0.84)", fontWeight: 500, "&:hover": { color: "#F4A22E", bgcolor: "transparent" } }}
              >
                Portal Workspace
              </Button>
              <Button
                size="small"
                onClick={() => navigate(profilePath)}
                sx={{ p: 0, minHeight: 26, color: "rgba(255,255,255,0.84)", fontWeight: 500, "&:hover": { color: "#F4A22E", bgcolor: "transparent" } }}
              >
                My Profile
              </Button>
              <Link
                href="https://iimtu.edu.in/"
                target="_blank"
                rel="noopener noreferrer"
                underline="hover"
                sx={{ fontSize: "0.82rem", color: "rgba(255,255,255,0.84)", "&:hover": { color: "#F4A22E" } }}
              >
                IIMT University Official Website ↗
              </Link>
              <Link
                href="https://student.onlineiimtu.in/login"
                target="_blank"
                rel="noopener noreferrer"
                underline="hover"
                sx={{ fontSize: "0.82rem", color: "rgba(255,255,255,0.84)", "&:hover": { color: "#F4A22E" } }}
              >
                IIMT C.D.O.E. Student Portal ↗
              </Link>
            </Stack>
          </Box>

          {/* Right: Meerut Campus Address & Contact */}
          <Box>
            <Typography
              variant="overline"
              sx={{ color: "#C8102E", fontWeight: 800, letterSpacing: "0.08em", display: "block", mb: 1 }}
            >
              Campus &amp; Support
            </Typography>
            <Typography variant="caption" sx={{ color: "rgba(255,255,255,0.82)", display: "block", lineHeight: 1.6 }}>
              &ldquo;O&rdquo; Pocket, Ganga Nagar Colony, Mawana Road, Meerut, Uttar Pradesh — 250001
            </Typography>
            <Typography variant="caption" sx={{ color: "#F4A22E", fontWeight: 700, display: "block", mt: 0.75 }}>
              Helpline: +91 98974 74598
            </Typography>
          </Box>
        </Box>

        <Divider sx={{ borderColor: "rgba(255,255,255,0.12)", my: 2.5 }} />

        <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: "center", justifyContent: "space-between" }}>
          <Typography variant="caption" sx={{ color: "rgba(255,255,255,0.65)" }}>
            © {new Date().getFullYear()} {IIMTU_NAME}. All rights reserved.
          </Typography>
          <Button
            size="small"
            variant="outlined"
            sx={{
              textTransform: "none",
              fontWeight: 600,
              borderRadius: 999,
              px: 1.75,
              minHeight: 32,
              borderColor: "rgba(255,255,255,0.28)",
              color: "#FFFFFF",
              "&:hover": { borderColor: "#F4A22E", color: "#F4A22E", bgcolor: "rgba(244,162,46,0.08)" },
            }}
            onClick={() => window.scrollTo({ top: 0, behavior: "smooth" })}
          >
            Back to top ↑
          </Button>
        </Stack>
      </Container>
    </Box>
  );
}
