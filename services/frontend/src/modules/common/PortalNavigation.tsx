import { useMemo, useState } from "react";
import { Box, Button, Menu, MenuItem, Stack } from "@mui/material";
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
    minHeight: 34,
    px: 1.75,
    py: 0.45,
    borderRadius: 999,
    fontSize: "0.83rem",
    fontWeight: active ? 600 : 500,
    textTransform: "none" as const,
    whiteSpace: "nowrap" as const,
    color: active ? "#FFFFFF" : "#3F3F46",
    bgcolor: active ? "#C8102E" : "transparent",
    boxShadow: active ? "0 3px 10px rgba(200,16,46,.24)" : "none",
    transition: "transform 150ms ease, background-color 180ms ease, color 180ms ease, box-shadow 180ms ease",
    "&:active": { transform: "scale(0.97)" },
    "&:hover": {
      bgcolor: active ? "#991B1B" : "#FEF2F2",
      color: active ? "#FFFFFF" : "#C8102E",
    },
    "&:focus-visible": {
      outline: "2px solid #C8102E",
      outlineOffset: 2,
    },
    "@media (prefers-reduced-motion: reduce)": { transition: "none", "&:active": { transform: "none" } },
  });

  return (
    <Box
      component="nav"
      aria-label={label}
      sx={{
        borderTop: "1px solid #F0EEEE",
      }}
    >
      <Stack
        direction="row"
        spacing={0.5}
        sx={{
          minHeight: 46,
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
                      minWidth: 215,
                      borderRadius: 3,
                      border: "1px solid #EAEAEF",
                      boxShadow: "0 16px 36px rgba(10,10,12,.12)",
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
    </Box>
  );
}
