import { useEffect, useState, type ReactNode } from "react";
import {
  Box,
  Button,
  Paper,
  Stack,
  TextField,
  Typography,
} from "@mui/material";

export type ApprovalDialogConfig = {
  title: string;
  description?: string;
  confirmLabel: string;
  confirmColor?: "primary" | "success" | "warning" | "error";
  commentLabel?: string;
  commentPlaceholder?: string;
  requireComment?: boolean;
  details?: ReactNode;
};

type Props = {
  open: boolean;
  config: ApprovalDialogConfig | null;
  busy?: boolean;
  onClose: () => void;
  onConfirm: (comment: string) => void | Promise<void>;
};

export default function ApprovalActionDialog({
  open,
  config,
  busy = false,
  onClose,
  onConfirm,
}: Props) {
  const [comment, setComment] = useState("");
  const [validationError, setValidationError] = useState("");

  useEffect(() => {
    if (open) {
      setComment("");
      setValidationError("");
    }
  }, [open, config]);

  if (!open || !config) return null;

  const handleConfirm = () => {
    const trimmed = comment.trim();
    if (config.requireComment && !trimmed) {
      setValidationError("Please provide a reason before continuing.");
      return;
    }
    setValidationError("");
    void onConfirm(trimmed);
  };

  return (
    <Paper
      variant="outlined"
      sx={{
        py: { xs: 2.5, sm: 3.5 },
        px: { xs: 2.5, sm: 4 },
        my: 2,
        borderRadius: 3,
        borderColor: `${config.confirmColor ?? "primary"}.main`,
        borderWidth: 2,
      }}
    >
      <Stack spacing={2}>
        <Typography variant="h6" sx={{ fontWeight: 700 }}>
          {config.title}
        </Typography>
        {config.description && (
          <Typography variant="body2" color="text.secondary">
            {config.description}
          </Typography>
        )}
        {config.details}
        <TextField
          autoFocus
          fullWidth
          multiline
          minRows={3}
          label={
            config.commentLabel ??
            (config.requireComment ? "Reason (required)" : "Comments (optional)")
          }
          placeholder={
            config.commentPlaceholder ??
            (config.requireComment
              ? "Explain clearly why this action is being taken..."
              : "Add approval notes or observations (optional)...")
          }
          value={comment}
          onChange={(e) => {
            setComment(e.target.value);
            if (validationError) setValidationError("");
          }}
          required={config.requireComment}
          error={Boolean(validationError)}
          helperText={validationError || undefined}
        />
        <Box sx={{ display: "flex", justifyContent: "flex-end", gap: 1.5 }}>
          <Button onClick={onClose} disabled={busy}>
            Cancel
          </Button>
          <Button
            variant="contained"
            color={config.confirmColor ?? "primary"}
            onClick={handleConfirm}
            disabled={busy}
          >
            {busy ? "Processing..." : config.confirmLabel}
          </Button>
        </Box>
      </Stack>
    </Paper>
  );
}
