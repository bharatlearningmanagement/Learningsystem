import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { BrowserRouter } from "react-router-dom";
import { CssBaseline, ThemeProvider, createTheme } from "@mui/material";
import App from "./app/App";
import "./app/animations.css";
import { logoutIfPageReloaded, trackPageUnloads } from "./shared/refreshPolicy";

const theme = createTheme({
  palette: {
    mode: "light",
    primary: {
      main: "#C8102E",
      dark: "#991B1B",
      light: "#FEF2F2",
      contrastText: "#FFFFFF",
    },
    secondary: {
      main: "#F4A22E",
      dark: "#D97706",
      light: "#FFFBEB",
      contrastText: "#18181B",
    },
    info: { main: "#B45309", light: "#FFFBEB" },
    success: { main: "#15803D", light: "#F0FDF4" },
    warning: { main: "#D97706", light: "#FFFBEB" },
    error: { main: "#DC2626", light: "#FEF2F2" },
    background: { default: "#F7F6F5", paper: "#FFFFFF" },
    text: { primary: "#18181B", secondary: "#52525B" },
    divider: "#E5E5E5",
  },
  shape: { borderRadius: 4 },
  typography: {
    fontFamily: '"Plus Jakarta Sans", "Inter", ui-sans-serif, system-ui, -apple-system, sans-serif',
    h2: { fontFamily: '"Outfit", "Plus Jakarta Sans", ui-sans-serif, system-ui, sans-serif', fontWeight: 800, letterSpacing: "-0.035em", lineHeight: 1.06 },
    h3: { fontFamily: '"Outfit", "Plus Jakarta Sans", ui-sans-serif, system-ui, sans-serif', fontWeight: 700, letterSpacing: "-0.03em", lineHeight: 1.12 },
    h4: { fontFamily: '"Outfit", "Plus Jakarta Sans", ui-sans-serif, system-ui, sans-serif', fontWeight: 700, letterSpacing: "-0.025em", lineHeight: 1.18 },
    h5: { fontFamily: '"Outfit", "Plus Jakarta Sans", ui-sans-serif, system-ui, sans-serif', fontWeight: 700, letterSpacing: "-0.02em", lineHeight: 1.24 },
    h6: { fontFamily: '"Outfit", "Plus Jakarta Sans", ui-sans-serif, system-ui, sans-serif', fontWeight: 600, letterSpacing: "-0.015em" },
    subtitle1: { fontWeight: 600, color: "#18181B" },
    subtitle2: { fontWeight: 600, color: "#3F3F46" },
    body1: { lineHeight: 1.55 },
    body2: { lineHeight: 1.5 },
    button: { fontWeight: 600, textTransform: "none", letterSpacing: "-0.005em" },
  },
  components: {
    MuiCssBaseline: {
      styleOverrides: {
        body: {
          WebkitFontSmoothing: "antialiased",
          MozOsxFontSmoothing: "grayscale",
          backgroundColor: "#F7F6F5",
          color: "#18181B",
        },
        "a, button": {
          cursor: "pointer",
        },
      },
    },
    MuiContainer: {
      styleOverrides: {
        root: ({ theme }) => ({
          paddingLeft: theme.spacing(1.5),
          paddingRight: theme.spacing(1.5),
          [theme.breakpoints.up("sm")]: {
            paddingLeft: theme.spacing(2.5),
            paddingRight: theme.spacing(2.5),
          },
          [theme.breakpoints.up("md")]: {
            paddingLeft: theme.spacing(3),
            paddingRight: theme.spacing(3),
          },
        }),
        maxWidthLg: {
          maxWidth: "1440px !important",
        },
        maxWidthXl: {
          maxWidth: "1536px !important",
        },
      },
    },
    MuiButton: {
      defaultProps: {
        disableElevation: true,
      },
      styleOverrides: {
        root: {
          borderRadius: 10,
          paddingInline: 16,
          paddingBlock: 8,
          minHeight: 38,
          transition: "transform 160ms cubic-bezier(0.22, 1, 0.36, 1), background-color 180ms ease, border-color 180ms ease, color 180ms ease, box-shadow 200ms ease",
          "&:active": { transform: "scale(0.975)" },
          "&.Mui-focusVisible": { outline: "2px solid #C8102E", outlineOffset: 2 },
          "@media (prefers-reduced-motion: reduce)": { transition: "none", "&:active": { transform: "none" } },
        },
        contained: ({ ownerState }) =>
          ownerState.color === "secondary"
            ? {
                backgroundColor: "#F4A22E",
                color: "#18181B",
                fontWeight: 700,
                boxShadow: "0 2px 8px rgba(244,162,46,.28)",
                "&:hover": {
                  backgroundColor: "#E08E1B",
                  transform: "translateY(-1px)",
                  boxShadow: "0 6px 16px rgba(244,162,46,.36)",
                },
              }
            : {
                backgroundColor: "#C8102E",
                color: "#FFFFFF",
                boxShadow: "0 2px 6px rgba(24,24,27,.10), 0 6px 16px rgba(200,16,46,.22)",
                "&:hover": {
                  backgroundColor: "#991B1B",
                  transform: "translateY(-1px)",
                  boxShadow: "0 4px 10px rgba(24,24,27,.14), 0 10px 22px rgba(200,16,46,.30)",
                },
              },
        outlined: {
          borderColor: "#D4D4D8",
          color: "#18181B",
          "&:hover": {
            borderColor: "#C8102E",
            color: "#C8102E",
            backgroundColor: "#FEF2F2",
          },
        },
        text: {
          "&:hover": {
            backgroundColor: "#F4F4F5",
          },
        },
      },
    },
    MuiCard: {
      defaultProps: { elevation: 0 },
      styleOverrides: {
        root: {
          border: "1px solid #E5E5E5",
          borderRadius: 14,
          backgroundColor: "#FFFFFF",
          boxShadow: "0 2px 8px rgba(24,24,27,.03), 0 6px 20px rgba(24,24,27,.03)",
          transition: "transform 220ms cubic-bezier(0.22, 1, 0.36, 1), box-shadow 220ms ease, border-color 200ms ease",
          "&:hover": {
            transform: "translateY(-3px)",
            boxShadow: "0 12px 28px rgba(24,24,27,.08)",
            borderColor: "#FCA5A5",
          },
          "@media (prefers-reduced-motion: reduce)": { transition: "none", "&:hover": { transform: "none" } },
        },
      },
    },
    MuiPaper: {
      styleOverrides: {
        rounded: { borderRadius: 14 },
        outlined: {
          borderColor: "#E5E5E5",
          boxShadow: "0 1px 4px rgba(24,24,27,.025)",
        },
      },
    },
    MuiTableHead: {
      styleOverrides: {
        root: {
          backgroundColor: "#FAF8F7",
          "& .MuiTableCell-root": {
            fontWeight: 700,
            fontSize: "0.72rem",
            letterSpacing: "0.05em",
            textTransform: "uppercase",
            color: "#52525B",
            borderBottom: "1px solid #E5E5E5",
            paddingBlock: 12,
          },
        },
      },
    },
    MuiTableRow: {
      styleOverrides: {
        root: {
          transition: "background-color 140ms ease",
          "&.MuiTableRow-hover:hover": { backgroundColor: "#FEF2F2" },
          "tbody &:hover": { backgroundColor: "#FAF8F7" },
        },
      },
    },
    MuiTableCell: {
      styleOverrides: {
        root: { borderColor: "#F0EEEE", paddingBlock: 12 },
      },
    },
    MuiOutlinedInput: {
      styleOverrides: {
        root: {
          borderRadius: 10,
          backgroundColor: "#FFFFFF",
          transition: "border-color 160ms ease, box-shadow 180ms ease",
          "& .MuiOutlinedInput-notchedOutline": {
            borderColor: "#D4D4D8",
          },
          "&:not(.Mui-disabled):not(.Mui-error):hover .MuiOutlinedInput-notchedOutline": {
            borderColor: "#71717A",
          },
          "&.Mui-focused:not(.Mui-error)": {
            boxShadow: "0 0 0 3px rgba(200,16,46,.14)",
            "& .MuiOutlinedInput-notchedOutline": {
              borderColor: "#C8102E",
              borderWidth: 1.5,
            },
          },
        },
      },
    },
    MuiInputLabel: {
      styleOverrides: {
        root: {
          color: "#52525B",
          "&.Mui-focused": { color: "#C8102E" },
        },
      },
    },
    MuiDialog: {
      styleOverrides: {
        paper: {
          borderRadius: 16,
          border: "1px solid #E5E5E5",
          backgroundImage: "none",
          boxShadow: "0 24px 60px rgba(24,24,27,.18)",
        },
      },
    },
    MuiDialogTitle: {
      styleOverrides: {
        root: { fontWeight: 700, overflowWrap: "anywhere", paddingBottom: 8, color: "#18181B" },
      },
    },
    MuiDialogActions: {
      styleOverrides: { root: { gap: 8, padding: "16px 24px", flexWrap: "wrap", borderTop: "1px solid #F4F4F5" } },
    },
    MuiAlert: {
      styleOverrides: {
        root: { borderRadius: 12, alignItems: "flex-start" },
        message: { minWidth: 0, overflowWrap: "anywhere" },
      },
    },
    MuiChip: {
      styleOverrides: {
        root: { fontWeight: 600, letterSpacing: "0.005em", borderRadius: 8 },
        label: { overflow: "hidden", textOverflow: "ellipsis" },
      },
    },
    MuiTabs: {
      styleOverrides: {
        indicator: { height: 2.5, borderRadius: 2, backgroundColor: "#C8102E" },
      },
    },
    MuiTab: {
      styleOverrides: {
        root: {
          textTransform: "none",
          fontWeight: 600,
          color: "#52525B",
          "&.Mui-selected": { color: "#C8102E" },
        },
      },
    },
  },
});

async function bootstrap() {
  trackPageUnloads();
  await logoutIfPageReloaded();    // must finish before the router reads the address

  createRoot(document.getElementById("root")!).render(
    <StrictMode>
      <ThemeProvider theme={theme}>
        <CssBaseline />
        <BrowserRouter>
          <App />
        </BrowserRouter>
      </ThemeProvider>
    </StrictMode>
  );
}

void bootstrap();
