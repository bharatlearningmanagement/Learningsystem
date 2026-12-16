import { Navigate, Outlet, useLocation } from "react-router-dom";
import { useAuthStore, useIsAuthenticated } from "../shared/authStore";
import type { Role } from "../shared/roles";
import { useSessionHeartbeat } from "../shared/useSessionHeartbeat";
import { useRefreshGuard } from "../shared/refreshGuard";

// inside the component, right after useSessionHeartbeat(authed);


export default function ProtectedRoute({ allow }: { allow?: readonly Role[] }) {
  const authed = useIsAuthenticated();
  const role = useAuthStore((s) => s.role);
  const location = useLocation();

  useSessionHeartbeat(authed);
  useRefreshGuard(authed);

  if (!authed) return <Navigate to="/login" replace state={{ from: location }} />;
  if (allow && (!role || !allow.includes(role))) return <Navigate to="/forbidden" replace />;
  return <Outlet />;
}

