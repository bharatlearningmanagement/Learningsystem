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
      main: "#234A72",
      dark: "#173653",
      light: "#DCE9F5",
      contrastText: "#FFFFFF",
    },
    secondary: {
      main: "#0F766E",
      dark: "#0B5D57",
      light: "#D7F0EC",
      contrastText: "#FFFFFF",
    },
    success: { main: "#18725C" },
    warning: { main: "#A15C12" },
    error: { main: "#B23C4A" },
    background: { default: "#F3F7FA", paper: "#FFFFFF" },
    text: { primary: "#192C40", secondary: "#52677D" },
    divider: "#DCE6EE",
  },
  shape: { borderRadius: 12 },
  typography: {
    fontFamily: '"Inter", "Segoe UI", "Roboto", sans-serif',
    h4: { fontWeight: 750, letterSpacing: "-0.035em" },
    h5: { fontWeight: 700, letterSpacing: "-0.025em" },
    h6: { fontWeight: 650, letterSpacing: "-0.015em" },
    button: { fontWeight: 650, textTransform: "none", letterSpacing: "0.01em" },
  },
  components: {
    MuiButton: {
      styleOverrides: {
        root: {
          borderRadius: 10, paddingInline: 16,
          "&.Mui-focusVisible": { outline: "3px solid #78B9D2", outlineOffset: 2 },
        },
        contained: { boxShadow: "0 4px 12px rgba(35,74,114,.18)", "&:hover": { boxShadow: "0 6px 16px rgba(35,74,114,.24)" } },
      },
    },
    MuiCard: {
      styleOverrides: {
        root: { border: "1px solid #E5EAF1", boxShadow: "0 4px 18px rgba(30,41,59,.045)" },
      },
    },
    MuiPaper: {
      styleOverrides: {
        rounded: { borderRadius: 14 },
      },
    },
    MuiOutlinedInput: {
      styleOverrides: {
        root: {
          borderRadius: 10,
          "&:not(.Mui-disabled):not(.Mui-error):hover .MuiOutlinedInput-notchedOutline": { borderColor: "#6A90AA" },
          "&.Mui-focused:not(.Mui-error) .MuiOutlinedInput-notchedOutline": { borderColor: "#236586", borderWidth: 2 },
        },
      },
    },
    MuiDialog: {
      styleOverrides: { paper: { borderRadius: 18, backgroundImage: "none" } },
    },
    MuiDialogTitle: {
      styleOverrides: { root: { fontWeight: 700, overflowWrap: "anywhere" } },
    },
    MuiDialogActions: {
      styleOverrides: { root: { gap: 8, padding: "16px 24px", flexWrap: "wrap" } },
    },
    MuiAlert: {
      styleOverrides: { root: { borderRadius: 12, alignItems: "flex-start" }, message: { minWidth: 0, overflowWrap: "anywhere" } },
    },
    MuiChip: {
      styleOverrides: { root: { fontWeight: 600 }, label: { overflow: "hidden", textOverflow: "ellipsis" } },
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