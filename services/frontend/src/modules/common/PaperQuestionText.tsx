import { useEffect, useState } from "react";
import { Button, Stack, Typography } from "@mui/material";
import { api } from "../../shared/api";

function questionText(content: unknown): string | null {
  if (typeof content === "string" && content.trim()) return content;
  if (content && typeof content === "object" && !Array.isArray(content)) {
    const fields = content as Record<string, unknown>;
    for (const key of ["text", "questionText", "prompt", "content"]) {
      if (typeof fields[key] === "string" && fields[key].trim()) return fields[key];
    }
  }
  return null;
}

export default function PaperQuestionText({ examId, snapshotId, questionVersionId }: {
  examId: string; snapshotId: string; questionVersionId: string;
}) {
  const [result, setResult] = useState<{ key: string; text: string | null } | null>(null);
  const [retry, setRetry] = useState(0);
  const key = `${examId}/${snapshotId}/${questionVersionId}`;
  useEffect(() => {
    let active = true;
    api.get<{ content: unknown }>(
      `/v1/exams/${examId}/paper/snapshots/${snapshotId}/questions/${questionVersionId}/content`,
    ).then(({ data }) => { if (active) setResult({ key, text: questionText(data.content) }); })
      .catch(() => { if (active) setResult({ key, text: null }); });
    return () => { active = false; };
  }, [examId, snapshotId, questionVersionId, key, retry]);

  if (!result || result.key !== key) return <Typography component="span">Loading question text…</Typography>;
  if (!result.text) return <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
    <Typography component="span" color="error">Question text unavailable</Typography>
    <Button size="small" onClick={() => { setResult(null); setRetry((value) => value + 1); }}>Retry</Button>
  </Stack>;
  return <Typography component="span" sx={{ whiteSpace: "pre-wrap", overflowWrap: "anywhere" }}>{result.text}</Typography>;
}
