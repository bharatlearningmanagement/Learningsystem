import { useEffect, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Checkbox,
  CircularProgress,
  Divider,
  FormControlLabel,
  Paper,
  Stack,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../../shared/api";

type PolicyResponse = {
  id: string;
  policyCode: string;
  policyVersion: number;
  policyTitle: string;
  policyContent: string;
  instructionsSummary: string | null;
  monitoringDisclosure: string | null;
  privacyNotice: string | null;
  retentionNotice: string | null;
  alreadyAccepted: boolean;
};

export default function ExamConsentDialog({
  open,
  examId,
  examName,
  onAccepted,
  onDeclined,
}: {
  open: boolean;
  examId: string | null;
  examName: string;
  onAccepted: () => void;
  onDeclined: () => void;
}) {
  const [policy, setPolicy] = useState<PolicyResponse | null>(null);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [ackInstructions, setAckInstructions] = useState(false);
  const [ackIntegrity, setAckIntegrity] = useState(false);
  const [ackMonitoring, setAckMonitoring] = useState(false);
  const [ackPrivacy, setAckPrivacy] = useState(false);
  const [optAnalytics, setOptAnalytics] = useState(false);

  useEffect(() => {
    if (!open || !examId) return;
    setLoading(true);
    setError("");
    setAckInstructions(false);
    setAckIntegrity(false);
    setAckMonitoring(false);
    setAckPrivacy(false);
    setOptAnalytics(false);
    api
      .get<PolicyResponse>(`/v1/policies/examinations/${examId}`)
      .then(({ data }) => {
        if (data.alreadyAccepted) {
          onAccepted();
        } else {
          setPolicy(data);
        }
      })
      .catch((reason) => {
        setError((reason as ApiError).message || "Could not load examination policy.");
      })
      .finally(() => setLoading(false));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [open, examId]);

  const allMandatoryChecked =
    ackInstructions && ackIntegrity && ackMonitoring && ackPrivacy;

  const accept = async () => {
    if (!examId || !policy || !allMandatoryChecked) return;
    setBusy(true);
    setError("");
    try {
      await api.post(`/v1/examinations/${examId}/consent`, {
        policyId: policy.id,
        policyVersion: policy.policyVersion,
        instructionsAcknowledged: ackInstructions,
        integrityAcknowledged: ackIntegrity,
        monitoringAcknowledged: ackMonitoring,
        privacyAcknowledged: ackPrivacy,
        optionalAnalyticsConsent: optAnalytics,
      });
      onAccepted();
    } catch (reason) {
      setError((reason as ApiError).message || "Could not record consent.");
    } finally {
      setBusy(false);
    }
  };

  if (!open) return null;

  return (
    <Paper variant="outlined" sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, my: 2, borderRadius: 3 }}>
      <Typography variant="h6" sx={{ fontWeight: 700, mb: 2 }}>
        Pre-Examination Policy &amp; Consent — {examName}
      </Typography>
      <Box>
        {loading ? (
          <Box sx={{ py: 4, display: "flex", justifyContent: "center" }}>
            <CircularProgress />
          </Box>
        ) : error ? (
          <Alert severity="error">{error}</Alert>
        ) : policy ? (
          <Stack spacing={2}>
            <Box>
              <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                {policy.policyTitle} (v{policy.policyVersion})
              </Typography>
              <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5 }}>
                {policy.policyContent}
              </Typography>
            </Box>
            {policy.instructionsSummary && (
              <Box sx={{ p: 1.5, borderRadius: 2, bgcolor: "#F8FAFC", border: 1, borderColor: "divider" }}>
                <Typography variant="caption" sx={{ fontWeight: 700, display: "block" }}>Examination Instructions</Typography>
                <Typography variant="body2">{policy.instructionsSummary}</Typography>
              </Box>
            )}
            {policy.monitoringDisclosure && (
              <Box sx={{ p: 1.5, borderRadius: 2, bgcolor: "#FFFBEB", border: 1, borderColor: "warning.light" }}>
                <Typography variant="caption" sx={{ fontWeight: 700, display: "block" }}>Monitoring &amp; Recording Disclosure</Typography>
                <Typography variant="body2">{policy.monitoringDisclosure}</Typography>
              </Box>
            )}
            {policy.privacyNotice && (
              <Box sx={{ p: 1.5, borderRadius: 2, bgcolor: "#F0F9FF", border: 1, borderColor: "info.light" }}>
                <Typography variant="caption" sx={{ fontWeight: 700, display: "block" }}>Privacy &amp; Data Retention Notice</Typography>
                <Typography variant="body2">{policy.privacyNotice}</Typography>
                {policy.retentionNotice && (
                  <Typography variant="caption" color="text.secondary" sx={{ display: "block", mt: 0.5 }}>
                    {policy.retentionNotice}
                  </Typography>
                )}
              </Box>
            )}
            <Divider />
            <Stack>
              <FormControlLabel
                control={<Checkbox checked={ackInstructions} onChange={(e) => setAckInstructions(e.target.checked)} />}
                label="I have read and understood the examination instructions. *"
              />
              <FormControlLabel
                control={<Checkbox checked={ackIntegrity} onChange={(e) => setAckIntegrity(e.target.checked)} />}
                label="I understand the academic integrity requirements. *"
              />
              <FormControlLabel
                control={<Checkbox checked={ackMonitoring} onChange={(e) => setAckMonitoring(e.target.checked)} />}
                label="I acknowledge the disclosed monitoring requirements. *"
              />
              <FormControlLabel
                control={<Checkbox checked={ackPrivacy} onChange={(e) => setAckPrivacy(e.target.checked)} />}
                label="I have reviewed the applicable privacy notice. *"
              />
              <FormControlLabel
                control={<Checkbox checked={optAnalytics} onChange={(e) => setOptAnalytics(e.target.checked)} />}
                label="(Optional) Allow anonymised diagnostic telemetry to improve exam reliability."
              />
            </Stack>
          </Stack>
        ) : null}
      </Box>
      <Box sx={{ display: "flex", justifyContent: "flex-end", gap: 1.5, mt: 2 }}>
        <Button color="inherit" onClick={onDeclined} disabled={busy}>Decline</Button>
        <Button
          variant="contained"
          disabled={loading || busy || !policy || !allMandatoryChecked}
          onClick={() => void accept()}
        >
          Accept and Continue
        </Button>
      </Box>
    </Paper>
  );
}
