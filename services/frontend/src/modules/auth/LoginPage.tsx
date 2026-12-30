import { useEffect, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Navigate, useSearchParams } from "react-router-dom";
import {
  Alert, Box, Button, Checkbox, Chip, CircularProgress,
  FormControlLabel, IconButton, InputAdornment, Link, Paper,
  Stack, TextField, Typography,
} from "@mui/material";
import { login } from "./authApi";
import { api, type ApiError } from "../../shared/api";
import { useAuthStore, useIsAuthenticated } from "../../shared/authStore";
import { ROLE_HOME } from "../../shared/roles";
import { messageFor } from "../../shared/errorMessages";

const schema = z.object({
  email: z.string().trim().min(1, "Email is required").email("Enter a valid email address"),
  password: z.string().min(1, "Password is required"),
  rememberMe: z.boolean().optional(),
});
type FormValues = z.infer<typeof schema>;

type PolicyLink = { label: string; url: string };
type PublicBranding = {
  matched: boolean;
  universityName: string;
  pageTitle: string;
  loginTitle: string;
  loginHeading: string;
  loginSubheading: string;
  footerText: string;
  policyLinks: PolicyLink[];
};

const IIMTU_DEFAULT: PublicBranding = {
  matched: false,
  universityName: "IIMT University, Meerut",
  pageTitle: "Sign In — IIMT University Portal",
  loginTitle: "IIMT University Examination & Admissions",
  loginHeading: "Welcome Back!",
  loginSubheading: "Sign in to your university examination & academic account.",
  footerText: "© 2026 IIMT University, Meerut. All rights reserved.",
  policyLinks: [],
};

const HIGHLIGHTS = [
  {
    badge: "NAAC 'A' GRADE",
    title: "NAAC Accredited University",
    detail: "Recognised under UGC Section 2(f) & 12B for academic excellence & institutional integrity.",
  },
  {
    badge: "WURI 2026 #1 INDIA",
    title: "#1 Innovation University in India",
    detail: "Ranked #1 in India and #4 globally in WURI 2026 World University Rankings for Innovation.",
  },
  {
    badge: "IIRF 2025 #1 UP",
    title: "#1 Rising University in UP",
    detail: "Over 2,500+ recruiting partners, 30+ years of educational legacy, and industry-aligned learning.",
  },
  {
    badge: "LIVE PROCTORING",
    title: "Verified Digital Examinations",
    detail: "Guided room inspection, admit card verification, and secure live monitoring across campuses.",
  },
];

function safeHttpsLink(url: string | null | undefined): string | null {
  if (!url) return null;
  const trimmed = url.trim();
  return trimmed.startsWith("https://") ? trimmed : null;
}

function MailIcon() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <rect width="20" height="16" x="2" y="4" rx="2" />
      <path d="m22 7-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7" />
    </svg>
  );
}

function LockIcon() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <rect width="18" height="11" x="3" y="11" rx="2" ry="2" />
      <path d="M7 11V7a5 5 0 0 1 10 0v4" />
    </svg>
  );
}

function EyeIcon() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M2.062 12.348a1 1 0 0 1 0-.696 10.75 10.75 0 0 1 19.876 0 1 1 0 0 1 0 .696 10.75 10.75 0 0 1-19.876 0" />
      <circle cx="12" cy="12" r="3" />
    </svg>
  );
}

function EyeOffIcon() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M10.733 5.076a10.744 10.744 0 0 1 11.205 6.575 1 1 0 0 1 0 .696 10.747 10.747 0 0 1-1.444 2.49" />
      <path d="M14.084 14.158a3 3 0 0 1-4.242-4.242" />
      <path d="M17.479 17.499a10.75 10.75 0 0 1-15.417-5.151 1 1 0 0 1 0-.696 10.75 10.75 0 0 1 4.446-5.143" />
      <path d="m2 2 20 20" />
    </svg>
  );
}

function ArrowRightIcon() {
  return (
    <svg className="btn-arrow" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.1" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M5 12h14" />
      <path d="m12 5 7 7-7 7" />
    </svg>
  );
}

const inputSx = {
  "& .MuiOutlinedInput-root": {
    borderRadius: "10px",
    bgcolor: "rgba(249, 250, 251, 0.9)",
    transition: "background-color 180ms ease, box-shadow 180ms ease, border-color 180ms ease",
    "& fieldset": { borderColor: "#E5E7EB" },
    "&:hover fieldset": { borderColor: "#9CA3AF" },
    "&.Mui-focused": {
      bgcolor: "#FFFFFF",
      boxShadow: "0 0 0 3px rgba(200, 16, 46, 0.14)",
      "& fieldset": { borderColor: "#C8102E", borderWidth: "1.5px" },
    },
  },
  "& .MuiInputLabel-root.Mui-focused": { color: "#C8102E" },
};

export default function LoginPage() {
  const [params] = useSearchParams();
  const [branding, setBranding] = useState<PublicBranding>(IIMTU_DEFAULT);
  const [formError, setFormError] = useState<string | null>(null);
  const [showPassword, setShowPassword] = useState(false);
  const [authMode, setAuthMode] = useState<"login" | "forgot" | "reset">("login");
  const [forgotId, setForgotId] = useState("");
  const [resetToken, setResetToken] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [modeBusy, setModeBusy] = useState(false);
  const [modeMsg, setModeMsg] = useState<string | null>(null);
  const [activeHighlight, setActiveHighlight] = useState(0);

  const authed = useIsAuthenticated();
  const role = useAuthStore((s) => s.role);
  const setSession = useAuthStore((s) => s.setSession);

  const tenantParam = params.get("tenant");
  const resetTokenParam = params.get("resetToken");

  useEffect(() => {
    if (resetTokenParam && resetTokenParam.trim()) {
      setResetToken(resetTokenParam.trim());
      setAuthMode("reset");
    }
  }, [resetTokenParam]);

  useEffect(() => {
    const timer = window.setInterval(() => {
      setActiveHighlight((prev) => (prev + 1) % HIGHLIGHTS.length);
    }, 5000);
    return () => window.clearInterval(timer);
  }, []);

  useEffect(() => {
    let active = true;
    const host = window.location.hostname;
    api.get<PublicBranding>("/v1/public/branding", {
      params: { host, ...(tenantParam ? { tenant: tenantParam } : {}) },
    })
      .then(({ data }) => {
        if (!active) return;
        const next: PublicBranding = {
          ...IIMTU_DEFAULT,
          matched: Boolean(data?.matched),
          policyLinks: (data?.policyLinks ?? []).filter((l) => safeHttpsLink(l.url) !== null),
        };
        setBranding(next);
        document.title = IIMTU_DEFAULT.pageTitle;
      })
      .catch(() => {
        if (active) {
          setBranding(IIMTU_DEFAULT);
          document.title = IIMTU_DEFAULT.pageTitle;
        }
      });
    return () => { active = false; };
  }, [tenantParam]);

  const {
    register, handleSubmit, setError, formState: { errors, isSubmitting },
  } = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: { email: "", password: "", rememberMe: false },
  });

  const field = (name: "email" | "password") => {
    const { ref, ...rest } = register(name);
    return { inputRef: ref, ...rest };
  };

  if (authed && role) return <Navigate to={ROLE_HOME[role]} replace />;

  const reason = params.get("reason");
  const reasonText =
    reason === "expired" ? "Your session has expired. Please sign in again."
    : reason === "replaced" ? "You were signed out because this account was used on another device."
    : reason === "refreshed" ? "You were signed out because the page was refreshed. Please sign in again."
    : null;

  const onSubmit = async (values: FormValues) => {
    setFormError(null);
    try {
      const { token } = await login(values.email, values.password, Boolean(values.rememberMe));
      if (!setSession(token)) {
        setFormError("The server sent an unexpected response. Please try again.");
      }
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

  const selectedHighlight = HIGHLIGHTS[activeHighlight];

  return (
    <Box
      sx={{
        minHeight: "100vh",
        display: "grid",
        gridTemplateColumns: { xs: "1fr", lg: "1fr 460px" },
        fontFamily: '"Plus Jakarta Sans", "Inter", ui-sans-serif, system-ui, sans-serif',
        bgcolor: "#FFFFFF",
        color: "#18181B",
      }}
    >
      {/* Left Full-Bleed Campus Hero Panel (matching student.onlineiimtu.in/login) */}
      <Box
        component="aside"
        aria-label="IIMT University Campus Overview"
        sx={{
          position: "relative",
          minHeight: { xs: 280, lg: "100vh" },
          display: "flex",
          flexDirection: "column",
          justifyContent: "space-between",
          p: { xs: 3, sm: 4, lg: 6 },
          overflow: "hidden",
          color: "#FFFFFF",
        }}
      >
        {/* Official Aerial Campus Photo */}
        <Box
          component="img"
          src="/iimtu/login-banner.jpg"
          alt="IIMT University Meerut Campus"
          sx={{
            position: "absolute",
            inset: 0,
            width: "100%",
            height: "100%",
            objectFit: "cover",
            objectPosition: "center",
            zIndex: 0,
          }}
        />
        {/* Warm Dark Charcoal + Crimson Scrim */}
        <Box
          aria-hidden="true"
          sx={{
            position: "absolute",
            inset: 0,
            background: "linear-gradient(155deg, rgba(17,17,17,0.68) 0%, rgba(127,29,29,0.52) 55%, rgba(17,17,17,0.86) 100%)",
            zIndex: 1,
          }}
        />
        {/* Top-right 4x4 Crimson Dot Grid */}
        <Box
          aria-hidden="true"
          sx={{
            position: "absolute",
            top: 28,
            right: 28,
            display: { xs: "none", sm: "grid" },
            gridTemplateColumns: "repeat(4, 6px)",
            gap: "8px",
            opacity: 0.55,
            zIndex: 2,
          }}
        >
          {Array.from({ length: 16 }).map((_, idx) => (
            <Box key={idx} sx={{ width: 6, height: 6, borderRadius: "50%", bgcolor: "#EF2E24" }} />
          ))}
        </Box>

        {/* Top White Logo Pill (official C.D.O.E. / IIMT University logo) */}
        <Box sx={{ position: "relative", zIndex: 2 }}>
          <Box
            className="core-blur-in"
            sx={{
              display: "inline-flex",
              alignItems: "center",
              bgcolor: "rgba(255, 255, 255, 0.96)",
              px: 2,
              py: 1.15,
              borderRadius: 3,
              boxShadow: "0 12px 32px rgba(0, 0, 0, 0.25)",
              border: "1px solid rgba(255,255,255,0.8)",
            }}
          >
            <Box
              component="img"
              src="/iimtu/university-logo.webp"
              alt="IIMT University C.D.O.E. Logo"
              sx={{ height: { xs: 44, sm: 54 }, width: "auto", objectFit: "contain" }}
            />
          </Box>
        </Box>

        {/* Hero Headline + Interactive University Highlights Switcher */}
        <Box sx={{ position: "relative", zIndex: 2, maxWidth: 620, my: { xs: 2.5, lg: "auto" } }}>
          <Typography
            variant="h2"
            className="core-blur-in"
            sx={{
              fontWeight: 800,
              fontSize: { xs: "2rem", sm: "2.75rem", lg: "3.25rem" },
              lineHeight: 1.08,
              letterSpacing: "-0.03em",
              color: "#FFFFFF",
              textShadow: "0 4px 24px rgba(0,0,0,0.45)",
            }}
          >
            Your Future{" "}
            <Box component="span" sx={{ color: "#FF3B5C" }}>
              Starts Here.
            </Box>
          </Typography>
          <Typography
            sx={{
              mt: 1.75,
              color: "#F3F4F6",
              fontSize: { xs: "0.95rem", sm: "1.08rem" },
              lineHeight: 1.6,
              maxWidth: 520,
              textShadow: "0 2px 12px rgba(0,0,0,0.4)",
            }}
          >
            Welcome to the IIMT University Portal. Sign in to manage admissions, academic workflows, and verified online examinations.
          </Typography>

          {/* Interactive Accreditation & Highlights Selector */}
          <Box sx={{ display: { xs: "none", sm: "block" }, mt: 4 }}>
            <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap", mb: 1.75 }}>
              {HIGHLIGHTS.map((item, idx) => {
                const active = idx === activeHighlight;
                return (
                  <Chip
                    key={item.badge}
                    label={item.badge}
                    clickable
                    onClick={() => setActiveHighlight(idx)}
                    sx={{
                      fontWeight: 700,
                      fontSize: "0.72rem",
                      letterSpacing: "0.04em",
                      bgcolor: active ? "#C8102E" : "rgba(255,255,255,0.14)",
                      color: "#FFFFFF",
                      border: active ? "1px solid #FF3B5C" : "1px solid rgba(255,255,255,0.24)",
                      backdropFilter: "blur(8px)",
                      transition: "all 180ms ease",
                      "&:hover": { bgcolor: active ? "#991B1B" : "rgba(255,255,255,0.24)" },
                    }}
                  />
                );
              })}
            </Stack>

            <Box
              key={selectedHighlight.badge}
              className="emums-fade-in"
              sx={{
                p: 2,
                borderRadius: 3,
                bgcolor: "rgba(17, 17, 17, 0.72)",
                backdropFilter: "blur(14px)",
                border: "1px solid rgba(255, 255, 255, 0.16)",
                maxWidth: 480,
              }}
            >
              <Typography sx={{ fontWeight: 700, fontSize: "0.95rem", color: "#F4A22E" }}>
                {selectedHighlight.title}
              </Typography>
              <Typography variant="body2" sx={{ color: "rgba(255,255,255,0.88)", mt: 0.4, lineHeight: 1.5 }}>
                {selectedHighlight.detail}
              </Typography>
            </Box>
          </Box>
        </Box>

        {/* Bottom Campus Address */}
        <Box sx={{ position: "relative", zIndex: 2, display: { xs: "none", lg: "flex" }, alignItems: "center", justifyContent: "space-between" }}>
          <Typography variant="caption" sx={{ color: "rgba(255,255,255,0.82)", fontWeight: 500 }}>
            &ldquo;O&rdquo; Pocket, Ganga Nagar Colony, Mawana Road, Meerut, Uttar Pradesh
          </Typography>
          <Typography variant="caption" sx={{ color: "#F4A22E", fontWeight: 700 }}>
            Transforming Education System, Transforming Lives
          </Typography>
        </Box>
      </Box>

      {/* Right Authentication Panel (matching student.onlineiimtu.in/login) */}
      <Box
        component="main"
        sx={{
          display: "flex",
          flexDirection: "column",
          justifyContent: "center",
          alignItems: "center",
          px: { xs: 2, sm: 4 },
          py: { xs: 4, sm: 5 },
          bgcolor: "#F8F8FA",
          backgroundImage: "radial-gradient(#D4D4D8 1px, transparent 1px)",
          backgroundSize: "24px 24px",
          borderLeft: { lg: "1px solid #E5E7EB" },
        }}
      >
        <Paper
          elevation={0}
          className="core-blur-in"
          sx={{
            p: { xs: 3, sm: 4 },
            width: "100%",
            maxWidth: 380,
            bgcolor: "#FFFFFF",
            border: "1px solid #E5E7EB",
            borderRadius: "16px",
            boxShadow: "0 16px 40px rgba(24, 24, 27, 0.08)",
          }}
        >
          <Box sx={{ mb: 2.5 }}>
            <Typography
              variant="overline"
              sx={{
                color: "#C8102E",
                fontWeight: 700,
                letterSpacing: "0.08em",
                display: "inline-block",
                fontSize: "0.68rem",
                px: 1.15,
                py: 0.35,
                borderRadius: "999px",
                bgcolor: "#FEF2F2",
                border: "1px solid #FECACA",
                mb: 1.25,
              }}
            >
              {branding.loginTitle}
            </Typography>
            <Typography
              variant="h4"
              component="h1"
              sx={{
                fontWeight: 800,
                fontSize: "1.75rem",
                color: "#111827",
                letterSpacing: "-0.025em",
                lineHeight: 1.2,
              }}
            >
              {authMode === "login" ? (
                <>
                  Welcome <Box component="span" sx={{ color: "#C8102E" }}>Back!</Box>
                </>
              ) : authMode === "forgot" ? (
                "Reset Password"
              ) : (
                "New Password"
              )}
            </Typography>
            <Typography variant="body2" sx={{ color: "#6B7280", mt: 0.75, lineHeight: 1.5 }}>
              {authMode === "login"
                ? branding.loginSubheading
                : authMode === "forgot"
                  ? "Enter your registered email address and we'll send you a reset link."
                  : "Choose a strong password of at least 8 characters."}
            </Typography>
          </Box>

          {reasonText && <Alert severity="info" sx={{ mb: 2 }}>{reasonText}</Alert>}
          {formError && <Alert severity="error" role="alert" sx={{ mb: 2 }}>{formError}</Alert>}
          {modeMsg && <Alert severity="success" role="status" sx={{ mb: 2 }}>{modeMsg}</Alert>}

          {authMode === "login" ? (
            <Box component="form" noValidate onSubmit={handleSubmit(onSubmit)} aria-label="Sign in form">
              <TextField
                {...field("email")}
                label="Email Address"
                type="email"
                autoComplete="email"
                autoFocus
                fullWidth
                margin="normal"
                error={!!errors.email}
                helperText={errors.email?.message}
                sx={inputSx}
                slotProps={{
                  input: {
                    startAdornment: (
                      <InputAdornment position="start" sx={{ color: "#9CA3AF" }}>
                        <MailIcon />
                      </InputAdornment>
                    ),
                  },
                }}
              />
              <TextField
                {...field("password")}
                label="Password"
                type={showPassword ? "text" : "password"}
                autoComplete="current-password"
                fullWidth
                margin="normal"
                error={!!errors.password}
                helperText={errors.password?.message}
                sx={inputSx}
                slotProps={{
                  input: {
                    startAdornment: (
                      <InputAdornment position="start" sx={{ color: "#9CA3AF" }}>
                        <LockIcon />
                      </InputAdornment>
                    ),
                    endAdornment: (
                      <InputAdornment position="end">
                        <IconButton
                          aria-label={showPassword ? "Hide password" : "Show password"}
                          onClick={() => setShowPassword((prev) => !prev)}
                          edge="end"
                          sx={{
                            width: 38,
                            height: 38,
                            color: "#6B7280",
                            "&:hover": { color: "#111827", bgcolor: "#F3F4F6" },
                          }}
                        >
                          {showPassword ? <EyeOffIcon /> : <EyeIcon />}
                        </IconButton>
                      </InputAdornment>
                    ),
                  },
                }}
              />

              <Stack direction="row" sx={{ alignItems: "center", justifyContent: "space-between", mt: 0.5, mb: 0.5, gap: 1, flexWrap: "wrap" }}>
                <FormControlLabel
                  control={
                    <Checkbox
                      {...register("rememberMe")}
                      size="small"
                      sx={{ "&.Mui-checked": { color: "#C8102E" } }}
                    />
                  }
                  label={<Typography variant="body2" sx={{ color: "#374151", fontWeight: 500 }}>Remember me</Typography>}
                  sx={{ mr: 0 }}
                />
                <Button
                  size="small"
                  onClick={() => { setAuthMode("forgot"); setFormError(null); setModeMsg(null); }}
                  sx={{
                    color: "#C8102E",
                    fontWeight: 600,
                    textTransform: "none",
                    px: 0.75,
                    minHeight: 34,
                    "&:hover": { bgcolor: "#FEF2F2" },
                  }}
                >
                  Forgot Password?
                </Button>
              </Stack>

              <Button
                type="submit"
                variant="contained"
                size="large"
                fullWidth
                disabled={isSubmitting}
                sx={{
                  mt: 1.75,
                  py: 1.3,
                  minHeight: 46,
                  borderRadius: "10px",
                  fontWeight: 700,
                  fontSize: "0.95rem",
                  display: "flex",
                  alignItems: "center",
                  gap: 1,
                  bgcolor: "#C8102E",
                  color: "#FFFFFF",
                  boxShadow: "0 6px 18px rgba(200, 16, 46, 0.28)",
                  transition: "all 200ms cubic-bezier(0.22, 1, 0.36, 1)",
                  "& .btn-arrow": { transition: "transform 200ms ease" },
                  "&:hover": {
                    bgcolor: "#991B1B",
                    boxShadow: "0 10px 24px rgba(153, 27, 27, 0.36)",
                    "& .btn-arrow": { transform: "translateX(4px)" },
                  },
                }}
              >
                {isSubmitting ? <CircularProgress size={22} color="inherit" /> : (<>Sign In <ArrowRightIcon /></>)}
              </Button>

              {/* University Quick Info Box matching student.onlineiimtu.in */}
              <Box
                sx={{
                  mt: 2.5,
                  p: 1.75,
                  borderRadius: 2.5,
                  bgcolor: "#FEF2F2",
                  border: "1px solid #FECACA",
                  display: "flex",
                  alignItems: "center",
                  justifyContent: "space-between",
                  gap: 1,
                }}
              >
                <Box>
                  <Typography variant="caption" sx={{ fontWeight: 700, color: "#991B1B", display: "block" }}>
                    IIMT Admissions 2026-27
                  </Typography>
                  <Typography variant="caption" sx={{ color: "#52525B", display: "block" }}>
                    Need help or campus information?
                  </Typography>
                </Box>
                <Link
                  href="https://iimtu.edu.in/"
                  target="_blank"
                  rel="noopener noreferrer"
                  underline="none"
                  sx={{
                    fontSize: "0.75rem",
                    fontWeight: 700,
                    color: "#C8102E",
                    whiteSpace: "nowrap",
                    "&:hover": { textDecoration: "underline" },
                  }}
                >
                  Visit Site →
                </Link>
              </Box>
            </Box>
          ) : authMode === "forgot" ? (
            <Box>
              <TextField
                label="Email Address"
                type="email"
                autoComplete="email"
                fullWidth
                margin="normal"
                value={forgotId}
                onChange={(e) => setForgotId(e.target.value)}
                sx={inputSx}
                slotProps={{
                  input: {
                    startAdornment: (
                      <InputAdornment position="start" sx={{ color: "#9CA3AF" }}>
                        <MailIcon />
                      </InputAdornment>
                    ),
                  },
                }}
              />
              <Button
                variant="contained"
                fullWidth
                disabled={modeBusy || !forgotId.trim()}
                sx={{ mt: 2, py: 1.3, minHeight: 46, borderRadius: "10px", fontWeight: 700, bgcolor: "#C8102E", "&:hover": { bgcolor: "#991B1B" } }}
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
                {modeBusy ? <CircularProgress size={22} color="inherit" /> : "Send Reset Link"}
              </Button>
              <Button size="small" sx={{ mt: 1.5, color: "#52525B" }} onClick={() => { setAuthMode("login"); setFormError(null); setModeMsg(null); }}>
                ← Back to sign in
              </Button>
            </Box>
          ) : (
            <Box>
              <TextField
                label="New Password (min 8 characters)"
                type="password"
                autoComplete="new-password"
                fullWidth
                margin="normal"
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                sx={inputSx}
              />
              <TextField
                label="Confirm Password"
                type="password"
                autoComplete="new-password"
                fullWidth
                margin="normal"
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                error={confirmPassword.length > 0 && confirmPassword !== newPassword}
                helperText={confirmPassword.length > 0 && confirmPassword !== newPassword ? "Passwords do not match" : undefined}
                sx={inputSx}
              />
              <Button
                variant="contained"
                fullWidth
                disabled={modeBusy || !resetToken.trim() || newPassword.length < 8 || confirmPassword !== newPassword}
                sx={{ mt: 2, py: 1.3, minHeight: 46, borderRadius: "10px", fontWeight: 700, bgcolor: "#C8102E", "&:hover": { bgcolor: "#991B1B" } }}
                onClick={async () => {
                  setModeBusy(true); setFormError(null); setModeMsg(null);
                  try {
                    const { data } = await api.post<{ message: string }>("/auth/reset-password", {
                      token: resetToken.trim(), newPassword,
                    });
                    setModeMsg(data.message);
                    setResetToken(""); setNewPassword(""); setConfirmPassword("");
                  } catch (e) {
                    setFormError((e as ApiError).message || "Could not reset password.");
                  } finally { setModeBusy(false); }
                }}
              >
                {modeBusy ? <CircularProgress size={22} color="inherit" /> : "Reset Password"}
              </Button>
              <Button size="small" sx={{ mt: 1.5, color: "#52525B" }} onClick={() => { setAuthMode("login"); setFormError(null); setModeMsg(null); }}>
                ← Back to sign in
              </Button>
            </Box>
          )}
        </Paper>

        <Stack direction="row" spacing={2} useFlexGap sx={{ flexWrap: "wrap", justifyContent: "center", mt: 3 }}>
          <Typography variant="caption" sx={{ color: "#6B7280", fontWeight: 500 }}>
            {branding.footerText}
          </Typography>
          {branding.policyLinks.map((link) => (
            <Link key={link.url} href={link.url} target="_blank" rel="noopener noreferrer" variant="caption" underline="hover" sx={{ color: "#C8102E" }}>
              {link.label}
            </Link>
          ))}
        </Stack>
      </Box>
    </Box>
  );
}
