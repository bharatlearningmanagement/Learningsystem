import { useEffect } from "react";

export const REFRESH_POLICY_ENABLED = import.meta.env.VITE_LOGOUT_ON_REFRESH === "true";

let allowUnload = false;

/** Call right before the app itself deliberately reloads or leaves the page. */
export function allowNextUnload() {
  allowUnload = true;
}

function onKeyDown(e: KeyboardEvent) {
  const mod = e.ctrlKey || e.metaKey;
  if (e.key === "F5" || (mod && e.key.toLowerCase() === "r")) {
    e.preventDefault();
  }
}

function onBeforeUnload(e: BeforeUnloadEvent) {
  if (allowUnload) return;
  e.preventDefault();
  e.returnValue = ""; // the browser shows its own generic text, custom text is ignored
}

export function useRefreshGuard(enabled: boolean) {
  useEffect(() => {
    if (!REFRESH_POLICY_ENABLED || !enabled) return;
    window.addEventListener("keydown", onKeyDown);
    window.addEventListener("beforeunload", onBeforeUnload);
    return () => {
      window.removeEventListener("keydown", onKeyDown);
      window.removeEventListener("beforeunload", onBeforeUnload);
    };
  }, [enabled]);
}