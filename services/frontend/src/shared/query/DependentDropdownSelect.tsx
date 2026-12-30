import { useEffect, useState } from "react";
import { MenuItem, TextField } from "@mui/material";
import { api } from "../api";
import type { DropdownSource } from "./types";

interface OptionItem {
  value: string;
  label: string;
}

export function DependentDropdownSelect({
  label,
  source,
  value,
  parentValue,
  onChange,
  size = "small",
  disabled = false,
  fullWidth = true,
}: {
  label: string;
  source: DropdownSource;
  value: string;
  parentValue?: string;
  onChange: (nextVal: string) => void;
  size?: "small" | "medium";
  disabled?: boolean;
  fullWidth?: boolean;
}) {
  const [options, setOptions] = useState<OptionItem[]>([]);
  const [loading, setLoading] = useState(false);

  const needsParent = Boolean(source.dependsOnField && source.filterParam);
  const blocked = needsParent && !parentValue;

  useEffect(() => {
    if (blocked) {
      setOptions([]);
      return;
    }
    let cancelled = false;
    setLoading(true);
    const params: Record<string, string | number> = { page: 0, size: 100 };
    if (source.filterParam && parentValue) {
      params[source.filterParam] = parentValue;
    }
    const endpoint = source.endpoint.startsWith("/api/")
      ? source.endpoint.slice(4)
      : source.endpoint;
    api
      .get(endpoint, { params })
      .then((res) => {
        if (cancelled) return;
        const raw = Array.isArray(res.data)
          ? res.data
          : Array.isArray(res.data?.content)
            ? res.data.content
            : [];
        const mapped: OptionItem[] = raw
          .map((item: any) => ({
            value: String(item?.[source.valueField] ?? ""),
            label: String(item?.[source.labelField] ?? item?.name ?? item?.code ?? item?.[source.valueField] ?? ""),
          }))
          .filter((o: OptionItem) => o.value.length > 0);
        setOptions(mapped);
        // Invalidate incompatible child selection cleanly
        if (value && !mapped.some((o) => o.value === value)) {
          onChange("");
        }
      })
      .catch(() => {
        if (!cancelled) setOptions([]);
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [source.endpoint, source.filterParam, source.valueField, source.labelField, parentValue, blocked]);

  return (
    <TextField
      select
      fullWidth={fullWidth}
      size={size}
      label={label}
      value={options.some((o) => o.value === value) ? value : ""}
      disabled={disabled || blocked || loading}
      onChange={(e) => onChange(e.target.value)}
      helperText={blocked ? `Select ${source.dependsOnField} first` : undefined}
    >
      <MenuItem value="">All</MenuItem>
      {options.length === 0 && !loading && !blocked && (
        <MenuItem value="" disabled>
          No options available
        </MenuItem>
      )}
      {options.map((opt) => (
        <MenuItem key={opt.value} value={opt.value}>
          {opt.label}
        </MenuItem>
      ))}
    </TextField>
  );
}
