import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { BrowserRouter } from "react-router-dom";
import { CssBaseline, ThemeProvider, createTheme } from "@mui/material";
import App from "./app/App";
import { logoutIfPageReloaded, trackPageUnloads } from "./shared/refreshPolicy";

const theme = createTheme({
  palette: {
    mode: "light",
    primary: {
      main: "#1E4368",
      dark: "#122C46",
      light: "#DCE9F5",
      contrastText: "#FFFFFF",
    },
    secondary: {
      main: "#0F766E",
      dark: "#0B5D57",
      light: "#D7F0EC",
      contrastText: "#FFFFFF",
    },
    success: { main: "#15803D" },
    warning: { main: "#B45309" },
    error: { main: "#BE123C" },
    background: { default: "#F4F7FB", paper: "#FFFFFF" },
    text: { primary: "#142638", secondary: "#52657A" },
    divider: "#E1E8F0",
  },
  shape: { borderRadius: 12 },
  typography: {
    fontFamily: '"Inter", "Segoe UI", "Roboto", system-ui, -apple-system, sans-serif',
    h4: { fontWeight: 750, letterSpacing: "-0.03em", lineHeight: 1.2 },
    h5: { fontWeight: 700, letterSpacing: "-0.02em", lineHeight: 1.25 },
    h6: { fontWeight: 650, letterSpacing: "-0.015em" },
    subtitle1: { fontWeight: 650 },
    button: { fontWeight: 650, textTransform: "none", letterSpacing: "0.005em" },
  },
  components: {
    MuiCssBaseline: {
      styleOverrides: {
        body: {
          WebkitFontSmoothing: "antialiased",
          MozOsxFontSmoothing: "grayscale",
        },
      },
    },
    MuiButton: {
      styleOverrides: {
        root: {
          borderRadius: 10,
          paddingInline: 16,
          paddingBlock: 7,
          transition: "all .16s ease",
          "&.Mui-focusVisible": { outline: "3px solid #78B9D2", outlineOffset: 2 },
        },
        contained: {
          boxShadow: "0 3px 10px rgba(30,67,104,.16)",
          "&:hover": {
            boxShadow: "0 6px 16px rgba(30,67,104,.24)",
            transform: "translateY(-1px)",
          },
        },
        outlined: {
          borderColor: "#CBD6E2",
          "&:hover": { borderColor: "#1E4368", backgroundColor: "rgba(30,67,104,.04)" },
        },
      },
    },
    MuiCard: {
      styleOverrides: {
        root: {
          border: "1px solid #E2E8F0",
          boxShadow: "0 4px 16px rgba(15,23,42,.04)",
          transition: "box-shadow .2s ease, border-color .2s ease",
          "&:hover": {
            boxShadow: "0 8px 24px rgba(15,23,42,.07)",
          },
        },
      },
    },
    MuiPaper: {
      styleOverrides: {
        rounded: { borderRadius: 14 },
        outlined: { borderColor: "#E2E8F0" },
      },
    },
    MuiTableHead: {
      styleOverrides: {
        root: {
          backgroundColor: "#F1F5F9",
          "& .MuiTableCell-root": {
            fontWeight: 700,
            fontSize: "0.75rem",
            letterSpacing: "0.04em",
            textTransform: "uppercase",
            color: "#475569",
            borderBottom: "1px solid #CBD5E1",
            paddingBlock: 12,
          },
        },
      },
    },
    MuiTableRow: {
      styleOverrides: {
        root: {
          transition: "background-color .14s ease",
          "&.MuiTableRow-hover:hover": { backgroundColor: "#F8FAFC" },
          "tbody &:hover": { backgroundColor: "#F8FAFC" },
        },
      },
    },
    MuiTableCell: {
      styleOverrides: {
        root: { borderColor: "#E9EEF4", paddingBlock: 11 },
      },
    },
    MuiOutlinedInput: {
      styleOverrides: {
        root: {
          borderRadius: 10,
          backgroundColor: "#FFFFFF",
          transition: "border-color .16s ease, box-shadow .16s ease",
          "&:not(.Mui-disabled):not(.Mui-error):hover .MuiOutlinedInput-notchedOutline": {
            borderColor: "#64748B",
          },
          "&.Mui-focused:not(.Mui-error) .MuiOutlinedInput-notchedOutline": {
            borderColor: "#1E4368",
            borderWidth: 2,
          },
        },
      },
    },
    MuiDialog: {
      styleOverrides: {
        paper: {
          borderRadius: 18,
          backgroundImage: "none",
          boxShadow: "0 20px 50px rgba(15,23,42,.2)",
        },
      },
    },
    MuiDialogTitle: {
      styleOverrides: {
        root: { fontWeight: 700, overflowWrap: "anywhere", paddingBottom: 8 },
      },
    },
    MuiDialogActions: {
      styleOverrides: { root: { gap: 8, padding: "16px 24px", flexWrap: "wrap" } },
    },
    MuiAlert: {
      styleOverrides: {
        root: { borderRadius: 12, alignItems: "flex-start" },
        message: { minWidth: 0, overflowWrap: "anywhere" },
      },
    },
    MuiChip: {
      styleOverrides: {
        root: { fontWeight: 650, letterSpacing: "0.01em" },
        label: { overflow: "hidden", textOverflow: "ellipsis" },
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
