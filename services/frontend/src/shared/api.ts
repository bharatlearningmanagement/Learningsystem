import axios, { type AxiosError } from "axios";
import { useAuthStore } from "./authStore";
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
  traceId?: string;
};

export const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL,
  timeout: 15000,
  headers: { "Content-Type": "application/json" },
});

// Attach the token to every call
api.interceptors.request.use((config) => {
  const token = useAuthStore.getState().token;
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

// Turn every failure into one predictable shape
api.interceptors.response.use(
  (response) => response,
  (error: AxiosError<ProblemBody>) => {
    const status = error.response?.status ?? null;
    const body = error.response?.data;
    const isLoginCall = (error.config?.url ?? "").includes("/auth/login");
    const url = error.config?.url ?? "";
    const skipRedirect = url.includes("/auth/login") || url.includes("/auth/logout");

    if (status === 401 && !skipRedirect) {
      const reason = body?.code === "SESSION_REPLACED" ? "replaced" : "expired";
      useAuthStore.getState().logout();
      window.location.assign(`/login?reason=${reason}`);
    }

    // Expired or replaced session on a normal call: sign out and go to login.
    // A 401 from the login call itself just means a wrong password.
    if (status === 401 && !isLoginCall) {
      const reason = body?.code === "SESSION_REPLACED" ? "replaced" : "expired";
      useAuthStore.getState().logout();
      useAuthStore.getState().logout();
      allowNextUnload();
      window.location.assign(`/login?reason=${reason}`);
      window.location.assign(`/login?reason=${reason}`);
    }

    const apiError: ApiError = {
      status,
      code: body?.code ?? (status === null ? "NETWORK_ERROR" : "UNKNOWN_ERROR"),
      message: body?.detail ?? (status === null ? "Cannot reach the server" : "Something went wrong"),
      fieldErrors: body?.fieldErrors,
      traceId: body?.traceId,
    };
    return Promise.reject(apiError);
  }
);