import axios, { type AxiosError } from "axios";
import { useAuthStore } from "./authStore";
import { useTenantStore } from "./tenantStore";
import { allowNextUnload } from "./refreshGuard";
import { IIMTU_NAME, IIMTU_PORTAL_TITLE, IIMTU_TAGLINE, iimtuDisplayName } from "./brandConfig";

const DISPLAY_BRAND_KEYS = new Set([
  "universityName",
  "displayTitle",
  "pageTitle",
  "tagline",
  "footerText",
  "documentHeaderText",
  "documentFooterText",
  "loginTitle",
  "loginSubheading",
]);

function sanitizeUniversityDisplay(value: unknown): unknown {
  if (Array.isArray(value)) {
    return value.map(sanitizeUniversityDisplay);
  }
  if (value && typeof value === "object") {
    const record = value as Record<string, unknown>;
    const out: Record<string, unknown> = {};
    for (const [k, v] of Object.entries(record)) {
      if (typeof v === "string" && DISPLAY_BRAND_KEYS.has(k)) {
        if (k === "pageTitle") out[k] = IIMTU_PORTAL_TITLE;
        else if (k === "tagline") out[k] = IIMTU_TAGLINE;
        else if (k === "universityName" || k === "displayTitle") out[k] = iimtuDisplayName(v);
        else {
          const lower = v.toLowerCase();
          out[k] = lower.includes("apex") || lower.includes("horizon") || lower.includes("emums")
            ? IIMTU_NAME
            : v;
        }
      } else if (k === "name" && typeof v === "string") {
        const lower = v.toLowerCase();
        out[k] = lower.includes("apex state university") || lower.includes("horizon global university")
          ? IIMTU_NAME
          : v;
      } else {
        out[k] = sanitizeUniversityDisplay(v);
      }
    }
    return out;
  }
  return value;
}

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
  (response) => {
    if (
      response.data &&
      typeof response.data === "object" &&
      !(response.data instanceof Blob) &&
      !(response.data instanceof ArrayBuffer) &&
      !(typeof Uint8Array !== "undefined" && response.data instanceof Uint8Array)
    ) {
      response.data = sanitizeUniversityDisplay(response.data);
    }
    return response;
  },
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
