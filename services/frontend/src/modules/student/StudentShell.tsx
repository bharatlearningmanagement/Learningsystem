import { Suspense } from "react";
import { Link as RouterLink, Navigate, Route, Routes, useLocation, useNavigate } from "react-router-dom";
import { AppBar, Box, Button, CircularProgress, Container, Tab, Tabs, Toolbar, Typography } from "@mui/material";
import { STUDENT_TABS } from "./registry";
import { useAuthStore } from "../../shared/authStore";
import { logoutOnServer } from "../auth/authApi";

const tabs = STUDENT_TABS.filter((t) => t.enabled).sort((a, b) => a.order - b.order);

export default function StudentShell() {
  const { pathname } = useLocation();
  const navigate = useNavigate();
  const logout = useAuthStore((s) => s.logout);
  const current = tabs.find((t) => pathname.startsWith(`/student/${t.path}`))?.path ?? false;

  const onLogout = async () => {
    await logoutOnServer();
    logout();
    navigate("/login", { replace: true });
  };

  return (
    <Box>
      <AppBar position="static" color="default" elevation={1}>
        <Toolbar>
          <Typography variant="h6" sx={{ flexGrow: 1 }}>Student Portal</Typography>
          <Button onClick={onLogout}>Log out</Button>
        </Toolbar>
        <Tabs value={current} variant="scrollable" scrollButtons="auto">
          {tabs.map((t) => (
            <Tab key={t.id} value={t.path} label={t.label}
                 component={RouterLink} to={`/student/${t.path}`} />
          ))}
        </Tabs>
      </AppBar>
      <Container sx={{ py: 3 }}>
        <Suspense fallback={<CircularProgress />}>
          <Routes>
            <Route index element={<Navigate to={tabs[0].path} replace />} />
            {tabs.map((t) => (
              <Route key={t.id} path={`${t.path}/*`} element={<t.component />} />
            ))}
            <Route path="*" element={<Navigate to={tabs[0].path} replace />} />
          </Routes>
        </Suspense>
      </Container>
    </Box>
  );
}