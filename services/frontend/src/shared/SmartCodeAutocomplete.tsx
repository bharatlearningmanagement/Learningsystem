import {
  Autocomplete,
  Box,
  Button,
  Chip,
  Stack,
  TextField,
  Typography,
  createFilterOptions,
} from "@mui/material";

export type SmartCodeOption = {
  id?: string;
  code: string;
  name?: string | null;
  meta?: string | null;
  isCreateOption?: boolean;
  inputValue?: string;
};

type Props = {
  label: string;
  value: string;
  onChange: (nextCode: string) => void;
  options: SmartCodeOption[];
  placeholder?: string;
  maxLength?: number;
  size?: "small" | "medium";
  required?: boolean;
  disabled?: boolean;
  uppercase?: boolean;
  excludeId?: string | null;
  excludeCode?: string | null;
  errorText?: string | null;
  helperText?: string;
  fullWidth?: boolean;
  sx?: object;
  existingActionLabel?: string;
  onSelectExisting?: (option: SmartCodeOption) => void;
};

const filter = createFilterOptions<SmartCodeOption>({
  stringify: (opt) => `${opt.code} ${opt.name ?? ""} ${opt.meta ?? ""}`,
});

/**
 * Reusable system-wide code picker preventing accidental duplicate codes.
 * Searches existing codes, flags duplicates inline, and offers a "+ CREATE"
 * option when the entered code is not yet present.
 */
export default function SmartCodeAutocomplete({
  label,
  value,
  onChange,
  options,
  placeholder,
  maxLength = 50,
  size = "medium",
  required = false,
  disabled = false,
  uppercase = true,
  excludeId = null,
  excludeCode = null,
  errorText = null,
  helperText,
  fullWidth = true,
  sx,
  existingActionLabel,
  onSelectExisting,
}: Props) {
  const normalize = (raw: string) => {
    const trimmed = raw.slice(0, maxLength);
    return uppercase ? trimmed.toUpperCase() : trimmed;
  };

  const visibleOptions = options.filter((o) => {
    if (excludeId && o.id && o.id === excludeId) return false;
    if (excludeCode && o.code.trim().toUpperCase() === excludeCode.trim().toUpperCase()) return false;
    return true;
  });

  const normalizedVal = value.trim().toUpperCase();
  const duplicate = normalizedVal
    ? visibleOptions.find((o) => o.code.trim().toUpperCase() === normalizedVal)
    : undefined;

  const isSameAsOriginal = Boolean(
    excludeCode && normalizedVal && normalizedVal === excludeCode.trim().toUpperCase(),
  );

  const selectedValue: SmartCodeOption | null = normalizedVal
    ? (duplicate ?? { id: "", code: uppercase ? normalizedVal : value.trim(), name: "" })
    : null;

  const resolvedHelper =
    errorText
    || (duplicate
      ? `Code "${duplicate.code}" already exists${duplicate.name ? ` (${duplicate.name})` : ""}.`
      : normalizedVal && !isSameAsOriginal
        ? `New code "${uppercase ? normalizedVal : value.trim()}" is available to create.`
        : helperText || `Search existing codes or type a new one (max ${maxLength} chars).`);

  return (
    <Box sx={{ width: fullWidth ? "100%" : undefined, ...sx }}>
      <Autocomplete<SmartCodeOption, false, false, true>
        fullWidth={fullWidth}
        size={size}
        freeSolo
        selectOnFocus
        clearOnBlur={false}
        handleHomeEndKeys
        disabled={disabled}
        options={visibleOptions}
        value={selectedValue}
        inputValue={value}
        onInputChange={(_, newInput, reason) => {
          if (reason === "reset") return;
          onChange(normalize(newInput));
        }}
        onChange={(_, newValue) => {
          if (typeof newValue === "string") {
            onChange(normalize(newValue.trim()));
          } else if (newValue && newValue.isCreateOption && newValue.inputValue) {
            onChange(normalize(newValue.inputValue.trim()));
          } else if (newValue && newValue.code) {
            onChange(normalize(newValue.code));
          } else {
            onChange("");
          }
        }}
        filterOptions={(opts, params) => {
          const filtered = filter(opts, params);
          const cleaned = normalize(params.inputValue.trim());
          const exactExists = opts.some((o) => o.code.trim().toUpperCase() === cleaned.toUpperCase());
          if (cleaned && !exactExists && (!excludeCode || cleaned.toUpperCase() !== excludeCode.trim().toUpperCase())) {
            filtered.push({
              id: "__create__",
              code: cleaned,
              name: `Create new "${cleaned}"`,
              isCreateOption: true,
              inputValue: cleaned,
            });
          }
          return filtered;
        }}
        getOptionLabel={(opt) => {
          if (typeof opt === "string") return opt;
          if (opt.isCreateOption && opt.inputValue) return opt.inputValue;
          return opt.code;
        }}
        renderOption={(props, opt) => {
          const { key, ...rest } = props;
          if (opt.isCreateOption) {
            return (
              <Box component="li" key={key} {...rest} sx={{ display: "flex", alignItems: "center", gap: 1, py: 0.9 }}>
                <Chip size="small" color="primary" label="+ CREATE" sx={{ fontWeight: 800, fontSize: "0.64rem" }} />
                <Typography variant="body2" sx={{ fontWeight: 700, color: "#C8102E" }}>
                  Create new &ldquo;{opt.inputValue}&rdquo;
                </Typography>
              </Box>
            );
          }
          return (
            <Box component="li" key={key} {...rest} sx={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: 1, py: 0.85 }}>
              <Stack direction="row" spacing={1} sx={{ alignItems: "center", minWidth: 0 }}>
                <Chip size="small" variant="outlined" label={opt.code} sx={{ fontWeight: 800, fontFamily: "ui-monospace, monospace" }} />
                <Typography variant="body2" noWrap>{opt.name || opt.meta || ""}</Typography>
              </Stack>
              <Chip size="small" label="EXISTS" sx={{ fontSize: "0.62rem", fontWeight: 700, bgcolor: "#FEF2F2", color: "#991B1B" }} />
            </Box>
          );
        }}
        renderInput={(params) => (
          <TextField
            {...params}
            label={label}
            placeholder={placeholder}
            required={required}
            error={Boolean(errorText || duplicate)}
            helperText={resolvedHelper}
            slotProps={{
              ...params.slotProps,
              htmlInput: {
                ...(params.slotProps?.htmlInput ?? {}),
                maxLength,
                ...(uppercase ? { style: { textTransform: "uppercase" } } : {}),
              },
            }}
          />
        )}
      />
      {duplicate && onSelectExisting && (
        <Button
          size="small"
          variant="outlined"
          sx={{ mt: 0.75 }}
          onClick={() => onSelectExisting(duplicate)}
        >
          {existingActionLabel ?? `Edit existing ${duplicate.code} →`}
        </Button>
      )}
    </Box>
  );
}
