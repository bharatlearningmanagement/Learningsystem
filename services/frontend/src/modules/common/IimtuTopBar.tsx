import { useEffect, useState } from "react";
import {
  Box,
  Button,
  Chip,
  Container,
  Dialog,
  DialogContent,
  DialogTitle,
  IconButton,
  InputAdornment,
  List,
  ListItemButton,
  ListItemText,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { useNavigate } from "react-router-dom";
import type { PortalNavigationItem } from "./navigationItems";

const CIRCULARS = [
  { tag: "EXAMINATION 2026-27", text: "Live Online Proctoring & Admit Verification Active" },
  { tag: "NAAC 'A' GRADE", text: "IIMT University Meerut · UGC Approved Section 2(f) & 12B" },
  { tag: "ADMISSIONS STEPS 1–7", text: "Vendor, Team Leader, Consultant & Department Verification Open" },
  { tag: "WURI 2026 #1 INDIA", text: "Ranked #1 University in India & #4 Globally for Innovation" },
];

export default function IimtuTopBar({
  navItems,
}: {
  navItems: PortalNavigationItem[];
}) {
  const navigate = useNavigate();
  const [tickerIdx, setTickerIdx] = useState(0);
  const [searchOpen, setSearchOpen] = useState(false);
  const [query, setQuery] = useState("");

  useEffect(() => {
    const id = window.setInterval(() => {
      setTickerIdx((prev) => (prev + 1) % CIRCULARS.length);
    }, 5500);
    return () => window.clearInterval(id);
  }, []);

  const current = CIRCULARS[tickerIdx];
  const filteredNav = navItems.filter((item) =>
    item.label.toLowerCase().includes(query.trim().toLowerCase())
  );

  return (
    <>
      {/* Top IIMT University Announcements Bar (matching iimtu.edu.in) */}
      <Box
        sx={{
          background: "linear-gradient(90deg, #09090B 0%, #1C1013 50%, #09090B 100%)",
          color: "#FFFFFF",
          borderBottom: "1px solid rgba(255,255,255,0.08)",
        }}
      >
        <Container
          maxWidth="lg"
          sx={{
            py: 0.7,
            display: "flex",
            alignItems: "center",
            justifyContent: "space-between",
            gap: 1.5,
            flexWrap: "wrap",
          }}
        >
          <Stack direction="row" spacing={1} sx={{ alignItems: "center", minWidth: 0, flex: 1 }}>
            <IconButton
              size="small"
              aria-label="Previous announcement"
              onClick={() => setTickerIdx((prev) => (prev - 1 + CIRCULARS.length) % CIRCULARS.length)}
              sx={{ color: "rgba(255,255,255,0.75)", width: 24, height: 24, "&:hover": { color: "#FFFFFF", bgcolor: "rgba(255,255,255,0.1)" } }}
            >
              ‹
            </IconButton>
            <Box
              aria-hidden="true"
              className="iimtu-live-dot"
              sx={{ width: 6, height: 6, borderRadius: "50%", bgcolor: "#EF2E24", flexShrink: 0, boxShadow: "0 0 8px #EF2E24" }}
            />
            <Chip
              size="small"
              label={current.tag}
              sx={{
                height: 20,
                fontSize: "0.66rem",
                fontWeight: 800,
                letterSpacing: "0.04em",
                background: "linear-gradient(135deg, #C8102E 0%, #991B1B 100%)",
                color: "#FFFFFF",
                borderRadius: 999,
                flexShrink: 0,
              }}
            />
            <Typography
              key={current.text}
              variant="caption"
              className="emums-fade-in"
              sx={{ color: "rgba(255,255,255,0.92)", fontWeight: 500, fontSize: "0.75rem" }}
              noWrap
            >
              {current.text}
            </Typography>
            <IconButton
              size="small"
              aria-label="Next announcement"
              onClick={() => setTickerIdx((prev) => (prev + 1) % CIRCULARS.length)}
              sx={{ color: "rgba(255,255,255,0.75)", width: 24, height: 24, "&:hover": { color: "#FFFFFF", bgcolor: "rgba(255,255,255,0.1)" } }}
            >
              ›
            </IconButton>
          </Stack>

          <Stack direction="row" spacing={1.5} sx={{ alignItems: "center", flexShrink: 0 }}>
            <Typography
              variant="caption"
              sx={{ color: "#F4A22E", fontWeight: 600, display: { xs: "none", md: "inline" }, fontSize: "0.74rem" }}
            >
              Meerut Campus · +91 98974 74598
            </Typography>
            <Button
              size="small"
              onClick={() => setSearchOpen(true)}
              startIcon={
                <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                  <circle cx="11" cy="11" r="8" />
                  <path d="m21 21-4.3-4.3" />
                </svg>
              }
              sx={{
                minHeight: 26,
                px: 1.25,
                py: 0.2,
                fontSize: "0.72rem",
                fontWeight: 600,
                borderRadius: 999,
                color: "#FFFFFF",
                bgcolor: "rgba(255,255,255,0.10)",
                border: "1px solid rgba(255,255,255,0.18)",
                "&:hover": { bgcolor: "#C8102E", borderColor: "#C8102E" },
              }}
            >
              Quick Jump
            </Button>
          </Stack>
        </Container>
      </Box>

      {/* Interactive Quick Navigation Modal (inspired by iimtu.edu.in Search) */}
      <Dialog open={searchOpen} onClose={() => setSearchOpen(false)} fullWidth maxWidth="xs">
        <DialogTitle sx={{ pb: 1 }}>Quick Portal Navigation</DialogTitle>
        <DialogContent>
          <TextField
            autoFocus
            fullWidth
            size="small"
            placeholder="Search portal sections..."
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            sx={{ mb: 1.5, mt: 0.5 }}
            slotProps={{
              input: {
                startAdornment: (
                  <InputAdornment position="start" sx={{ color: "#71717A" }}>
                    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                      <circle cx="11" cy="11" r="8" />
                      <path d="m21 21-4.3-4.3" />
                    </svg>
                  </InputAdornment>
                ),
              },
            }}
          />
          <List dense disablePadding>
            {filteredNav.map((item) => (
              <ListItemButton
                key={item.path}
                onClick={() => {
                  setSearchOpen(false);
                  setQuery("");
                  navigate(item.path);
                }}
                sx={{
                  borderRadius: 2,
                  mb: 0.5,
                  "&:hover": { bgcolor: "#FEF2F2", color: "#C8102E" },
                }}
              >
                <ListItemText
                  primary={item.label}
                  secondary={item.group || "Portal Section"}
                  slotProps={{
                    primary: { sx: { fontWeight: 600, fontSize: "0.9rem" } },
                    secondary: { sx: { fontSize: "0.75rem" } },
                  }}
                />
              </ListItemButton>
            ))}
            {filteredNav.length === 0 && (
              <Typography variant="body2" color="text.secondary" sx={{ py: 2, textAlign: "center" }}>
                No matching sections found.
              </Typography>
            )}
          </List>
        </DialogContent>
      </Dialog>
    </>
  );
}
