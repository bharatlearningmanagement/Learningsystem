import { useMemo, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Checkbox,
  Chip,
  Collapse,
  Dialog,
  DialogContent,
  DialogTitle,
  Divider,
  FormControlLabel,
  InputAdornment,
  Menu,
  MenuItem,
  Paper,
  Stack,
  TextField,
  Tooltip,
  Typography,
} from "@mui/material";
import { DependentDropdownSelect } from "./DependentDropdownSelect";
import {
  DATE_PRESET_LABELS,
  OPERATOR_LABELS,
  type DateRangeCondition,
  type DateRangePreset,
  type ExportFormat,
  type ExportScope,
  type FieldMetadata,
  type FilterCondition,
  type FilterOperator,
  type LogicalOperator,
  type ResolvedFilterMetadataResponse,
  type SavedFilterPresetView,
  type SortCondition,
} from "./types";

export interface UnifiedFilterToolbarProps {
  metadata: ResolvedFilterMetadataResponse | null;
  searchInput: string;
  onSearchInputChange: (value: string) => void;
  onSearchSubmit: (value?: string) => void;
  filters: FilterCondition[];
  combinator: LogicalOperator;
  onApplyFilters: (filters: FilterCondition[], combinator?: LogicalOperator) => void;
  dateRange: DateRangeCondition | null;
  onApplyDateRange: (range: DateRangeCondition | null) => void;
  sort: SortCondition[];
  onApplySort: (field: string, direction: "ASC" | "DESC") => void;
  totalElements: number;
  selectedCount: number;
  loading: boolean;
  exporting: boolean;
  error?: string;
  notice?: string;
  onDismissError?: () => void;
  onDismissNotice?: () => void;
  onClearAll: () => void;
  onRefresh: () => void;
  presets: SavedFilterPresetView[];
  activePresetId: string | null;
  onApplyPreset: (preset: SavedFilterPresetView) => void;
  onSavePreset: (name: string, isDefault: boolean, isShared: boolean) => Promise<unknown>;
  onDeletePreset: (presetId: string) => Promise<unknown>;
  onSetDefaultPreset: (presetId: string) => Promise<unknown>;
  onExport: (params: { format: ExportFormat; scope: ExportScope; columns?: string[]; async?: boolean }) => Promise<unknown>;
  /** Optional extra domain-specific quick controls (e.g., Pending My Action toggle). */
  leadingActions?: React.ReactNode;
  placeholder?: string;
}

export function UnifiedFilterToolbar(props: UnifiedFilterToolbarProps) {
  const {
    metadata,
    searchInput,
    onSearchInputChange,
    onSearchSubmit,
    filters,
    combinator,
    onApplyFilters,
    dateRange,
    onApplyDateRange,
    sort,
    onApplySort,
    totalElements,
    selectedCount,
    loading,
    exporting,
    error,
    notice,
    onDismissError,
    onDismissNotice,
    onClearAll,
    onRefresh,
    presets,
    activePresetId,
    onApplyPreset,
    onSavePreset,
    onDeletePreset,
    onSetDefaultPreset,
    onExport,
    leadingActions,
    placeholder,
  } = props;

  const filterableFields = useMemo(
    () => (metadata?.fields ?? []).filter((f) => f.filterable),
    [metadata],
  );
  const dateFields = useMemo(
    () => (metadata?.fields ?? []).filter((f) => f.dateRangeSupported),
    [metadata],
  );
  const sortableFields = useMemo(
    () => (metadata?.fields ?? []).filter((f) => f.sortable),
    [metadata],
  );
  const exportableFields = useMemo(
    () => (metadata?.fields ?? []).filter((f) => f.exportable),
    [metadata],
  );

  // Panel & menu states
  const [controlsOpen, setControlsOpen] = useState(false);
  const [advancedOpen, setAdvancedOpen] = useState(false);
  const [draftFilters, setDraftFilters] = useState<FilterCondition[]>([]);
  const [draftCombinator, setDraftCombinator] = useState<LogicalOperator>(combinator);

  const [dateAnchor, setDateAnchor] = useState<null | HTMLElement>(null);
  const [draftDateField, setDraftDateField] = useState("");
  const [draftPreset, setDraftPreset] = useState<DateRangePreset>("LAST_30_DAYS");
  const [draftFrom, setDraftFrom] = useState("");
  const [draftTo, setDraftTo] = useState("");

  const [savedAnchor, setSavedAnchor] = useState<null | HTMLElement>(null);
  const [saveDialogOpen, setSaveDialogOpen] = useState(false);
  const [presetName, setPresetName] = useState("");
  const [presetDefault, setPresetDefault] = useState(false);
  const [presetShared, setPresetShared] = useState(false);

  const [exportAnchor, setExportAnchor] = useState<null | HTMLElement>(null);
  const [exportFormat, setExportFormat] = useState<ExportFormat>("XLSX");
  const [exportScope, setExportScope] = useState<ExportScope>("ALL_FILTERED");
  const [selectedCols, setSelectedCols] = useState<string[]>([]);
  const [colPickerOpen, setColPickerOpen] = useState(false);

  const openAdvanced = () => {
    if (!advancedOpen) {
      setDraftFilters(
        filters.length > 0
          ? filters.map((f) => ({ ...f }))
          : filterableFields[0]
            ? [{ field: filterableFields[0].field, operator: filterableFields[0].operators[0] ?? "EQUALS", value: "" }]
            : [],
      );
      setDraftCombinator(combinator);
    }
    setAdvancedOpen((v) => !v);
  };

  const openDateMenu = (e: React.MouseEvent<HTMLElement>) => {
    setDraftDateField(dateRange?.field || dateFields[0]?.field || "");
    setDraftPreset(dateRange?.preset || "CUSTOM");
    setDraftFrom(dateRange?.from || "");
    setDraftTo(dateRange?.to || "");
    setDateAnchor(e.currentTarget);
  };

  const openExportMenu = (e: React.MouseEvent<HTMLElement>) => {
    const allowed = metadata?.allowedExportFormats ?? ["CSV", "XLSX", "PDF"];
    if (!allowed.includes(exportFormat)) {
      setExportFormat(allowed[0] ?? "CSV");
    }
    if (selectedCols.length === 0 && metadata?.defaultExportColumns) {
      setSelectedCols(metadata.defaultExportColumns);
    }
    setExportAnchor(e.currentTarget);
  };

  const fieldMap = useMemo(
    () => new Map((metadata?.fields ?? []).map((f) => [f.field, f])),
    [metadata],
  );

  const hasActiveConditions = Boolean(
    searchInput.trim() || filters.length > 0 || dateRange,
  );

  const activeSort = sort[0] ?? {
    field: metadata?.defaultSortField ?? "",
    direction: metadata?.defaultSortDirection ?? "DESC",
  };

  const handleApplyDraftDate = () => {
    if (!draftDateField) return;
    if (draftPreset === "CUSTOM" && !draftFrom && !draftTo) {
      onApplyDateRange(null);
    } else {
      onApplyDateRange({
        field: draftDateField,
        preset: draftPreset,
        from: draftPreset === "CUSTOM" && draftFrom ? draftFrom : undefined,
        to: draftPreset === "CUSTOM" && draftTo ? draftTo : undefined,
        timezone: metadata?.defaultTimezone ?? "Asia/Kolkata",
      });
    }
    setDateAnchor(null);
  };

  const handleAddCondition = () => {
    const first = filterableFields[0];
    if (!first) return;
    setDraftFilters((prev) => [
      ...prev,
      { field: first.field, operator: first.operators[0] ?? "EQUALS", value: "" },
    ]);
  };

  const handleDraftFieldChange = (idx: number, fieldName: string) => {
    const fm = fieldMap.get(fieldName);
    setDraftFilters((prev) =>
      prev.map((row, i) =>
        i === idx
          ? { field: fieldName, operator: fm?.operators[0] ?? "EQUALS", value: "", valueTo: undefined }
          : row,
      ),
    );
  };

  const handleApplyDraftFilters = () => {
    const cleaned = draftFilters.filter((f) => {
      if (!f.field || !f.operator) return false;
      if (["IS_EMPTY", "IS_NOT_EMPTY", "TRUE", "FALSE", "IS_TRUE", "IS_FALSE"].includes(f.operator)) return true;
      return f.value !== undefined && f.value !== null && String(f.value).trim() !== "";
    });
    onApplyFilters(cleaned, draftCombinator);
    setAdvancedOpen(false);
  };

  const getParentValue = (fieldMeta: FieldMetadata | undefined): string => {
    const dep = fieldMeta?.dropdownSource?.dependsOnField;
    if (!dep) return "";
    const draftHit = draftFilters.find((f) => f.field === dep)?.value;
    if (draftHit) return String(draftHit);
    const activeHit = filters.find((f) => f.field === dep)?.value;
    return activeHit ? String(activeHit) : "";
  };

  const handleSavePresetSubmit = async () => {
    if (!presetName.trim()) return;
    await onSavePreset(presetName.trim(), presetDefault, presetShared);
    setPresetName("");
    setPresetDefault(false);
    setPresetShared(false);
    setSaveDialogOpen(false);
  };

  const handleRunExport = async () => {
    setExportAnchor(null);
    await onExport({
      format: exportFormat,
      scope: exportScope,
      columns: selectedCols.length > 0 ? selectedCols : undefined,
    });
  };

  const activePreset = presets.find((p) => p.id === activePresetId);

  return (
    <Paper
      variant="outlined"
      sx={{
        p: { xs: 1.75, sm: 2.25 },
        borderRadius: 3,
        bgcolor: "#FAFAFA",
        borderColor: "#E5E7EB",
      }}
    >
      <Stack spacing={1.5}>
        {/* Primary Row: Full-width Master Search + Export aligned on the right */}
        <Stack
          direction={{ xs: "column", sm: "row" }}
          spacing={1.25}
          sx={{ alignItems: { sm: "center" }, width: "100%" }}
        >
          <TextField
            size="small"
            fullWidth
            value={searchInput}
            placeholder={placeholder ?? `Search ${metadata?.title ?? "records"}...`}
            onChange={(e) => onSearchInputChange(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === "Enter") onSearchSubmit();
            }}
            sx={{ flexGrow: 1, minWidth: 0, bgcolor: "#FFFFFF", borderRadius: 1 }}
            slotProps={{
              input: {
                startAdornment: (
                  <InputAdornment position="start">
                    <Box component="span" sx={{ color: "text.secondary", fontSize: 15 }}>⌕</Box>
                  </InputAdornment>
                ),
                endAdornment: searchInput ? (
                  <InputAdornment position="end">
                    <Button
                      size="small"
                      sx={{ minWidth: 0, px: 0.75, color: "text.secondary" }}
                      onClick={() => onSearchSubmit("")}
                      aria-label="Clear search"
                    >
                      ✕
                    </Button>
                  </InputAdornment>
                ) : undefined,
              },
            }}
          />

          {exportableFields.length > 0 && (
            <Button
              size="small"
              variant="contained"
              color="primary"
              disabled={exporting}
              onClick={openExportMenu}
              sx={{
                whiteSpace: "nowrap",
                flexShrink: 0,
                height: 40,
                px: 2.5,
                fontWeight: 700,
              }}
            >
              {exporting ? "Exporting…" : "Export ▾"}
            </Button>
          )}
        </Stack>

        {/* Secondary Compact Row: Active Count + Chips on Left, Advanced Search Link on Right */}
        <Stack
          direction={{ xs: "column", sm: "row" }}
          spacing={1}
          useFlexGap
          sx={{ alignItems: { sm: "center" }, justifyContent: "space-between", flexWrap: "wrap" }}
        >
          <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap", alignItems: "center" }}>
            <Chip
              size="small"
              label={`${totalElements} matching record${totalElements === 1 ? "" : "s"}`}
              sx={{ bgcolor: "#FEF2F2", color: "#991B1B", fontWeight: 700, border: "1px solid #FECACA" }}
            />
            {selectedCount > 0 && (
              <Chip
                size="small"
                color="secondary"
                label={`${selectedCount} selected`}
              />
            )}
            {searchInput.trim() && (
              <Chip
                size="small"
                variant="outlined"
                label={`Search: "${searchInput.trim()}"`}
                onDelete={() => onSearchSubmit("")}
              />
            )}
          </Stack>

          <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexShrink: 0 }}>
            {hasActiveConditions && (
              <Button
                size="small"
                variant="text"
                color="inherit"
                onClick={onClearAll}
                sx={{ minWidth: 0, px: 1, fontSize: 12.5, color: "text.secondary" }}
              >
                Clear All
              </Button>
            )}
            <Button
              size="small"
              variant="text"
              color="primary"
              onClick={() => setControlsOpen((v) => !v)}
              sx={{
                fontWeight: 700,
                fontSize: 13,
                px: 1,
                textTransform: "none",
                whiteSpace: "nowrap",
              }}
            >
              {controlsOpen ? "Hide Advanced Search ▴" : `Advanced Search & Filters${filters.length + (dateRange ? 1 : 0) > 0 ? ` (${filters.length + (dateRange ? 1 : 0)})` : ""} ▾`}
            </Button>
          </Stack>
        </Stack>

        {/* Collapsible Advanced Search & All Other Filters Panel (opens on click) */}
        <Collapse in={controlsOpen}>
          <Paper
            variant="outlined"
            sx={{
              p: { xs: 1.5, sm: 2 },
              borderRadius: 2,
              bgcolor: "#FFFFFF",
              borderColor: "#E5E7EB",
            }}
          >
            <Stack
              direction="row"
              spacing={1.25}
              useFlexGap
              sx={{ flexWrap: "wrap", alignItems: "center" }}
            >
              {leadingActions}

              <Button
                size="small"
                variant={filters.length > 0 || advancedOpen ? "contained" : "outlined"}
                color={filters.length > 0 ? "primary" : "inherit"}
                onClick={openAdvanced}
                sx={{
                  bgcolor: filters.length > 0 || advancedOpen ? undefined : "#FFFFFF",
                  borderColor: filters.length > 0 ? undefined : "#D1D5DB",
                  whiteSpace: "nowrap",
                }}
              >
                Filters{filters.length > 0 ? ` (${filters.length})` : ""}
              </Button>

              {dateFields.length > 0 && (
                <Button
                  size="small"
                  variant={dateRange ? "contained" : "outlined"}
                  color={dateRange ? "primary" : "inherit"}
                  onClick={openDateMenu}
                  sx={{
                    bgcolor: dateRange ? undefined : "#FFFFFF",
                    borderColor: dateRange ? undefined : "#D1D5DB",
                    whiteSpace: "nowrap",
                  }}
                >
                  {dateRange
                    ? `Date: ${dateRange.preset && dateRange.preset !== "CUSTOM" ? DATE_PRESET_LABELS[dateRange.preset] : `${dateRange.from ?? "…"} → ${dateRange.to ?? "…"}`}`
                    : "Date Range"}
                </Button>
              )}

              {sortableFields.length > 0 && (
                <TextField
                  select
                  size="small"
                  label="Sort"
                  value={activeSort.field || ""}
                  onChange={(e) => onApplySort(e.target.value, activeSort.direction)}
                  sx={{ minWidth: 160, bgcolor: "#FFFFFF" }}
                >
                  {sortableFields.map((sf) => (
                    <MenuItem key={sf.field} value={sf.field}>
                      {sf.label}
                    </MenuItem>
                  ))}
                </TextField>
              )}
              {sortableFields.length > 0 && activeSort.field && (
                <Tooltip title={`Toggle sort order (${activeSort.direction})`}>
                  <Button
                    size="small"
                    variant="outlined"
                    color="inherit"
                    onClick={() => onApplySort(activeSort.field, activeSort.direction === "ASC" ? "DESC" : "ASC")}
                    sx={{ minWidth: 40, px: 1, bgcolor: "#FFFFFF", borderColor: "#D1D5DB" }}
                  >
                    {activeSort.direction === "ASC" ? "↑" : "↓"}
                  </Button>
                </Tooltip>
              )}

              <Button
                size="small"
                variant={activePreset ? "contained" : "outlined"}
                color="inherit"
                onClick={(e) => setSavedAnchor(e.currentTarget)}
                sx={{
                  bgcolor: activePreset ? "#18181B" : "#FFFFFF",
                  color: activePreset ? "#FFFFFF" : undefined,
                  borderColor: activePreset ? "#18181B" : "#D1D5DB",
                  whiteSpace: "nowrap",
                }}
              >
                Saved ({presets.length})
              </Button>

              <Button
                size="small"
                variant="text"
                color="inherit"
                disabled={!hasActiveConditions && selectedCount === 0}
                onClick={onClearAll}
                sx={{ whiteSpace: "nowrap" }}
              >
                Clear All
              </Button>

              <Button
                size="small"
                variant="outlined"
                color="inherit"
                disabled={loading}
                onClick={onRefresh}
                sx={{ bgcolor: "#FFFFFF", borderColor: "#D1D5DB", whiteSpace: "nowrap" }}
              >
                ↻ Refresh
              </Button>
            </Stack>
          </Paper>
        </Collapse>

        {/* Active Field/Date Filter Chips (when any are applied) */}
        {(filters.length > 0 || Boolean(dateRange) || Boolean(activePreset)) && (
        <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap", alignItems: "center" }}>
          {filters.map((f, idx) => {
            const fm = fieldMap.get(f.field);
            const valLabel =
              f.operator === "BETWEEN"
                ? `${f.value ?? ""} → ${f.valueTo ?? ""}`
                : ["IS_EMPTY", "IS_NOT_EMPTY", "TRUE", "FALSE", "IS_TRUE", "IS_FALSE"].includes(f.operator)
                  ? ""
                  : String(f.value ?? "");
            return (
              <Chip
                key={`${f.field}-${idx}`}
                size="small"
                variant="outlined"
                label={`${fm?.label ?? f.field} ${OPERATOR_LABELS[f.operator] ?? f.operator}${valLabel ? ` ${valLabel}` : ""}`}
                onDelete={() => onApplyFilters(filters.filter((_, i) => i !== idx), combinator)}
              />
            );
          })}
          {dateRange && (
            <Chip
              size="small"
              variant="outlined"
              color="primary"
              label={`${fieldMap.get(dateRange.field)?.label ?? dateRange.field}: ${
                dateRange.preset && dateRange.preset !== "CUSTOM"
                  ? DATE_PRESET_LABELS[dateRange.preset]
                  : `${dateRange.from ?? "Start"} to ${dateRange.to ?? "Today"}`
              }`}
              onDelete={() => onApplyDateRange(null)}
            />
          )}
          {activePreset && (
            <Chip
              size="small"
              label={`Preset: ${activePreset.presetName}`}
              sx={{ bgcolor: "#18181B", color: "#FDE68A" }}
            />
          )}
        </Stack>
        )}

        {error && (
          <Alert severity="error" onClose={onDismissError}>
            {error}
          </Alert>
        )}
        {notice && (
          <Alert severity="info" onClose={onDismissNotice}>
            {notice}
          </Alert>
        )}

        {/* Collapsible Advanced Field Filter Builder */}
        <Collapse in={advancedOpen} unmountOnExit>
          <Divider sx={{ my: 1 }} />
          <Stack spacing={1.5} sx={{ pt: 1 }}>
            <Stack direction="row" spacing={1.5} sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap" }}>
              <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                Advanced Field Filters
              </Typography>
              {metadata?.allowOrCombinator && (
                <TextField
                  select
                  size="small"
                  label="Combine"
                  value={draftCombinator}
                  onChange={(e) => setDraftCombinator(e.target.value as LogicalOperator)}
                  sx={{ width: 110, bgcolor: "#FFFFFF" }}
                >
                  <MenuItem value="AND">AND</MenuItem>
                  <MenuItem value="OR">OR</MenuItem>
                </TextField>
              )}
            </Stack>

            {draftFilters.map((row, idx) => {
              const fm = fieldMap.get(row.field);
              const op = row.operator;
              const noValue = ["IS_EMPTY", "IS_NOT_EMPTY", "TRUE", "FALSE", "IS_TRUE", "IS_FALSE"].includes(op);
              const isBetween = op === "BETWEEN";
              return (
                <Stack key={idx} direction={{ xs: "column", md: "row" }} spacing={1} sx={{ alignItems: { md: "center" } }}>
                  <TextField
                    select
                    size="small"
                    label="Field"
                    value={row.field}
                    onChange={(e) => handleDraftFieldChange(idx, e.target.value)}
                    sx={{ minWidth: 190, bgcolor: "#FFFFFF" }}
                  >
                    {filterableFields.map((f) => (
                      <MenuItem key={f.field} value={f.field}>
                        {f.label}
                      </MenuItem>
                    ))}
                  </TextField>

                  <TextField
                    select
                    size="small"
                    label="Operator"
                    value={row.operator}
                    onChange={(e) =>
                      setDraftFilters((prev) =>
                        prev.map((r, i) => (i === idx ? { ...r, operator: e.target.value as FilterOperator } : r)),
                      )
                    }
                    sx={{ minWidth: 175, bgcolor: "#FFFFFF" }}
                  >
                    {(fm?.operators ?? ["EQUALS"]).map((o) => (
                      <MenuItem key={o} value={o}>
                        {OPERATOR_LABELS[o] ?? o}
                      </MenuItem>
                    ))}
                  </TextField>

                  {!noValue && fm?.dropdownSource && op === "EQUALS" ? (
                    <Box sx={{ minWidth: 210, flexGrow: 1, bgcolor: "#FFFFFF" }}>
                      <DependentDropdownSelect
                        label={fm.label}
                        source={fm.dropdownSource}
                        value={String(row.value ?? "")}
                        parentValue={getParentValue(fm)}
                        onChange={(v) =>
                          setDraftFilters((prev) => prev.map((r, i) => (i === idx ? { ...r, value: v } : r)))
                        }
                      />
                    </Box>
                  ) : !noValue && fm?.type === "ENUM" && op !== "IN" ? (
                    <TextField
                      select
                      size="small"
                      label="Value"
                      value={String(row.value ?? "")}
                      onChange={(e) =>
                        setDraftFilters((prev) => prev.map((r, i) => (i === idx ? { ...r, value: e.target.value } : r)))
                      }
                      sx={{ minWidth: 200, flexGrow: 1, bgcolor: "#FFFFFF" }}
                    >
                      <MenuItem value="">Select...</MenuItem>
                      {fm.enumValues.map((ev) => (
                        <MenuItem key={ev} value={ev}>
                          {ev.replaceAll("_", " ")}
                        </MenuItem>
                      ))}
                    </TextField>
                  ) : !noValue ? (
                    <>
                      <TextField
                        size="small"
                        type={
                          fm?.type === "NUMBER"
                            ? "number"
                            : fm?.type === "DATE" || fm?.type === "DATE_TIME"
                              ? "date"
                              : "text"
                        }
                        label={isBetween ? "From / Min" : op === "IN" ? "Values (comma-separated)" : "Value"}
                        value={String(row.value ?? "")}
                        onChange={(e) =>
                          setDraftFilters((prev) => prev.map((r, i) => (i === idx ? { ...r, value: e.target.value } : r)))
                        }
                        slotProps={fm?.type === "DATE" || fm?.type === "DATE_TIME" ? { inputLabel: { shrink: true } } : undefined}
                        sx={{ minWidth: 180, flexGrow: 1, bgcolor: "#FFFFFF" }}
                      />
                      {isBetween && (
                        <TextField
                          size="small"
                          type={fm?.type === "NUMBER" ? "number" : "date"}
                          label="To / Max"
                          value={String(row.valueTo ?? "")}
                          onChange={(e) =>
                            setDraftFilters((prev) => prev.map((r, i) => (i === idx ? { ...r, valueTo: e.target.value } : r)))
                          }
                          slotProps={fm?.type === "DATE" || fm?.type === "DATE_TIME" ? { inputLabel: { shrink: true } } : undefined}
                          sx={{ minWidth: 160, bgcolor: "#FFFFFF" }}
                        />
                      )}
                    </>
                  ) : null}

                  <Button
                    size="small"
                    color="error"
                    onClick={() => setDraftFilters((prev) => prev.filter((_, i) => i !== idx))}
                  >
                    Remove
                  </Button>
                </Stack>
              );
            })}

            <Stack direction="row" spacing={1} sx={{ flexWrap: "wrap" }}>
              <Button size="small" variant="outlined" onClick={handleAddCondition}>
                + Add Condition
              </Button>
              <Button size="small" variant="contained" onClick={handleApplyDraftFilters}>
                Apply Filters
              </Button>
              <Button size="small" variant="text" onClick={() => setAdvancedOpen(false)}>
                Close
              </Button>
            </Stack>
          </Stack>
        </Collapse>
      </Stack>

      {/* Independent Date Range Popover Menu */}
      <Menu
        anchorEl={dateAnchor}
        open={Boolean(dateAnchor)}
        onClose={() => setDateAnchor(null)}
        slotProps={{ paper: { sx: { p: 2, width: 340, borderRadius: 3 } } }}
      >
        <Stack spacing={1.5}>
          <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
            Independent Date Range
          </Typography>
          <TextField
            select
            size="small"
            fullWidth
            label="Date Field"
            value={draftDateField}
            onChange={(e) => setDraftDateField(e.target.value)}
          >
            {dateFields.map((df) => (
              <MenuItem key={df.field} value={df.field}>
                {df.label}
              </MenuItem>
            ))}
          </TextField>

          <Stack direction="row" spacing={0.75} useFlexGap sx={{ flexWrap: "wrap" }}>
            {(metadata?.availableDatePresets ?? (Object.keys(DATE_PRESET_LABELS) as DateRangePreset[])).map((p) => (
              <Chip
                key={p}
                size="small"
                label={DATE_PRESET_LABELS[p]}
                color={draftPreset === p ? "primary" : "default"}
                variant={draftPreset === p ? "filled" : "outlined"}
                onClick={() => setDraftPreset(p)}
                sx={{ cursor: "pointer" }}
              />
            ))}
          </Stack>

          {draftPreset === "CUSTOM" && (
            <Stack direction="row" spacing={1}>
              <TextField
                size="small"
                type="date"
                fullWidth
                label="From Date"
                value={draftFrom}
                onChange={(e) => setDraftFrom(e.target.value)}
                slotProps={{ inputLabel: { shrink: true } }}
              />
              <TextField
                size="small"
                type="date"
                fullWidth
                label="To Date"
                value={draftTo}
                onChange={(e) => setDraftTo(e.target.value)}
                slotProps={{ inputLabel: { shrink: true } }}
              />
            </Stack>
          )}

          <Stack direction="row" spacing={1} sx={{ justifyContent: "flex-end" }}>
            <Button
              size="small"
              color="inherit"
              onClick={() => {
                onApplyDateRange(null);
                setDateAnchor(null);
              }}
            >
              Clear
            </Button>
            <Button size="small" variant="contained" onClick={handleApplyDraftDate}>
              Apply
            </Button>
          </Stack>
        </Stack>
      </Menu>

      {/* Saved Filters Menu */}
      <Menu
        anchorEl={savedAnchor}
        open={Boolean(savedAnchor)}
        onClose={() => setSavedAnchor(null)}
        slotProps={{ paper: { sx: { p: 1.5, width: 320, borderRadius: 3 } } }}
      >
        <Stack spacing={1}>
          <Stack direction="row" sx={{ alignItems: "center", justifyContent: "space-between", px: 1 }}>
            <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
              Saved Filter Presets
            </Typography>
            <Button
              size="small"
              variant="contained"
              onClick={() => {
                setSavedAnchor(null);
                setSaveDialogOpen(true);
              }}
            >
              + Save Current
            </Button>
          </Stack>
          <Divider />
          {presets.length === 0 ? (
            <Typography variant="caption" color="text.secondary" sx={{ px: 1, py: 1 }}>
              No saved filter presets yet for this page.
            </Typography>
          ) : (
            presets.map((p) => (
              <Stack
                key={p.id}
                direction="row"
                spacing={0.5}
                sx={{
                  px: 1,
                  py: 0.5,
                  borderRadius: 1.5,
                  alignItems: "center",
                  bgcolor: activePresetId === p.id ? "#FEF2F2" : undefined,
                  "&:hover": { bgcolor: "#F3F4F6" },
                }}
              >
                <Box
                  sx={{ flexGrow: 1, cursor: "pointer", minWidth: 0 }}
                  onClick={() => {
                    onApplyPreset(p);
                    setSavedAnchor(null);
                  }}
                >
                  <Typography variant="body2" sx={{ fontWeight: 600 }} noWrap>
                    {p.isDefault ? "★ " : ""}{p.presetName}
                  </Typography>
                  <Typography variant="caption" color="text.secondary">
                    {p.ownedByCaller ? "My preset" : "Shared"}
                  </Typography>
                </Box>
                {p.ownedByCaller && !p.isDefault && (
                  <Tooltip title="Set as default">
                    <Button size="small" sx={{ minWidth: 28, px: 0.5 }} onClick={() => void onSetDefaultPreset(p.id)}>
                      ☆
                    </Button>
                  </Tooltip>
                )}
                {p.ownedByCaller && (
                  <Tooltip title="Delete preset">
                    <Button size="small" color="error" sx={{ minWidth: 28, px: 0.5 }} onClick={() => void onDeletePreset(p.id)}>
                      ✕
                    </Button>
                  </Tooltip>
                )}
              </Stack>
            ))
          )}
        </Stack>
      </Menu>

      {/* Save Preset Dialog */}
      <Dialog open={saveDialogOpen} onClose={() => setSaveDialogOpen(false)} maxWidth="xs" fullWidth>
        <DialogTitle>Save Current Filter Preset</DialogTitle>
        <DialogContent>
          <Stack spacing={1.5} sx={{ pt: 1 }}>
            <TextField
              autoFocus
              fullWidth
              size="small"
              label="Preset Name"
              placeholder="e.g., Pending My Approval"
              value={presetName}
              onChange={(e) => setPresetName(e.target.value)}
            />
            <FormControlLabel
              control={<Checkbox checked={presetDefault} onChange={(e) => setPresetDefault(e.target.checked)} />}
              label="Set as my default filter on this page"
            />
            <FormControlLabel
              control={<Checkbox checked={presetShared} onChange={(e) => setPresetShared(e.target.checked)} />}
              label="Share with authorised university colleagues"
            />
            <Stack direction="row" spacing={1} sx={{ justifyContent: "flex-end", pt: 1 }}>
              <Button onClick={() => setSaveDialogOpen(false)}>Cancel</Button>
              <Button variant="contained" disabled={!presetName.trim()} onClick={() => void handleSavePresetSubmit()}>
                Save Preset
              </Button>
            </Stack>
          </Stack>
        </DialogContent>
      </Dialog>

      {/* Export Menu */}
      <Menu
        anchorEl={exportAnchor}
        open={Boolean(exportAnchor)}
        onClose={() => setExportAnchor(null)}
        slotProps={{ paper: { sx: { p: 2, width: 340, borderRadius: 3 } } }}
      >
        <Stack spacing={1.5}>
          <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
            Export Using Active Query
          </Typography>
          <Typography variant="caption" color="text.secondary">
            Respects active Search, Field Filters, Date Range, Sorting, and Tenant/Role restrictions.
          </Typography>

          <TextField
            select
            size="small"
            fullWidth
            label="Format"
            value={exportFormat}
            onChange={(e) => setExportFormat(e.target.value as ExportFormat)}
          >
            {(metadata?.allowedExportFormats ?? (["CSV", "XLSX", "PDF"] as ExportFormat[])).map((f) => (
              <MenuItem key={f} value={f}>
                {f === "XLSX" ? "Excel (.xlsx)" : f === "CSV" ? "CSV (.csv)" : "PDF Report (.pdf)"}
              </MenuItem>
            ))}
          </TextField>

          <TextField
            select
            size="small"
            fullWidth
            label="Scope"
            value={exportScope}
            onChange={(e) => setExportScope(e.target.value as ExportScope)}
          >
            <MenuItem value="ALL_FILTERED">All Filtered Records ({totalElements})</MenuItem>
            <MenuItem value="CURRENT_PAGE">Current Page</MenuItem>
            <MenuItem value="SELECTED" disabled={selectedCount === 0}>
              Selected Records ({selectedCount})
            </MenuItem>
            {metadata?.canExportAllAuthorised && (
              <MenuItem value="ALL_AUTHORISED">All Authorised Records</MenuItem>
            )}
          </TextField>

          <Button size="small" variant="text" onClick={() => setColPickerOpen((v) => !v)} sx={{ alignSelf: "flex-start" }}>
            {colPickerOpen ? "Hide Columns" : `Select Columns (${selectedCols.length}/${exportableFields.length})`}
          </Button>
          <Collapse in={colPickerOpen}>
            <Box sx={{ maxHeight: 170, overflowY: "auto", border: 1, borderColor: "divider", borderRadius: 1.5, p: 1 }}>
              {exportableFields.map((col) => (
                <FormControlLabel
                  key={col.field}
                  sx={{ display: "flex", mr: 0 }}
                  control={
                    <Checkbox
                      size="small"
                      checked={selectedCols.includes(col.field)}
                      onChange={() =>
                        setSelectedCols((prev) =>
                          prev.includes(col.field) ? prev.filter((x) => x !== col.field) : [...prev, col.field],
                        )
                      }
                    />
                  }
                  label={<Typography variant="caption">{col.label}</Typography>}
                />
              ))}
            </Box>
          </Collapse>

          <Stack direction="row" spacing={1} sx={{ justifyContent: "flex-end" }}>
            <Button size="small" onClick={() => setExportAnchor(null)}>
              Cancel
            </Button>
            <Button
              size="small"
              variant="contained"
              disabled={exporting || selectedCols.length === 0 || (exportScope === "SELECTED" && selectedCount === 0)}
              onClick={() => void handleRunExport()}
            >
              Download {exportFormat}
            </Button>
          </Stack>
        </Stack>
      </Menu>
    </Paper>
  );
}
