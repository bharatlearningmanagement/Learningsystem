import { useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Navigate, useSearchParams } from "react-router-dom";
import {
  Alert, Box, Button, Checkbox, CircularProgress, Container,
  FormControlLabel, Paper, TextField, Typography,
} from "@mui/material";
import { login } from "./authApi";
import { api } from "../../shared/api";
import { useAuthStore, useIsAuthenticated } from "../../shared/authStore";
import { ROLE_HOME } from "../../shared/roles";
import { messageFor } from "../../shared/errorMessages";
import type { ApiError } from "../../shared/api";

const schema = z.object({
  email: z.string().trim().min(1, "Username or email is required"),
  // Login only requires a value. The password policy is not revealed here.
  password: z.string().min(1, "Password is required"),
});
type FormValues = z.infer<typeof schema>;

export default function LoginPage() {
  const [params] = useSearchParams();
  const [formError, setFormError] = useState<string | null>(null);
  const [showPassword, setShowPassword] = useState(false);
  const [authMode, setAuthMode] = useState<"login" | "forgot" | "reset">("login");
  const [forgotId, setForgotId] = useState("");
  const [resetToken, setResetToken] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [modeBusy, setModeBusy] = useState(false);
  const [modeMsg, setModeMsg] = useState<string | null>(null);

  const authed = useIsAuthenticated();
  const role = useAuthStore((s) => s.role);
  const setSession = useAuthStore((s) => s.setSession);

  const {
    register, handleSubmit, setError, formState: { errors, isSubmitting },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: { email: "", password: "" },
  });

  // MUI inputs need "inputRef" instead of "ref"
  const field = (name: keyof FormValues) => {
    const { ref, ...rest } = register(name);
    return { inputRef: ref, ...rest };
  };

  // Already signed in: go straight to the role's home page
  if (authed && role) return <Navigate to={ROLE_HOME[role]} replace />;

  // Fixed texts only, so the URL can never inject a message
  const reason = params.get("reason");
  const reasonText =
  reason === "expired" ? "Your session has expired. Please log in again."
  : reason === "replaced" ? "You were signed out because this account was used to log in somewhere else."
  : reason === "refreshed" ? "You were signed out because the page was refreshed. Please log in again."
  : null;

  const onSubmit = async (values: FormValues) => {
    setFormError(null);
    try {
      const { token } = await login(values.email, values.password);
      if (!setSession(token)) {
        setFormError("The server sent an unexpected response. Please try again.");
      }
      // On success the store updates and the <Navigate> above redirects by role
    } catch (e) {
      const err = e as ApiError;
      if (err.fieldErrors) {
        for (const [key, msg] of Object.entries(err.fieldErrors)) {
          if (key === "email" || key === "password") setError(key, { message: msg });
        }
      }
      const trace = err.traceId && (err.status ?? 0) >= 500 ? ` (Reference: ${err.traceId})` : "";
      setFormError(messageFor(err) + trace);
    }
  };

  return (
    <Box sx={{
      minHeight: "100vh", display: "flex", alignItems: "center", py: 4,
      background: "radial-gradient(circle at 15% 15%, #d7edee, transparent 38%), linear-gradient(135deg, #edf5fb, #f8fafc 55%, #e8f4f1)",
    }}>
      <Container maxWidth="sm">
        <Paper elevation={0} sx={{
          p: { xs: 3, sm: 4.5 }, width: "100%", maxWidth: 480, mx: "auto",
          border: "1px solid", borderColor: "divider", borderRadius: 4,
          boxShadow: "0 18px 48px rgba(24,56,83,.1)",
        }}>
          <Box sx={{ width: 44, height: 44, display: "grid", placeItems: "center", borderRadius: 2.5,
            bgcolor: "primary.dark", color: "white", fontWeight: 800, mb: 2.5 }}>E</Box>
          <Typography variant="overline" sx={{ color: "secondary.dark", fontWeight: 700, letterSpacing: ".1em" }}>
            Examination Management
          </Typography>
          <Typography variant="h4" component="h1" sx={{ mt: 0.5 }}>Welcome back</Typography>
          <Typography variant="body2" color="text.secondary" sx={{ mt: 1, mb: 2 }}>
            Sign in to access your examination workspace.
          </Typography>

          {reasonText && <Alert severity="info" sx={{ mb: 2 }}>{reasonText}</Alert>}
          {formError && <Alert severity="error" role="alert" sx={{ mb: 2 }}>{formError}</Alert>}
          {modeMsg && <Alert severity="success" sx={{ mb: 2 }}>{modeMsg}</Alert>}

          {authMode === "login" ? (
            <Box component="form" noValidate onSubmit={handleSubmit(onSubmit)}>
              <TextField
                {...field("email")}
                label="Username or email" type="text" autoComplete="username" autoFocus
                fullWidth margin="normal"
                error={!!errors.email} helperText={errors.email?.message}
              />
              <TextField
                {...field("password")}
                label="Password" type={showPassword ? "text" : "password"}
                autoComplete="current-password" fullWidth margin="normal"
                error={!!errors.password} helperText={errors.password?.message}
              />
              <FormControlLabel
                control={<Checkbox checked={showPassword} onChange={(e) => setShowPassword(e.target.checked)} />}
                label="Show password"
              />
              <Button type="submit" variant="contained" size="large" fullWidth
                      disabled={isSubmitting} sx={{ mt: 2 }}>
                {isSubmitting ? <CircularProgress size={24} /> : "Sign in"}
              </Button>
              <Box sx={{ mt: 2, display: "flex", justifyContent: "space-between", flexWrap: "wrap", gap: 1 }}>
                <Button size="small" onClick={() => { setAuthMode("forgot"); setFormError(null); setModeMsg(null); }}>
                  Forgot password?
                </Button>
                <Button size="small" onClick={() => { setAuthMode("reset"); setFormError(null); setModeMsg(null); }}>
                  Have a reset token?
                </Button>
              </Box>
            </Box>
          ) : authMode === "forgot" ? (
            <Box>
              <TextField
                label="Username or email" fullWidth margin="normal" value={forgotId}
                onChange={(e) => setForgotId(e.target.value)}
              />
              <Button
                variant="contained" fullWidth disabled={modeBusy || !forgotId.trim()} sx={{ mt: 2 }}
                onClick={async () => {
                  setModeBusy(true); setFormError(null); setModeMsg(null);
                  try {
                    const { data } = await api.post<{ message: string }>("/auth/forgot-password", { identifier: forgotId.trim() });
                    setModeMsg(data.message);
                  } catch (e) {
                    setFormError((e as ApiError).message || "Could not request password reset.");
                  } finally { setModeBusy(false); }
                }}
              >
                {modeBusy ? <CircularProgress size={22} /> : "Request reset link"}
              </Button>
              <Button size="small" sx={{ mt: 1.5 }} onClick={() => { setAuthMode("login"); setFormError(null); setModeMsg(null); }}>
                Back to sign in
              </Button>
            </Box>
          ) : (
            <Box>
              <TextField
                label="Reset token" fullWidth margin="normal" value={resetToken}
                onChange={(e) => setResetToken(e.target.value)}
              />
              <TextField
                label="New password (min 8 characters)" type="password" fullWidth margin="normal" value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
              />
              <Button
                variant="contained" fullWidth disabled={modeBusy || !resetToken.trim() || newPassword.length < 8} sx={{ mt: 2 }}
                onClick={async () => {
                  setModeBusy(true); setFormError(null); setModeMsg(null);
                  try {
                    const { data } = await api.post<{ message: string }>("/auth/reset-password", {
                      token: resetToken.trim(), newPassword,
                    });
                    setModeMsg(data.message);
                    setResetToken(""); setNewPassword("");
                  } catch (e) {
                    setFormError((e as ApiError).message || "Could not reset password.");
                  } finally { setModeBusy(false); }
                }}
              >
                {modeBusy ? <CircularProgress size={22} /> : "Reset password"}
              </Button>
              <Button size="small" sx={{ mt: 1.5 }} onClick={() => { setAuthMode("login"); setFormError(null); setModeMsg(null); }}>
                Back to sign in
              </Button>
            </Box>
          )}
        </Paper>
      </Container>
    </Box>
  );
}