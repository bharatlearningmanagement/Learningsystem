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
    success: { main: "#24856B" },
    warning: { main: "#B7791F" },
    error: { main: "#C34D58" },
    background: { default: "#F4F7FB", paper: "#FFFFFF" },
    text: { primary: "#1E293B", secondary: "#64748B" },
    divider: "#E2E8F0",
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
        root: { borderRadius: 10, paddingInline: 16 },
        contained: { boxShadow: "0 4px 12px rgba(35,74,114,.18)" },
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
        root: { borderRadius: 10 },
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