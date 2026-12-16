import { Navigate } from "react-router-dom";
import { useAuthStore, useIsAuthenticated } from "../shared/authStore";
import { ROLE_HOME } from "../shared/roles";

export default function RootRedirect() {
  const authed = useIsAuthenticated();
  const role = useAuthStore((s) => s.role);
  return <Navigate to={authed && role ? ROLE_HOME[role] : "/login"} replace />;
}