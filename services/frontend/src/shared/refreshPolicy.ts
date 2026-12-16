import { api } from "./api";
import { useAuthStore } from "./authStore";
import { REFRESH_POLICY_ENABLED } from "./refreshGuard";

const UNLOAD_KEY = "exam-page-unloaded";

/** Call once at startup. Marks every page unload in this tab. */
export function trackPageUnloads() {
  if (!REFRESH_POLICY_ENABLED) return;
  window.addEventListener("pagehide", () => {
    try { sessionStorage.setItem(UNLOAD_KEY, "1"); } catch { /* ignore */ }
  });
  // A page restored from the back/forward cache never reloaded, so clear the marker
  window.addEventListener("pageshow", (e) => {
    if (e.persisted) {
      try { sessionStorage.removeItem(UNLOAD_KEY); } catch { /* ignore */ }
    }
  });
}

function browserSaysReload(): boolean {
  const nav = performance.getEntriesByType("navigation")[0] as PerformanceNavigationTiming | undefined;
  return nav?.type === "reload";
}

/** Call once at startup, before React renders. */
export async function logoutIfPageReloaded(): Promise<void> {
  let unloaded = false;
  try {
    unloaded = sessionStorage.getItem(UNLOAD_KEY) === "1";
    sessionStorage.removeItem(UNLOAD_KEY);   // always clear it
  } catch { /* ignore */ }

  if (!REFRESH_POLICY_ENABLED || !(unloaded || browserSaysReload())) return;

  const { token, logout } = useAuthStore.getState();
  if (!token) return;

  // TODO (when the exam-service exists): report a PAGE_RELOAD proctor event here

  try {
    await api.post("/auth/logout", null, { timeout: 4000 });   // frees the Redis session
  } catch {
    // Ignore: the local session is cleared anyway, and the server key expires on its own
  } finally {
    logout();
    window.history.replaceState(null, "", "/login?reason=refreshed");
  }
}