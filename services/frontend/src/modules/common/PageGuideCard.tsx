import { Box, Chip, Tooltip, Typography } from "@mui/material";

export default function PageGuideCard({
  title,
  purpose,
  rules,
  approvers,
}: {
  title: string;
  purpose: string;
  rules?: string;
  approvers?: string;
}) {
  return (
    <Box sx={{ display: "flex", justifyContent: "flex-end", mt: -1.5, mb: -1 }}>
      <Tooltip
        arrow
        placement="bottom-end"
        slotProps={{
          tooltip: {
            sx: {
              maxWidth: 380,
              p: 1.5,
              bgcolor: "#0F172A",
              borderRadius: 2,
              boxShadow: "0 10px 28px rgba(15,23,42,.28)",
            },
          },
        }}
        title={
          <Box sx={{ display: "flex", flexDirection: "column", gap: 0.75 }}>
            <Typography variant="subtitle2" sx={{ fontWeight: 700, color: "#FFFFFF" }}>
              {title}
            </Typography>
            <Typography variant="caption" sx={{ color: "rgba(255,255,255,.88)", lineHeight: 1.45 }}>
              <strong>Purpose:</strong> {purpose}
            </Typography>
            {rules && (
              <Typography variant="caption" sx={{ color: "rgba(255,255,255,.82)", lineHeight: 1.45 }}>
                <strong>Key rule:</strong> {rules}
              </Typography>
            )}
            {approvers && (
              <Typography variant="caption" sx={{ color: "#7DD3FC", lineHeight: 1.45 }}>
                <strong>Authorised approvers:</strong> {approvers}
              </Typography>
            )}
          </Box>
        }
      >
        <Chip
          size="small"
          variant="outlined"
          color="primary"
          label="ⓘ Page Guide & Approvers"
          sx={{
            fontWeight: 600,
            fontSize: "0.75rem",
            cursor: "help",
            bgcolor: "#FFFFFF",
            borderColor: "divider",
            "&:hover": { bgcolor: "#F0F9FF", borderColor: "primary.main" },
          }}
        />
      </Tooltip>
    </Box>
  );
}
