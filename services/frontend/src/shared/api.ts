import axios, { type AxiosError } from "axios";
import { useAuthStore } from "./authStore";
import { useTenantStore } from "./tenantStore";
import { allowNextUnload } from "./refreshGuard";

export type ApiError = {
  status: number | null;
  code: string;
  message: string;
  fieldErrors?: Record<string, string>;
  traceId?: string;
};

type ProblemBody = {
  code?: string;
  detail?: string;
  fieldErrors?: Record<string, string>;
  errors?: Record<string, string>;
  traceId?: string;
  correlationId?: string;
};

export const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL,
  timeout: 15000,
  headers: { "Content-Type": "application/json" },
});

api.interceptors.request.use((config) => {
  const url = config.url ?? "";
  const isPublicAuth =
    url.includes("/auth/login") ||
    url.includes("/auth/register") ||
    url.includes("/auth/forgot-password") ||
    url.includes("/auth/reset-password");
  const token = useAuthStore.getState().token;
  if (token && !isPublicAuth) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  const activeUniversityId = useTenantStore.getState().activeUniversityId;
  if (activeUniversityId && !isPublicAuth && !config.headers["X-Tenant-Id"]) {
    config.headers["X-Tenant-Id"] = activeUniversityId;
  }
  return config;
});

api.interceptors.response.use(
  (response) => response,
  (error: AxiosError<ProblemBody>) => {
    const status = error.response?.status ?? null;
    const body = error.response?.data;
    const url = error.config?.url ?? "";
    const skipRedirect = url.includes("/auth/login") || url.includes("/auth/logout");

    if (status === 401 && !skipRedirect) {
      const reason = body?.code === "SESSION_REPLACED" ? "replaced" : "expired";
      useTenantStore.getState().clearTenant();
      useAuthStore.getState().logout();
      allowNextUnload();
      window.location.assign(`/login?reason=${reason}`);
    }

    const apiError: ApiError = {
      status,
      code: body?.code ?? (status === null ? "NETWORK_ERROR" : "UNKNOWN_ERROR"),
      message: body?.detail ?? (status === null ? "Cannot reach the server"
        : status === 404 ? "The requested service or resource was not found. Check that the gateway and services are up to date."
        : status === 503 ? "The service is temporarily unavailable. Please try again later."
        : "Something went wrong"),
      fieldErrors: body?.fieldErrors ?? body?.errors,
      traceId: body?.traceId ?? body?.correlationId,
    };
    return Promise.reject(apiError);
  }
);
