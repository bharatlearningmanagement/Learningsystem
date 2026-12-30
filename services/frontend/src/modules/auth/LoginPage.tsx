import { useEffect, useRef, useState, type KeyboardEvent, type MouseEvent, type WheelEvent } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Navigate, useSearchParams } from "react-router-dom";
import {
  Alert, Box, Button, Checkbox, CircularProgress,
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

const DISPLAY_FONT = '"Outfit", "Plus Jakarta Sans", ui-sans-serif, system-ui, sans-serif';
const CYCLE_MS = 6000;

const HIGHLIGHTS = [
  {
    badge: "NAAC 'A' GRADE",
    eyebrow: "ACADEMIC EXCELLENCE",
    heroLead: "Your Future",
    heroAccent: "Starts Here.",
    title: "NAAC Accredited University",
    detail: "Recognised under UGC Section 2(f) & 12B for academic excellence & institutional integrity.",
    metric: "A",
    metricLabel: "NAAC GRADE",
    subMetric: "UGC 2(f) & 12B",
    subLabel: "RECOGNISED STATUS",
    wordmark: "IIMTU",
    camera: { scale: 1.07, tx: 0, ty: 0, origin: "50% 52%", filter: "saturate(1.08) contrast(1.05)" },
    wordmarkShift: { y: 0, scale: 1, opacity: 1 },
  },
  {
    badge: "WURI 2026 #1 INDIA",
    eyebrow: "GLOBAL INNOVATION",
    heroLead: "Your Ambition",
    heroAccent: "Goes Global.",
    title: "#1 Innovation University in India",
    detail: "Ranked #1 in India and #4 globally in WURI 2026 World University Rankings for Innovation.",
    metric: "#1",
    metricLabel: "INDIA RANKING",
    subMetric: "#4 GLOBAL",
    subLabel: "WURI 2026 INNOVATION",
    wordmark: "INNOVATE",
    camera: { scale: 1.38, tx: 1.2, ty: -14, origin: "50% 72%", filter: "saturate(1.14) contrast(1.08)" },
    wordmarkShift: { y: -22, scale: 0.94, opacity: 0.95 },
  },
  {
    badge: "IIRF 2025 #1 UP",
    eyebrow: "CAREER OUTCOMES",
    heroLead: "Your Career",
    heroAccent: "Takes Flight.",
    title: "#1 Rising University in UP",
    detail: "Over 2,500+ recruiting partners, 30+ years of educational legacy, and industry-aligned learning.",
    metric: "2,500+",
    metricLabel: "RECRUITING PARTNERS",
    subMetric: "30+ YRS",
    subLabel: "EDUCATIONAL LEGACY",
    wordmark: "LEGACY",
    camera: { scale: 1.28, tx: 9, ty: -3, origin: "24% 48%", filter: "saturate(1.1) contrast(1.06)" },
    wordmarkShift: { y: -10, scale: 0.97, opacity: 0.95 },
  },
  {
    badge: "LIVE PROCTORING",
    eyebrow: "SECURE EXAMS",
    heroLead: "Every Exam",
    heroAccent: "Stays Verified.",
    title: "Verified Digital Examinations",
    detail: "Guided room inspection, admit card verification, and secure live monitoring across campuses.",
    metric: "24/7",
    metricLabel: "VERIFIED MONITORING",
    subMetric: "AI CHECK",
    subLabel: "GUIDED INSPECTION",
    wordmark: "EXAMINE",
    camera: { scale: 1.3, tx: -8.5, ty: -3.5, origin: "76% 48%", filter: "saturate(1.05) contrast(1.09)" },
    wordmarkShift: { y: 10, scale: 0.95, opacity: 0.95 },
  },
];

const MARQUEE_ITEMS = [
  "NAAC 'A' GRADE ACCREDITED",
  "WURI 2026 #1 IN INDIA",
  "RANKED #4 GLOBALLY",
  "IIRF 2025 #1 RISING UNIVERSITY IN UP",
  "2,500+ RECRUITING PARTNERS",
  "30+ YEARS OF LEGACY",
  "UGC 2(f) & 12B RECOGNISED",
  "LIVE AI PROCTORING",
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

function ShieldCheckIcon() {
  return (
    <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z" />
      <path d="m9 12 2 2 4-4" />
    </svg>
  );
}

function AwardIcon() {
  return (
    <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <circle cx="12" cy="8" r="6" />
      <path d="M15.477 12.89 17 22l-5-3-5 3 1.523-9.11" />
    </svg>
  );
}

function EyePulseIcon() {
  return (
    <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M2.062 12.348a1 1 0 0 1 0-.696 10.75 10.75 0 0 1 19.876 0 1 1 0 0 1 0 .696 10.75 10.75 0 0 1-19.876 0" />
      <circle cx="12" cy="12" r="3" />
    </svg>
  );
}

function ChevronLeftIcon() {
  return (
    <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.3" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="m15 18-6-6 6-6" />
    </svg>
  );
}

function ChevronRightIcon() {
  return (
    <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.3" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="m9 18 6-6-6-6" />
    </svg>
  );
}

function PauseIcon() {
  return (
    <svg width="12" height="12" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
      <rect x="6" y="4" width="4" height="16" rx="1" />
      <rect x="14" y="4" width="4" height="16" rx="1" />
    </svg>
  );
}

function PlayIcon() {
  return (
    <svg width="12" height="12" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
      <path d="M6 4.75a1 1 0 0 1 1.52-.85l11.5 7.25a1 1 0 0 1 0 1.7l-11.5 7.25A1 1 0 0 1 6 19.25V4.75Z" />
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
  const [isHoverPaused, setIsHoverPaused] = useState(false);
  const [isManualPaused, setIsManualPaused] = useState(false);
  const [parallax, setParallax] = useState({ x: 0, y: 0, spotX: 50, spotY: 45 });
  const lastWheelRef = useRef(0);
  const isHeroPaused = isHoverPaused || isManualPaused;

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
    if (isHeroPaused) return;
    const timer = window.setInterval(() => {
      setActiveHighlight((prev) => (prev + 1) % HIGHLIGHTS.length);
    }, CYCLE_MS);
    return () => window.clearInterval(timer);
  }, [isHeroPaused, activeHighlight]);

  const stepHighlight = (dir: 1 | -1) => {
    setActiveHighlight((prev) => (prev + dir + HIGHLIGHTS.length) % HIGHLIGHTS.length);
  };

  const handleHeroMouseMove = (e: MouseEvent<HTMLElement>) => {
    const rect = e.currentTarget.getBoundingClientRect();
    const nx = (e.clientX - rect.left) / rect.width;
    const ny = (e.clientY - rect.top) / rect.height;
    setParallax({
      x: (nx - 0.5) * 2,
      y: (ny - 0.5) * 2,
      spotX: nx * 100,
      spotY: ny * 100,
    });
  };

  const handleHeroMouseLeave = () => {
    setIsHoverPaused(false);
    setParallax({ x: 0, y: 0, spotX: 50, spotY: 45 });
  };

  const handleHeroWheel = (e: WheelEvent<HTMLElement>) => {
    if (Math.abs(e.deltaY) < 18) return;
    const now = Date.now();
    if (now - lastWheelRef.current < 550) return;
    lastWheelRef.current = now;
    stepHighlight(e.deltaY > 0 ? 1 : -1);
  };

  const handleHeroKeyDown = (e: KeyboardEvent<HTMLElement>) => {
    if (e.target !== e.currentTarget) return;
    if (e.key === "ArrowRight" || e.key === "ArrowDown") {
      e.preventDefault();
      stepHighlight(1);
    } else if (e.key === "ArrowLeft" || e.key === "ArrowUp") {
      e.preventDefault();
      stepHighlight(-1);
    } else if (e.key === " ") {
      e.preventDefault();
      setIsManualPaused((prev) => !prev);
    }
  };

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
      {/* Left Full-Bleed Campus Hero Panel (Flagship Hushwave-inspired showcase) */}
      <Box
        component="aside"
        aria-label="IIMT University Campus Overview"
        aria-roledescription="carousel"
        tabIndex={0}
        onMouseMove={handleHeroMouseMove}
        onMouseEnter={() => setIsHoverPaused(true)}
        onMouseLeave={handleHeroMouseLeave}
        onWheel={handleHeroWheel}
        onKeyDown={handleHeroKeyDown}
        sx={{
          position: "relative",
          minHeight: { xs: 420, lg: "100vh" },
          display: "flex",
          flexDirection: "column",
          justifyContent: "space-between",
          px: { xs: 2.5, sm: 4, lg: 6 },
          pt: { xs: 2.5, sm: 4, lg: 5 },
          pb: 0,
          overflow: "hidden",
          color: "#FFFFFF",
          bgcolor: "#070709",
          userSelect: "none",
          outline: "none",
          "&:focus-visible": {
            boxShadow: "inset 0 0 0 2px rgba(244, 162, 46, 0.7)",
          },
        }}
      >
        {/* Camera Choreography Layer (stage zoom/pan + pointer depth parallax) */}
        <Box
          aria-hidden="true"
          sx={{
            position: "absolute",
            inset: -28,
            zIndex: 0,
            transformOrigin: selectedHighlight.camera.origin,
            transform: `translate3d(${selectedHighlight.camera.tx - parallax.x * 1.5}%, ${selectedHighlight.camera.ty - parallax.y * 1.5}%, 0) scale(${selectedHighlight.camera.scale})`,
            transition: "transform 1650ms cubic-bezier(0.22, 1, 0.36, 1)",
            willChange: "transform",
          }}
        >
          <Box
            component="img"
            src="/iimtu/login-banner.jpg"
            alt="IIMT University Meerut Campus"
            className="iimtu-ken-burns"
            sx={{
              width: "100%",
              height: "100%",
              objectFit: "cover",
              objectPosition: "center",
              filter: selectedHighlight.camera.filter,
              transition: "filter 1200ms ease",
            }}
          />
        </Box>

        {/* Cinematic Dark Studio Scrim + Rich Crimson Vignette */}
        <Box
          aria-hidden="true"
          sx={{
            position: "absolute",
            inset: 0,
            background: "radial-gradient(ellipse at 32% 42%, rgba(15,15,18,0.2) 0%, rgba(9,9,11,0.68) 65%, rgba(6,6,8,0.94) 100%)",
            zIndex: 1,
            pointerEvents: "none",
          }}
        />
        <Box
          aria-hidden="true"
          sx={{
            position: "absolute",
            inset: 0,
            background: "linear-gradient(155deg, rgba(12,12,15,0.6) 0%, rgba(127,29,29,0.42) 52%, rgba(7,7,9,0.92) 100%)",
            zIndex: 1,
            pointerEvents: "none",
          }}
        />

        {/* Subtle Diagonal Cinematic Light Sweep */}
        <Box
          aria-hidden="true"
          sx={{
            position: "absolute",
            inset: 0,
            overflow: "hidden",
            zIndex: 1,
            pointerEvents: "none",
          }}
        >
          <Box
            className="iimtu-light-sweep"
            sx={{
              position: "absolute",
              top: "-20%",
              bottom: "-20%",
              width: "34%",
              background: "linear-gradient(90deg, transparent 0%, rgba(255,255,255,0.28) 50%, transparent 100%)",
            }}
          />
        </Box>

        {/* Cursor-Tracking Radial Studio Spotlight */}
        <Box
          aria-hidden="true"
          className="iimtu-spotlight"
          sx={{
            position: "absolute",
            inset: 0,
            background: `radial-gradient(520px circle at ${parallax.spotX}% ${parallax.spotY}%, rgba(239, 46, 36, 0.25), rgba(244, 162, 46, 0.08) 40%, transparent 72%)`,
            zIndex: 1,
            pointerEvents: "none",
            transition: "background 220ms ease-out",
          }}
        />

        {/* Giant Hollow-Stroke Display Wordmark (Hushwave editorial signature) */}
        <Box
          aria-hidden="true"
          sx={{
            position: "absolute",
            inset: 0,
            display: { xs: "none", sm: "flex" },
            alignItems: "center",
            justifyContent: "center",
            overflow: "hidden",
            zIndex: 1,
            pointerEvents: "none",
            maskImage: "linear-gradient(180deg, rgba(0,0,0,0.85) 0%, rgba(0,0,0,0.45) 70%, transparent 100%)",
            WebkitMaskImage: "linear-gradient(180deg, rgba(0,0,0,0.85) 0%, rgba(0,0,0,0.45) 70%, transparent 100%)",
          }}
        >
          <Typography
            key={selectedHighlight.wordmark}
            className="iimtu-hud-in"
            sx={{
              fontFamily: DISPLAY_FONT,
              fontWeight: 900,
              fontSize: { sm: "clamp(3.6rem, 8.6vw, 9.25rem)" },
              letterSpacing: "0.09em",
              lineHeight: 0.9,
              color: "rgba(255, 255, 255, 0.04)",
              WebkitTextStroke: "1.5px rgba(255, 255, 255, 0.22)",
              opacity: selectedHighlight.wordmarkShift.opacity,
              transform: `translate3d(${parallax.x * 18}px, ${selectedHighlight.wordmarkShift.y + parallax.y * 12}px, 0) scale(${selectedHighlight.wordmarkShift.scale})`,
              transition: "transform 1100ms cubic-bezier(0.22, 1, 0.36, 1), opacity 800ms ease",
              whiteSpace: "nowrap",
            }}
          >
            {selectedHighlight.wordmark}
          </Typography>
        </Box>

        {/* Left Vertical Chapter Progress Rail */}
        <Stack
          spacing={1}
          aria-hidden="true"
          sx={{
            position: "absolute",
            left: { lg: 20 },
            top: "50%",
            transform: "translateY(-50%)",
            zIndex: 3,
            display: { xs: "none", lg: "flex" },
          }}
        >
          {HIGHLIGHTS.map((item, idx) => {
            const active = idx === activeHighlight;
            return (
              <Box
                key={`rail-${item.badge}`}
                component="button"
                type="button"
                tabIndex={-1}
                onClick={() => setActiveHighlight(idx)}
                sx={{
                  width: 3,
                  height: active ? 34 : 14,
                  p: 0,
                  border: "none",
                  borderRadius: "999px",
                  cursor: "pointer",
                  bgcolor: active ? "#F4A22E" : "rgba(255,255,255,0.28)",
                  boxShadow: active ? "0 0 12px rgba(244,162,46,0.75)" : "none",
                  transition: "height 320ms cubic-bezier(0.22, 1, 0.36, 1), background-color 220ms ease",
                  "&:hover": { bgcolor: active ? "#F4A22E" : "rgba(255,255,255,0.65)" },
                }}
              />
            );
          })}
        </Stack>

        {/* Top-right 4x4 Crimson Dot Grid (foreground parallax layer) */}
        <Box
          aria-hidden="true"
          sx={{
            position: "absolute",
            top: 28,
            right: 28,
            display: { xs: "none", sm: "grid" },
            gridTemplateColumns: "repeat(4, 6px)",
            gap: "8px",
            opacity: 0.72,
            zIndex: 2,
            transform: `translate3d(${parallax.x * 11}px, ${parallax.y * 11}px, 0)`,
            transition: "transform 600ms cubic-bezier(0.16, 1, 0.3, 1)",
          }}
        >
          {Array.from({ length: 16 }).map((_, idx) => (
            <Box key={idx} sx={{ width: 6, height: 6, borderRadius: "50%", bgcolor: idx % 5 === 0 ? "#F4A22E" : "#EF2E24" }} />
          ))}
        </Box>

        {/* Top Row: Official Logo Pill + Accessible Media Controller */}
        <Stack direction="row" sx={{ position: "relative", zIndex: 2, alignItems: "center", justifyContent: "space-between", gap: 2 }}>
          <Box
            className="core-blur-in"
            sx={{
              display: "inline-flex",
              alignItems: "center",
              bgcolor: "rgba(255, 255, 255, 0.96)",
              px: { xs: 1.5, sm: 2 },
              py: { xs: 0.85, sm: 1.05 },
              borderRadius: 3,
              boxShadow: "0 12px 32px rgba(0, 0, 0, 0.38)",
              border: "1px solid rgba(255,255,255,0.85)",
            }}
          >
            <Box
              component="img"
              src="/iimtu/university-logo.webp"
              alt="IIMT University C.D.O.E. Logo"
              sx={{ height: { xs: 36, sm: 48 }, width: "auto", objectFit: "contain" }}
            />
          </Box>

          <Stack
            direction="row"
            spacing={0.5}
            sx={{
              alignItems: "center",
              p: 0.5,
              borderRadius: "999px",
              bgcolor: "rgba(10, 10, 12, 0.62)",
              backdropFilter: "blur(14px)",
              border: "1px solid rgba(255,255,255,0.16)",
              boxShadow: "0 8px 24px rgba(0,0,0,0.3)",
              mr: { sm: 9, lg: 9 },
            }}
          >
            <IconButton
              size="small"
              aria-label="Previous highlight"
              onClick={() => stepHighlight(-1)}
              sx={{ width: 28, height: 28, color: "rgba(255,255,255,0.82)", "&:hover": { bgcolor: "rgba(255,255,255,0.14)", color: "#FFFFFF" } }}
            >
              <ChevronLeftIcon />
            </IconButton>

            <Stack direction="row" spacing={0.85} sx={{ alignItems: "center", px: 0.75 }} aria-live="polite">
              <Box
                className={isHeroPaused ? undefined : "iimtu-live-dot"}
                sx={{
                  width: 7,
                  height: 7,
                  borderRadius: "50%",
                  bgcolor: isHeroPaused ? "#F4A22E" : "#EF2E24",
                  boxShadow: isHeroPaused ? "0 0 10px #F4A22E" : "0 0 10px #EF2E24",
                }}
              />
              <Typography sx={{ fontFamily: DISPLAY_FONT, fontSize: "0.72rem", fontWeight: 700, letterSpacing: "0.14em", color: "#FFFFFF", fontVariantNumeric: "tabular-nums" }}>
                0{activeHighlight + 1} / 0{HIGHLIGHTS.length}
              </Typography>
            </Stack>

            <IconButton
              size="small"
              aria-label={isManualPaused ? "Play slideshow" : "Pause slideshow"}
              aria-pressed={isManualPaused}
              onClick={() => setIsManualPaused((prev) => !prev)}
              sx={{ width: 28, height: 28, color: isManualPaused ? "#F4A22E" : "rgba(255,255,255,0.82)", "&:hover": { bgcolor: "rgba(255,255,255,0.14)", color: "#FFFFFF" } }}
            >
              {isManualPaused ? <PlayIcon /> : <PauseIcon />}
            </IconButton>

            <IconButton
              size="small"
              aria-label="Next highlight"
              onClick={() => stepHighlight(1)}
              sx={{ width: 28, height: 28, color: "rgba(255,255,255,0.82)", "&:hover": { bgcolor: "rgba(255,255,255,0.14)", color: "#FFFFFF" } }}
            >
              <ChevronRightIcon />
            </IconButton>
          </Stack>
        </Stack>

        {/* Middle/Hero Content: Left Headline + Right Stacked Glass Metric Cards */}
        <Box
          sx={{
            position: "relative",
            zIndex: 2,
            display: "grid",
            gridTemplateColumns: { xs: "1fr", lg: "minmax(0, 1fr) 204px" },
            alignItems: "end",
            gap: { xs: 2.5, lg: 3, xl: 4 },
            my: { xs: 2.5, lg: "auto" },
            pl: { lg: 2.5 },
          }}
        >
          <Box sx={{ maxWidth: 620 }}>
            <Box
              key={`eyebrow-${selectedHighlight.badge}`}
              className="iimtu-hud-in"
              sx={{
                display: "inline-flex",
                alignItems: "center",
                gap: 1,
                px: 1.25,
                py: 0.45,
                mb: 1.75,
                borderRadius: "999px",
                bgcolor: "rgba(244, 162, 46, 0.14)",
                border: "1px solid rgba(244, 162, 46, 0.4)",
                backdropFilter: "blur(8px)",
              }}
            >
              <Box sx={{ width: 5, height: 5, borderRadius: "50%", bgcolor: "#F4A22E" }} />
              <Typography sx={{ fontSize: "0.68rem", fontWeight: 700, letterSpacing: "0.18em", color: "#FBD38D" }}>
                {selectedHighlight.eyebrow}
              </Typography>
            </Box>

            <Typography
              key={`headline-${selectedHighlight.badge}`}
              variant="h2"
              className="iimtu-hud-in"
              sx={{
                fontFamily: DISPLAY_FONT,
                fontWeight: 800,
                fontSize: { xs: "2.25rem", sm: "3rem", lg: "3.75rem" },
                lineHeight: 1.02,
                letterSpacing: "-0.035em",
                color: "#FFFFFF",
                textShadow: "0 10px 36px rgba(0,0,0,0.52)",
              }}
            >
              {selectedHighlight.heroLead}
              <Box component="br" />
              <Box component="span" className="iimtu-gradient-text">
                {selectedHighlight.heroAccent}
              </Box>
            </Typography>

            <Typography
              sx={{
                mt: 1.75,
                color: "rgba(243, 244, 246, 0.9)",
                fontSize: { xs: "0.92rem", sm: "1.04rem" },
                lineHeight: 1.58,
                maxWidth: 490,
                textShadow: "0 2px 14px rgba(0,0,0,0.5)",
              }}
            >
              Sign in to the unified IIMT University Portal for admissions, academic workflows, and verified live examinations.
            </Typography>

            {/* Mobile/Tablet Compact Glass KPI Strip */}
            <Stack
              direction="row"
              spacing={1.25}
              sx={{ display: { xs: "flex", lg: "none" }, mt: 2.25, flexWrap: "wrap", gap: 1 }}
            >
              <Box
                sx={{
                  px: 1.5,
                  py: 0.9,
                  borderRadius: 2.5,
                  bgcolor: "rgba(10, 10, 12, 0.62)",
                  backdropFilter: "blur(12px)",
                  border: "1px solid rgba(255,255,255,0.2)",
                }}
              >
                <Typography sx={{ fontFamily: DISPLAY_FONT, fontWeight: 800, fontSize: "1.25rem", lineHeight: 1.05, color: "#FFFFFF" }}>
                  {selectedHighlight.metric}
                </Typography>
                <Typography sx={{ fontSize: "0.6rem", fontWeight: 700, letterSpacing: "0.12em", color: "#F4A22E", mt: 0.2 }}>
                  {selectedHighlight.metricLabel}
                </Typography>
              </Box>
              <Box
                sx={{
                  px: 1.5,
                  py: 0.9,
                  borderRadius: 2.5,
                  bgcolor: "rgba(10, 10, 12, 0.52)",
                  backdropFilter: "blur(12px)",
                  border: "1px solid rgba(255,255,255,0.14)",
                }}
              >
                <Typography sx={{ fontFamily: DISPLAY_FONT, fontWeight: 800, fontSize: "1.05rem", lineHeight: 1.15, color: "#FFFFFF" }}>
                  {selectedHighlight.subMetric}
                </Typography>
                <Typography sx={{ fontSize: "0.6rem", fontWeight: 700, letterSpacing: "0.12em", color: "rgba(255,255,255,0.68)", mt: 0.2 }}>
                  {selectedHighlight.subLabel}
                </Typography>
              </Box>
            </Stack>

            {/* Interactive Chapter Switcher with Animated Progress Line */}
            <Box sx={{ display: { xs: "none", sm: "block" }, mt: 3.5 }}>
              <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: "wrap", mb: 1.75 }}>
                {HIGHLIGHTS.map((item, idx) => {
                  const active = idx === activeHighlight;
                  return (
                    <Box
                      component="button"
                      type="button"
                      key={item.badge}
                      onClick={() => setActiveHighlight(idx)}
                      aria-pressed={active}
                      sx={{
                        position: "relative",
                        overflow: "hidden",
                        cursor: "pointer",
                        px: 1.5,
                        py: 0.72,
                        borderRadius: "999px",
                        fontFamily: "inherit",
                        fontWeight: 700,
                        fontSize: "0.68rem",
                        letterSpacing: "0.06em",
                        color: active ? "#FFFFFF" : "rgba(255,255,255,0.78)",
                        bgcolor: active ? "rgba(200, 16, 46, 0.9)" : "rgba(12, 12, 14, 0.48)",
                        border: active ? "1px solid rgba(255, 92, 117, 0.8)" : "1px solid rgba(255,255,255,0.2)",
                        backdropFilter: "blur(10px)",
                        boxShadow: active ? "0 6px 20px rgba(200, 16, 46, 0.38)" : "none",
                        transition: "all 220ms cubic-bezier(0.22, 1, 0.36, 1)",
                        "&:hover": {
                          bgcolor: active ? "rgba(153, 27, 27, 0.96)" : "rgba(255,255,255,0.18)",
                          color: "#FFFFFF",
                        },
                      }}
                    >
                      {item.badge}
                      {active && !isHeroPaused && (
                        <Box
                          key={`prog-${activeHighlight}`}
                          className="iimtu-progress-bar"
                          sx={{
                            position: "absolute",
                            left: 0,
                            right: 0,
                            bottom: 0,
                            height: 2,
                            bgcolor: "#F4A22E",
                          }}
                        />
                      )}
                    </Box>
                  );
                })}
              </Stack>

              <Box
                key={`card-${selectedHighlight.badge}`}
                className="iimtu-hud-in"
                sx={{
                  position: "relative",
                  overflow: "hidden",
                  p: 2.1,
                  borderRadius: 3,
                  bgcolor: "rgba(10, 10, 12, 0.64)",
                  backdropFilter: "blur(18px)",
                  border: "1px solid rgba(255, 255, 255, 0.16)",
                  boxShadow: "0 18px 44px rgba(0, 0, 0, 0.4), inset 0 1px 0 rgba(255,255,255,0.16)",
                  maxWidth: 480,
                }}
              >
                <Box
                  aria-hidden="true"
                  sx={{
                    position: "absolute",
                    top: 0,
                    left: 0,
                    width: 96,
                    height: 2,
                    background: "linear-gradient(90deg, #EF2E24 0%, #F4A22E 100%)",
                  }}
                />
                <Typography sx={{ fontFamily: DISPLAY_FONT, fontWeight: 700, fontSize: "1.02rem", color: "#FFFFFF", letterSpacing: "-0.01em" }}>
                  {selectedHighlight.title}
                </Typography>
                <Typography variant="body2" sx={{ color: "rgba(255,255,255,0.8)", mt: 0.4, lineHeight: 1.52 }}>
                  {selectedHighlight.detail}
                </Typography>
              </Box>
            </Box>
          </Box>

          {/* Stacked Glassmorphic Metric Cards (Hushwave right-rail HUD) */}
          <Stack
            spacing={1.5}
            sx={{
              display: { xs: "none", lg: "flex" },
              transform: `translate3d(${parallax.x * 12}px, ${parallax.y * 8}px, 0)`,
              transition: "transform 600ms cubic-bezier(0.16, 1, 0.3, 1)",
            }}
          >
            <Box
              key={`sub-${selectedHighlight.badge}`}
              className="iimtu-hud-in"
              sx={{
                position: "relative",
                overflow: "hidden",
                p: 2,
                borderRadius: 3,
                bgcolor: "rgba(10, 10, 12, 0.56)",
                backdropFilter: "blur(18px)",
                border: "1px solid rgba(255, 255, 255, 0.16)",
                boxShadow: "0 14px 36px rgba(0, 0, 0, 0.36), inset 0 1px 0 rgba(255,255,255,0.2)",
              }}
            >
              <Typography sx={{ fontFamily: DISPLAY_FONT, fontSize: "1.1rem", fontWeight: 800, color: "#FFFFFF", letterSpacing: "-0.01em" }}>
                {selectedHighlight.subMetric}
              </Typography>
              <Typography sx={{ fontSize: "0.61rem", fontWeight: 700, letterSpacing: "0.14em", color: "rgba(255,255,255,0.65)", mt: 0.35 }}>
                {selectedHighlight.subLabel}
              </Typography>
            </Box>

            <Box
              key={`kpi-${selectedHighlight.badge}`}
              className="iimtu-hud-in"
              sx={{
                position: "relative",
                overflow: "hidden",
                p: 2.25,
                borderRadius: 3,
                background: "linear-gradient(150deg, rgba(20, 14, 16, 0.72) 0%, rgba(10, 10, 12, 0.68) 100%)",
                backdropFilter: "blur(20px)",
                border: "1px solid rgba(255, 255, 255, 0.22)",
                boxShadow: "0 20px 46px rgba(0, 0, 0, 0.48), inset 0 1px 0 rgba(255,255,255,0.28)",
              }}
            >
              <Box
                aria-hidden="true"
                sx={{
                  position: "absolute",
                  top: 0,
                  right: 0,
                  width: 72,
                  height: 72,
                  background: "radial-gradient(circle, rgba(244,162,46,0.24) 0%, transparent 70%)",
                  pointerEvents: "none",
                }}
              />
              <Typography sx={{ fontFamily: DISPLAY_FONT, fontSize: "2.35rem", fontWeight: 800, color: "#FFFFFF", lineHeight: 1, letterSpacing: "-0.035em", fontVariantNumeric: "tabular-nums" }}>
                {selectedHighlight.metric}
              </Typography>
              <Typography sx={{ fontSize: "0.62rem", fontWeight: 700, letterSpacing: "0.14em", color: "#F4A22E", mt: 0.75 }}>
                {selectedHighlight.metricLabel}
              </Typography>
            </Box>
          </Stack>
        </Box>

        {/* Bottom Credentials Marquee Ribbon */}
        <Box
          className="iimtu-marquee-wrap"
          aria-label="IIMT University highlights ribbon"
          sx={{
            position: "relative",
            zIndex: 2,
            mx: { xs: -2.5, sm: -4, lg: -6 },
            mt: { xs: 2, lg: 3 },
            py: 1.25,
            overflow: "hidden",
            bgcolor: "rgba(8, 8, 10, 0.66)",
            backdropFilter: "blur(12px)",
            borderTop: "1px solid rgba(255, 255, 255, 0.12)",
          }}
        >
          <Box className={isHeroPaused ? "iimtu-marquee-track is-paused" : "iimtu-marquee-track"}>
            {[...MARQUEE_ITEMS, ...MARQUEE_ITEMS].map((label, idx) => (
              <Stack key={`${label}-${idx}`} direction="row" spacing={3} sx={{ alignItems: "center", pr: 3 }}>
                <Typography
                  sx={{
                    fontFamily: DISPLAY_FONT,
                    fontSize: "0.68rem",
                    fontWeight: 700,
                    letterSpacing: "0.18em",
                    color: idx % 2 === 0 ? "rgba(255,255,255,0.88)" : "#F4A22E",
                    whiteSpace: "nowrap",
                  }}
                >
                  {label}
                </Typography>
                <Box
                  aria-hidden="true"
                  sx={{ width: 4, height: 4, borderRadius: "50%", bgcolor: "#EF2E24", flexShrink: 0 }}
                />
              </Stack>
            ))}
          </Box>
        </Box>
      </Box>

      {/* Right Authentication Panel (Modern elevated studio card) */}
      <Box
        component="main"
        sx={{
          position: "relative",
          overflow: "hidden",
          display: "flex",
          flexDirection: "column",
          justifyContent: "center",
          alignItems: "center",
          px: { xs: 2, sm: 4 },
          py: { xs: 4, sm: 5 },
          bgcolor: "#FAFAFC",
          backgroundImage:
            "linear-gradient(to right, rgba(24,24,27,0.035) 1px, transparent 1px), linear-gradient(to bottom, rgba(24,24,27,0.035) 1px, transparent 1px)",
          backgroundSize: "32px 32px",
          borderLeft: { lg: "1px solid rgba(24,24,27,0.08)" },
        }}
      >
        {/* Subtle Ambient Studio Glow Orbs */}
        <Box
          aria-hidden="true"
          className="iimtu-orb-a"
          sx={{
            position: "absolute",
            top: -80,
            right: -70,
            width: 260,
            height: 260,
            borderRadius: "50%",
            background: "radial-gradient(circle, rgba(200,16,46,0.14) 0%, transparent 70%)",
            pointerEvents: "none",
          }}
        />
        <Box
          aria-hidden="true"
          className="iimtu-orb-b"
          sx={{
            position: "absolute",
            bottom: -90,
            left: -80,
            width: 280,
            height: 280,
            borderRadius: "50%",
            background: "radial-gradient(circle, rgba(244,162,46,0.16) 0%, transparent 70%)",
            pointerEvents: "none",
          }}
        />

        <Paper
          elevation={0}
          className="core-blur-in"
          sx={{
            position: "relative",
            overflow: "hidden",
            zIndex: 1,
            p: { xs: 3, sm: 4 },
            width: "100%",
            maxWidth: 392,
            bgcolor: "rgba(255, 255, 255, 0.92)",
            backdropFilter: "blur(16px)",
            border: "1px solid rgba(24, 24, 27, 0.08)",
            borderRadius: "20px",
            boxShadow:
              "0 24px 60px rgba(24, 24, 27, 0.1), 0 2px 6px rgba(24, 24, 27, 0.04)",
          }}
        >
          {/* Glowing Top Accent Hairline */}
          <Box
            aria-hidden="true"
            className="iimtu-accent-line"
            sx={{
              position: "absolute",
              top: 0,
              left: 0,
              right: 0,
              height: 3,
              background: "linear-gradient(90deg, #C8102E 0%, #F4A22E 50%, #C8102E 100%)",
            }}
          />

          <Box sx={{ mb: 2.5 }}>
            <Box
              sx={{
                display: "inline-flex",
                alignItems: "center",
                gap: 0.85,
                px: 1.25,
                py: 0.45,
                borderRadius: "999px",
                bgcolor: "#FEF2F2",
                border: "1px solid #FECACA",
                mb: 1.5,
              }}
            >
              <Box
                className="iimtu-live-dot"
                sx={{ width: 6, height: 6, borderRadius: "50%", bgcolor: "#C8102E" }}
              />
              <Typography
                variant="overline"
                sx={{
                  color: "#991B1B",
                  fontWeight: 700,
                  letterSpacing: "0.08em",
                  fontSize: "0.64rem",
                  lineHeight: 1.2,
                }}
              >
                {branding.loginTitle}
              </Typography>
            </Box>

            <Typography
              variant="h4"
              component="h1"
              sx={{
                fontFamily: DISPLAY_FONT,
                fontWeight: 800,
                fontSize: "1.95rem",
                color: "#09090B",
                letterSpacing: "-0.03em",
                lineHeight: 1.12,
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
            <Typography variant="body2" sx={{ color: "#52525B", mt: 0.75, lineHeight: 1.52 }}>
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
            <Box key="mode-login" className="iimtu-hud-in" component="form" noValidate onSubmit={handleSubmit(onSubmit)} aria-label="Sign in form">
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
                className="iimtu-shimmer-btn"
                sx={{
                  mt: 1.75,
                  py: 1.35,
                  minHeight: 48,
                  borderRadius: "12px",
                  fontFamily: DISPLAY_FONT,
                  fontWeight: 700,
                  fontSize: "0.98rem",
                  letterSpacing: "0.01em",
                  display: "flex",
                  alignItems: "center",
                  gap: 1,
                  background: "linear-gradient(135deg, #C8102E 0%, #991B1B 100%)",
                  color: "#FFFFFF",
                  boxShadow: "0 10px 26px rgba(200, 16, 46, 0.34)",
                  transition: "transform 200ms cubic-bezier(0.22, 1, 0.36, 1), box-shadow 200ms ease",
                  "& .btn-arrow": { transition: "transform 200ms ease" },
                  "&:hover": {
                    background: "linear-gradient(135deg, #B50D29 0%, #7F1D1D 100%)",
                    transform: "translateY(-1px)",
                    boxShadow: "0 14px 30px rgba(153, 27, 27, 0.42)",
                    "& .btn-arrow": { transform: "translateX(5px)" },
                  },
                }}
              >
                {isSubmitting ? <CircularProgress size={22} color="inherit" /> : (<>Sign In <ArrowRightIcon /></>)}
              </Button>

              {/* Admissions Quick Action Card */}
              <Box
                sx={{
                  mt: 2.5,
                  p: 1.6,
                  borderRadius: 3,
                  background: "linear-gradient(135deg, #FFF5F5 0%, #FFFBEB 100%)",
                  border: "1px solid #FECACA",
                  display: "flex",
                  alignItems: "center",
                  justifyContent: "space-between",
                  gap: 1,
                  transition: "border-color 180ms ease, transform 180ms ease",
                  "&:hover": {
                    borderColor: "#F87171",
                    transform: "translateY(-1px)",
                  },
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
                    fontSize: "0.74rem",
                    fontWeight: 700,
                    color: "#FFFFFF",
                    bgcolor: "#C8102E",
                    px: 1.35,
                    py: 0.65,
                    borderRadius: "999px",
                    whiteSpace: "nowrap",
                    transition: "background-color 180ms ease",
                    "&:hover": { bgcolor: "#991B1B" },
                  }}
                >
                  Visit →
                </Link>
              </Box>

              {/* Enterprise Trust Indicators */}
              <Stack
                direction="row"
                sx={{
                  mt: 2.25,
                  pt: 1.75,
                  borderTop: "1px solid #F0F0F2",
                  alignItems: "center",
                  justifyContent: "space-between",
                  gap: 1,
                }}
              >
                {[
                  { icon: <ShieldCheckIcon />, label: "TLS Secured" },
                  { icon: <AwardIcon />, label: "NAAC 'A'" },
                  { icon: <EyePulseIcon />, label: "Live Proctor" },
                ].map((badge) => (
                  <Stack
                    key={badge.label}
                    direction="row"
                    spacing={0.6}
                    sx={{ alignItems: "center", color: "#52525B" }}
                  >
                    <Box sx={{ display: "inline-flex", color: "#C8102E" }}>{badge.icon}</Box>
                    <Typography sx={{ fontSize: "0.68rem", fontWeight: 600, letterSpacing: "0.02em", whiteSpace: "nowrap" }}>
                      {badge.label}
                    </Typography>
                  </Stack>
                ))}
              </Stack>
            </Box>
          ) : authMode === "forgot" ? (
            <Box key="mode-forgot" className="iimtu-hud-in">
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
            <Box key="mode-reset" className="iimtu-hud-in">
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
