import { Box, Container, Tab, Tabs } from "@mui/material";
import { Link as RouterLink, useLocation } from "react-router-dom";
import { selectedNavigationPath, type PortalNavigationItem } from "./navigationItems";

export default function PortalNavigation({ items, label }: {
  items: PortalNavigationItem[]; label: string;
}) {
  const { pathname } = useLocation();
  const current = selectedNavigationPath(items, pathname);

  return <Box component="nav" aria-label={label} sx={{ borderTop: 1, borderColor: "rgba(255,255,255,.1)" }}>
    <Container maxWidth="lg" sx={{ px: { xs: 0, sm: 2 } }}>
      <Tabs value={current} aria-label={label} sx={{
        minHeight: 46,
        "& .MuiTabs-list": { flexWrap: "wrap" },
        "& .MuiTab-root": {
          minHeight: 46, flexGrow: { xs: 1, sm: 0 }, color: "rgba(255,255,255,.82)",
          borderBottom: "3px solid transparent", opacity: 1,
          "&:hover": { bgcolor: "rgba(255,255,255,.08)", color: "white" },
          "&.Mui-focusVisible": { outline: "2px solid white", outlineOffset: -4 },
        },
        "& .MuiTab-root.Mui-selected": {
          color: "white", bgcolor: "rgba(255,255,255,.14)",
          borderBottomColor: "secondary.light", fontWeight: 700,
        },
        "& .MuiTabs-indicator": { display: "none" },
      }}>
        {items.map((item) => <Tab key={item.path} value={item.path} label={item.label}
          component={RouterLink} to={item.path} aria-current={current === item.path ? "page" : undefined} />)}
      </Tabs>
    </Container>
  </Box>;
}
