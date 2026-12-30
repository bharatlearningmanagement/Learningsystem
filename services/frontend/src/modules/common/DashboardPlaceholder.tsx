import { Button, Container, Typography } from "@mui/material";
import { useNavigate } from "react-router-dom";
import { useAuthStore } from "../../shared/authStore";
import { logoutOnServer } from "../auth/authApi";



export default function DashboardPlaceholder({ title }: { title: string }) {
  const logout = useAuthStore((s) => s.logout);
  const role = useAuthStore((s) => s.role);
  const navigate = useNavigate();

const onLogout = async () => {
  await logoutOnServer();          // frees the session so the user can log in again
  logout();
  navigate("/login", { replace: true });
};

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Typography variant="h4" component="h1">{title}</Typography>
      <Typography sx={{ my: 2 }}>
        Signed in as {role}. This screen will be built in the next phases.
      </Typography>
      <Button variant="outlined" onClick={onLogout}>Log out</Button>
    </Container>
  );
}