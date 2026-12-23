import { Box, Button, Container, Typography } from "@mui/material";
import { useActiveUniversityBranding } from "../../shared/useActiveUniversityBranding";

export default function PortalFooter({ portalLabel }: { portalLabel: string }) {
  const activeUniversity = useActiveUniversityBranding();
  const brandTitle =
    activeUniversity?.branding.displayTitle ||
    activeUniversity?.name ||
    "Examination Management";
  const footerBg = activeUniversity?.branding.primaryColor ?? "primary.dark";

  return (
    <Box
      component="footer"
      sx={{
        mt: "auto",
        borderTop: 1,
        borderColor: "rgba(255,255,255,.14)",
        bgcolor: footerBg,
        color: "common.white",
      }}
    >
      <Container
        maxWidth="lg"
        sx={{
          py: 2,
          display: "flex",
          justifyContent: "space-between",
          alignItems: "center",
          gap: 1.5,
          flexWrap: "wrap",
        }}
      >
        <Typography variant="body2" sx={{ color: "rgba(255,255,255,.78)" }}>
          {brandTitle} · {portalLabel}
        </Typography>
        <Typography variant="caption" sx={{ color: "rgba(255,255,255,.6)" }}>
          © {new Date().getFullYear()} Multi-Tenant Examination Platform
        </Typography>
        <Button
          size="small"
          color="inherit"
          sx={{
            textTransform: "none",
            fontWeight: 600,
            borderRadius: 999,
            px: 1.5,
            "&:hover": { bgcolor: "rgba(255,255,255,.12)" },
          }}
          onClick={() => window.scrollTo({ top: 0, behavior: "smooth" })}
        >
          Back to top ↑
        </Button>
      </Container>
    </Box>
  );
}
