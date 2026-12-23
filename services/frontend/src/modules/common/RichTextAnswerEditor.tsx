import { useEffect, useRef } from "react";
import { Alert, Box, Button, Chip, Stack, Typography } from "@mui/material";

export function countVisibleWords(htmlOrText: string): number {
  if (!htmlOrText) return 0;
  const doc = new DOMParser().parseFromString(htmlOrText, "text/html");
  const text = (doc.body.textContent ?? "").trim();
  if (!text) return 0;
  const matches = text.match(/[\p{L}\p{N}]+/gu);
  return matches ? matches.length : 0;
}

export default function RichTextAnswerEditor({
  value,
  onChange,
  maxWords,
  disabled = false,
  label = "Answer",
  minHeight = 160,
}: {
  value: string;
  onChange: (html: string, wordCount: number) => void;
  maxWords?: number | null;
  disabled?: boolean;
  label?: string;
  minHeight?: number;
}) {
  const editorRef = useRef<HTMLDivElement | null>(null);
  const words = countVisibleWords(value);
  const exceeded = typeof maxWords === "number" && maxWords > 0 && words > maxWords;

  useEffect(() => {
    if (editorRef.current && editorRef.current.innerHTML !== value) {
      editorRef.current.innerHTML = value;
    }
  }, [value]);

  const exec = (command: string) => {
    if (disabled) return;
    document.execCommand(command, false);
    if (editorRef.current) {
      const html = editorRef.current.innerHTML;
      onChange(html, countVisibleWords(html));
    }
  };

  const handleInput = () => {
    if (!editorRef.current) return;
    const html = editorRef.current.innerHTML;
    onChange(html, countVisibleWords(html));
  };

  return (
    <Box>
      <Stack direction="row" sx={{ mb: 0.75, alignItems: "center", justifyContent: "space-between", flexWrap: "wrap", gap: 1 }}>
        <Typography variant="subtitle2" sx={{ fontWeight: 650 }}>{label}</Typography>
        <Chip
          size="small"
          color={exceeded ? "error" : maxWords && words >= maxWords * 0.9 ? "warning" : "default"}
          label={maxWords ? `${words} / ${maxWords} Words` : `${words} Words`}
        />
      </Stack>

      <Box
        sx={{
          border: 1,
          borderColor: exceeded ? "error.main" : "divider",
          borderRadius: 2.5,
          overflow: "hidden",
          bgcolor: disabled ? "#F8FAFC" : "background.paper",
        }}
      >
        <Stack
          direction="row"
          spacing={0.5}
          useFlexGap
          sx={{ p: 0.75, borderBottom: 1, borderColor: "divider", bgcolor: "#F1F5F9", flexWrap: "wrap" }}
        >
          {[
            { cmd: "bold", text: "B" },
            { cmd: "italic", text: "I" },
            { cmd: "underline", text: "U" },
            { cmd: "insertUnorderedList", text: "• List" },
            { cmd: "insertOrderedList", text: "1. List" },
            { cmd: "undo", text: "Undo" },
            { cmd: "redo", text: "Redo" },
          ].map((btn) => (
            <Button
              key={btn.cmd}
              size="small"
              variant="text"
              disabled={disabled}
              onMouseDown={(e) => {
                e.preventDefault();
                exec(btn.cmd);
              }}
              sx={{ minWidth: 36, px: 1, py: 0.25, fontWeight: btn.cmd === "bold" ? 800 : 600 }}
            >
              {btn.text}
            </Button>
          ))}
        </Stack>

        <Box
          ref={editorRef}
          contentEditable={!disabled}
          suppressContentEditableWarning
          onInput={handleInput}
          onPaste={handleInput}
          aria-label={label}
          sx={{
            minHeight,
            p: 1.75,
            outline: "none",
            fontSize: "0.95rem",
            lineHeight: 1.6,
            overflowWrap: "anywhere",
          }}
        />
      </Box>

      {exceeded && (
        <Alert severity="error" sx={{ mt: 1 }}>
          Maximum word limit exceeded. Allowed: {maxWords} words. Current: {words} words.
        </Alert>
      )}
    </Box>
  );
}
