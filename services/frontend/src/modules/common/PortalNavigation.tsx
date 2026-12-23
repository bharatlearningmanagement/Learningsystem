import { useMemo, useState } from "react";
import { Box, Button, Container, Menu, MenuItem, Stack } from "@mui/material";
import { Link as RouterLink, useLocation, useNavigate } from "react-router-dom";
import { selectedNavigationPath, type PortalNavigationItem } from "./navigationItems";

type NavEntry =
  | { kind: "item"; item: PortalNavigationItem }
  | { kind: "group"; name: string; items: PortalNavigationItem[] };

export default function PortalNavigation({
  items,
  label,
}: {
  items: PortalNavigationItem[];
  label: string;
}) {
  const { pathname } = useLocation();
  const navigate = useNavigate();
  const current = selectedNavigationPath(items, pathname);
  const [openGroup, setOpenGroup] = useState<{ name: string; anchor: HTMLElement } | null>(null);

  const entries = useMemo<NavEntry[]>(() => {
    const out: NavEntry[] = [];
    const groupMap = new Map<string, PortalNavigationItem[]>();
    for (const item of items) {
      if (!item.group) {
        out.push({ kind: "item", item });
      } else {
        let arr = groupMap.get(item.group);
        if (!arr) {
          arr = [];
          groupMap.set(item.group, arr);
          out.push({ kind: "group", name: item.group, items: arr });
        }
        arr.push(item);
      }
    }
    return out;
  }, [items]);

  const pillSx = (active: boolean) => ({
    minHeight: 36,
    px: 1.75,
    py: 0.5,
    borderRadius: 999,
    fontSize: "0.85rem",
    fontWeight: active ? 700 : 550,
    textTransform: "none" as const,
    whiteSpace: "nowrap" as const,
    color: active ? "#173653" : "rgba(255,255,255,.88)",
    bgcolor: active ? "#FFFFFF" : "transparent",
    boxShadow: active ? "0 2px 10px rgba(0,0,0,.16)" : "none",
    transition: "background-color .18s ease, color .18s ease",
    "&:hover": {
      bgcolor: active ? "#F8FAFC" : "rgba(255,255,255,.14)",
      color: active ? "#173653" : "#FFFFFF",
    },
  });

  return (
    <Box
      component="nav"
      aria-label={label}
      sx={{
        borderTop: 1,
        borderColor: "rgba(255,255,255,.12)",
        bgcolor: "rgba(0,0,0,.09)",
      }}
    >
      <Container maxWidth="lg" sx={{ px: { xs: 1.5, sm: 2 } }}>
        <Stack
          direction="row"
          spacing={0.75}
          sx={{
            minHeight: 48,
            py: 0.75,
            alignItems: "center",
            overflowX: "auto",
            scrollbarWidth: "none",
            "&::-webkit-scrollbar": { display: "none" },
          }}
        >
          {entries.map((entry) => {
            if (entry.kind === "item") {
              const active = current === entry.item.path;
              return (
                <Button
                  key={entry.item.path}
                  component={RouterLink}
                  to={entry.item.path}
                  aria-current={active ? "page" : undefined}
                  sx={pillSx(active)}
                >
                  {entry.item.label}
                </Button>
              );
            }

            if (entry.items.length === 1) {
              const single = entry.items[0];
              const active = current === single.path;
              return (
                <Button
                  key={single.path}
                  component={RouterLink}
                  to={single.path}
                  aria-current={active ? "page" : undefined}
                  sx={pillSx(active)}
                >
                  {single.label}
                </Button>
              );
            }

            const groupActive = entry.items.some((i) => i.path === current);
            const isOpen = openGroup?.name === entry.name;
            return (
              <Box key={entry.name}>
                <Button
                  aria-haspopup="menu"
                  aria-expanded={isOpen ? "true" : undefined}
                  endIcon={<Box component="span" sx={{ fontSize: "0.7rem", lineHeight: 1, opacity: 0.85 }}>▾</Box>}
                  onClick={(e) => setOpenGroup({ name: entry.name, anchor: e.currentTarget })}
                  sx={pillSx(groupActive)}
                >
                  {entry.name}
                </Button>
                <Menu
                  anchorEl={isOpen ? openGroup.anchor : null}
                  open={isOpen}
                  onClose={() => setOpenGroup(null)}
                  slotProps={{
                    paper: {
                      sx: {
                        mt: 0.75,
                        minWidth: 210,
                        borderRadius: 2.5,
                        border: 1,
                        borderColor: "divider",
                        boxShadow: "0 12px 30px rgba(15,23,42,.16)",
                      },
                    },
                  }}
                >
                  {entry.items.map((sub) => {
                    const selected = current === sub.path;
                    return (
                      <MenuItem
                        key={sub.path}
                        selected={selected}
                        onClick={() => {
                          setOpenGroup(null);
                          navigate(sub.path);
                        }}
                        sx={{
                          fontSize: "0.875rem",
                          fontWeight: selected ? 700 : 500,
                          py: 1,
                          px: 2,
                        }}
                      >
                        {sub.label}
                      </MenuItem>
                    );
                  })}
                </Menu>
              </Box>
            );
          })}
        </Stack>
      </Container>
    </Box>
  );
}
