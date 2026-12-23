import { useEffect } from "react";
import { Box, FormControl, MenuItem, Select, Typography, type SelectChangeEvent } from "@mui/material";
import { api } from "../../shared/api";
import { useAuthStore } from "../../shared/authStore";
import { useTenantStore, type AssignedUniversity } from "../../shared/tenantStore";
import { isPlatformOrMultiUniversityRole } from "./navigationItems";

type SwitchResponse = {
  universityId: string | null;
  universityName: string | null;
  tenantKey: string | null;
  roles: string[];
  permissions: string[];
};

export default function UniversitySwitcher() {
  const role = useAuthStore((s) => s.role);
  const canSwitchUniversity = isPlatformOrMultiUniversityRole(role);

  const {
    activeUniversityId,
    activeUniversityName,
    assignedUniversities,
    setAssignedUniversities,
    setActiveContext,
  } = useTenantStore();

  useEffect(() => {
    let mounted = true;
    api
      .get<AssignedUniversity[]>("/v1/tenant/my-universities")
      .then((res) => {
        if (!mounted || !Array.isArray(res.data)) return;
        setAssignedUniversities(res.data);
        if (!activeUniversityId && res.data.length > 0) {
          const def = res.data.find((u) => u.isDefault) ?? res.data[0];
          void switchTo(def.universityId);
        }
      })
      .catch(() => {
        // Gracefully ignore when user has no tenant assignments yet
      });
    return () => {
      mounted = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const switchTo = async (universityId: string) => {
    try {
      const res = await api.post<SwitchResponse>("/v1/tenant/switch", { universityId });
      setActiveContext({
        universityId: res.data.universityId,
        universityName: res.data.universityName,
        tenantKey: res.data.tenantKey,
        roles: res.data.roles ?? [],
        permissions: res.data.permissions ?? [],
      });
    } catch {
      // Errors are surfaced by API interceptor
    }
  };

  const activeObj =
    assignedUniversities.find((u) => u.universityId === activeUniversityId) ??
    assignedUniversities[0];
  const displayName = activeObj
    ? `${activeObj.universityName} (${activeObj.universityCode})`
    : activeUniversityName;

  // Platform & Multi-University users get the interactive university switcher dropdown
  if (canSwitchUniversity) {
    if (assignedUniversities.length === 0) return null;

    const handleChange = (event: SelectChangeEvent<string>) => {
      void switchTo(event.target.value);
    };

    return (
      <FormControl size="small" sx={{ minWidth: 210 }}>
        <Select
          value={activeUniversityId ?? ""}
          onChange={handleChange}
          displayEmpty
          inputProps={{ "aria-label": "Active university switcher" }}
          sx={{
            color: "common.white",
            bgcolor: "rgba(255,255,255,0.12)",
            borderRadius: 2,
            fontSize: "0.85rem",
            fontWeight: 600,
            ".MuiOutlinedInput-notchedOutline": { borderColor: "rgba(255,255,255,0.3)" },
            "&:hover .MuiOutlinedInput-notchedOutline": { borderColor: "rgba(255,255,255,0.6)" },
            ".MuiSvgIcon-root": { color: "common.white" },
          }}
        >
          <MenuItem value="" disabled>Select university</MenuItem>
          {assignedUniversities.map((u) => (
            <MenuItem key={u.universityId} value={u.universityId}>
              {u.universityName} ({u.universityCode})
            </MenuItem>
          ))}
        </Select>
      </FormControl>
    );
  }

  // Single-university users see a highlighted read-only university name badge (no dropdown)
  if (!displayName) return null;

  return (
    <Box
      aria-label={`Active university: ${displayName}`}
      sx={{
        display: "inline-flex",
        alignItems: "center",
        gap: 0.75,
        px: 1.5,
        py: 0.6,
        borderRadius: 999,
        bgcolor: "rgba(255,255,255,0.14)",
        border: "1px solid rgba(255,255,255,0.28)",
        boxShadow: "0 2px 8px rgba(0,0,0,0.1)",
        maxWidth: { xs: 200, sm: 290 },
      }}
    >
      <Box component="span" aria-hidden sx={{ fontSize: "0.95rem", lineHeight: 1, flexShrink: 0 }}>
        🎓
      </Box>
      <Typography
        variant="body2"
        noWrap
        sx={{ fontWeight: 700, color: "#FFFFFF", fontSize: "0.82rem", letterSpacing: ".01em" }}
      >
        {displayName}
      </Typography>
    </Box>
  );
}
