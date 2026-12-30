import { useCallback, useEffect, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Container,
  Paper,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import PageGuideCard from "./PageGuideCard";

type UserProfile = {
  id: string;
  fullName: string;
  email: string;
  username: string | null;
  phone: string | null;
  role: string;
  active: boolean;
};

type AcademicEnrolment = {
  id: string;
  enrolmentCode: string;
  universityName: string;
  departmentName: string;
  degreeName: string;
  programmeName: string;
  specialisationName: string | null;
  admissionSessionCode: string;
  currentAcademicYear: number;
  currentSemesterName: string;
  currentPhaseName: string | null;
  expectedCompletionDate: string | null;
  backlogCount: number;
  enrolmentStatus: string;
};

const sectionSx = {
  py: { xs: 2.5, sm: 3.5 },
  px: { xs: 2.5, sm: 4 },
  bgcolor: "background.paper",
  border: 1,
  borderColor: "divider",
  borderRadius: 3,
  boxShadow: "0 4px 18px rgba(30,41,59,.045)",
};

export default function ProfilePage() {
  const [profile, setProfile] = useState<UserProfile | null>(null);
  const [enrolments, setEnrolments] = useState<AcademicEnrolment[]>([]);
  const [loading, setLoading] = useState(true);
  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const { data } = await api.get<UserProfile>("/auth/me");
      setProfile(data);
      if (data.role === "STUDENT") {
        api
          .get<AcademicEnrolment[]>("/v1/academic/enrolments/me")
          .then((res) => setEnrolments(res.data))
          .catch(() => setEnrolments([]));
      }
    } catch (reason) {
      setError((reason as ApiError).message || "Profile could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const changePassword = async () => {
    if (!currentPassword || newPassword.length < 8) {
      setError("Enter your current password and a new password of at least 8 characters.");
      return;
    }
    if (newPassword !== confirmPassword) {
      setError("New password and confirmation do not match.");
      return;
    }
    setBusy(true);
    setError("");
    setSuccess("");
    try {
      await api.post("/auth/change-password", { currentPassword, newPassword });
      setCurrentPassword("");
      setNewPassword("");
      setConfirmPassword("");
      setSuccess("Password changed successfully.");
    } catch (reason) {
      setError((reason as ApiError).message || "Could not change password.");
    } finally {
      setBusy(false);
    }
  };

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Stack spacing={3}>
        <Box>
          <Typography variant="h4" component="h1">My Profile</Typography>
          <Typography color="text.secondary">
            View your account details, academic enrolment profile, and manage your password.
          </Typography>
        </Box>

        <PageGuideCard
          title="About My Profile"
          purpose="Review your verified Name, Email ID, Roll Number / Enrolment ID, academic enrolment details, and update your password securely."
          rules="Passwords must be at least 8 characters. Active sessions follow the configured idle timeout."
        />

        {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
        {success && <Alert severity="success" onClose={() => setSuccess("")}>{success}</Alert>}

        {loading ? (
          <CircularProgress size={28} />
        ) : profile ? (
          <Paper sx={sectionSx}>
            <Stack spacing={1.5}>
              <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                <Typography variant="h6">{profile.fullName}</Typography>
                <Chip size="small" color="primary" label={profile.role} />
              </Stack>
              <Box sx={{ display: "grid", gap: 1.5, gridTemplateColumns: { xs: "1fr", sm: "1fr 1fr 1fr" }, pt: 0.5 }}>
                <Box sx={{ p: 1.5, borderRadius: 2, bgcolor: "#F8FAFC", border: 1, borderColor: "divider" }}>
                  <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>Full Name</Typography>
                  <Typography variant="body2" sx={{ fontWeight: 700, mt: 0.25 }}>{profile.fullName || "—"}</Typography>
                </Box>
                <Box sx={{ p: 1.5, borderRadius: 2, bgcolor: "#F8FAFC", border: 1, borderColor: "divider" }}>
                  <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>Email ID</Typography>
                  <Typography variant="body2" sx={{ fontWeight: 700, mt: 0.25, overflowWrap: "anywhere" }}>{profile.email || "—"}</Typography>
                </Box>
                <Box sx={{ p: 1.5, borderRadius: 2, bgcolor: "#F8FAFC", border: 1, borderColor: "divider" }}>
                  <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>Roll Number / Enrolment No.</Typography>
                  <Typography variant="body2" sx={{ fontWeight: 700, mt: 0.25 }}>
                    {enrolments[0]?.enrolmentCode || profile.username || "—"}
                  </Typography>
                </Box>
              </Box>
              {profile.phone && (
                <Typography variant="body2"><strong>Phone:</strong> {profile.phone}</Typography>
              )}
              <Typography variant="caption" color="text.secondary">User ID: {profile.id}</Typography>
            </Stack>
          </Paper>
        ) : null}

        {enrolments.length > 0 && (
          <Paper sx={sectionSx}>
            <Typography variant="h6" sx={{ mb: 1.5 }}>Academic Enrolment Profile</Typography>
            <Stack spacing={2}>
              {enrolments.map((enr) => (
                <Box key={enr.id} sx={{ p: 2, border: 1, borderColor: "divider", borderRadius: 2 }}>
                  <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap", mb: 1 }}>
                    <Typography sx={{ fontWeight: 700 }}>{enr.enrolmentCode}</Typography>
                    <Chip size="small" color={enr.enrolmentStatus === "ACTIVE" ? "success" : "default"}
                      label={enr.enrolmentStatus} />
                  </Stack>
                  <Typography variant="body2"><strong>University:</strong> {enr.universityName}</Typography>
                  <Typography variant="body2"><strong>Department:</strong> {enr.departmentName}</Typography>
                  <Typography variant="body2"><strong>Degree:</strong> {enr.degreeName}</Typography>
                  <Typography variant="body2">
                    <strong>Programme:</strong> {enr.programmeName}
                    {enr.specialisationName ? ` (${enr.specialisationName})` : ""}
                  </Typography>
                  <Typography variant="body2"><strong>Academic Session:</strong> {enr.admissionSessionCode}</Typography>
                  <Typography variant="body2">
                    <strong>Current Year / Semester:</strong> Year {enr.currentAcademicYear} · {enr.currentSemesterName}
                    {enr.currentPhaseName ? ` [${enr.currentPhaseName}]` : ""}
                  </Typography>
                  {enr.expectedCompletionDate && (
                    <Typography variant="body2">
                      <strong>Expected Completion:</strong> {enr.expectedCompletionDate}
                    </Typography>
                  )}
                </Box>
              ))}
            </Stack>
          </Paper>
        )}

        <Paper sx={sectionSx}>
          <Stack spacing={2}>
            <Typography variant="h6">Change Password</Typography>
            <TextField type="password" label="Current password" value={currentPassword}
              onChange={(e) => setCurrentPassword(e.target.value)} />
            <TextField type="password" label="New password (min 8 chars)" value={newPassword}
              onChange={(e) => setNewPassword(e.target.value)} />
            <TextField type="password" label="Confirm new password" value={confirmPassword}
              onChange={(e) => setConfirmPassword(e.target.value)} />
            <Box>
              <Button variant="contained" disabled={busy} onClick={() => void changePassword()}>
                Update password
              </Button>
            </Box>
          </Stack>
        </Paper>
      </Stack>
    </Container>
  );
}
