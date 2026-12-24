import { useEffect } from "react";
import { FormControl, MenuItem, Select, type SelectChangeEvent } from "@mui/material";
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
        const stillValid = !!activeUniversityId && res.data.some((u) => u.universityId === activeUniversityId);
        if (!stillValid && res.data.length > 0) {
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

  // Single-university users already see their university branding on the left of the header
  return null;
}
